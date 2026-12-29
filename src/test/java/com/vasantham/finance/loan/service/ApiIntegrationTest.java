package com.vasantham.finance.loan.service;

import com.jayway.jsonpath.JsonPath;
import com.vasantham.finance.common.security.CurrentUser;
import com.vasantham.finance.loan.dto.DefaultChargeRequest;
import com.vasantham.finance.loan.dto.PaymentSplit;
import com.vasantham.finance.loan.entity.Loan;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Runs every API against a real database, with each accounting TODO replaced by a stand-in that writes a real voucher.
 * It WRITES DATA: run it only against a throwaway database, with FINANCE_TEST_DATABASE=disposable.
 */
@SpringBootTest(properties = "finance.documents.storage-path=build/test-documents")
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "FINANCE_TEST_DATABASE", matches = "disposable")
class ApiIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionTemplate transaction;
    @MockitoSpyBean LoanService loanService;
    @MockitoSpyBean LoanReceiptService receiptService;
    @MockitoSpyBean LoanClosureService closureService;
    @MockitoSpyBean CurrentUser currentUser;

    private final AtomicInteger voucherNo = new AtomicInteger((int) (System.currentTimeMillis() % 1_000_000));
    private final LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
    private long admin;

    @BeforeEach
    void setUp() {
        admin = id("INSERT INTO app_user (branch_id, username, password_hash) "
                + "VALUES (1, 'test' || nextval('customer_code_seq'), 'x') RETURNING id");
        jdbc.update("INSERT INTO role (name) VALUES ('ADMIN') ON CONFLICT DO NOTHING");
        jdbc.update("INSERT INTO user_role (user_id, role_id) SELECT ?, id FROM role WHERE name = 'ADMIN'", admin);
        doReturn(Optional.of(admin)).when(currentUser).id();
        doReturn(admin).when(currentUser).requireId();
    }

    /** Stands in for the accounting module. */
    private void connectAccounting() {
        LoanService loans = AopTestUtils.getUltimateTargetObject(loanService);
        LoanReceiptService receipts = AopTestUtils.getUltimateTargetObject(receiptService);
        LoanClosureService closures = AopTestUtils.getUltimateTargetObject(closureService);

        doNothing().when(loans).requireFunds(any(), any());
        doAnswer(call -> id("INSERT INTO ledger (group_id, code, name) "
                + "SELECT id, 'L' || nextval('customer_code_seq'), ? FROM account_group "
                + "WHERE name = 'Loans & Advances (Asset)' RETURNING id", call.<String>getArgument(0)))
                .when(loans).createLoanLedger(any(), any());
        doAnswer(call -> voucher(call.getArgument(0), "PAYMENT", null, cash(), new BigDecimal("98000")))
                .when(loans).postPaymentVoucher(any(), any(), any());
        doAnswer(call -> voucher(call.getArgument(0), "RECEIPT", cash(), ledger("DOCCHARGE"), new BigDecimal("100")))
                .when(loans).postDocumentChargeVoucher(any(), any());
        doAnswer(call -> voucher(call.getArgument(0), "RECEIPT", cash(), ledger("INTEREST"),
                call.<PaymentSplit>getArgument(2).total())).when(receipts).postReceiptVoucher(any(), any(), any());
        doAnswer(call -> voucher(call.getArgument(0), "RECEIPT", cash(), ledger("INTEREST"),
                call.<PaymentSplit>getArgument(3).total()))
                .when(closures).postReceiptVoucher(any(), any(), any(), any(), any());
        doAnswer(call -> voucher(call.getArgument(0), "PAYMENT", ledger("INTEREST"), cash(), call.getArgument(3)))
                .when(closures).postRefundVoucher(any(), any(), any(), any(), any());
        doAnswer(call -> voucher(call.getArgument(0), "JOURNAL", ledger("WAIVER"), ledger("INTEREST"),
                call.getArgument(2))).when(closures).postWaiverVoucher(any(), any(), any(), any());
    }

    @Test
    void customerApis() throws Exception {
        String phone = "9" + String.format("%09d", voucherNo.get());
        long customer = createCustomer("Ravi Kumar", phone);

        call(get("/api/customers/" + customer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.aadhaarMasked").value("XXXX XXXX 9012"))
                .andExpect(jsonPath("$.panMasked").value("XXXXXX234F"));
        call(get("/api/customers/" + customer + "/identity")).andExpect(jsonPath("$.aadhaarNo").value("123456789012"));
        call(get("/api/customers?phone=" + phone + "&name=ravi")).andExpect(jsonPath("$.totalElements").value(1));
        call(get("/api/customers?name=100%25")).andExpect(jsonPath("$.totalElements").value(0));
        call(get("/api/customers?size=100000")).andExpect(jsonPath("$.size").value(100));

        send(put("/api/customers/" + customer), "{\"name\":\"Ravi K\",\"phone\":\"" + phone + "\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.aadhaarMasked").value("XXXX XXXX 9012"));
        send(post("/api/customers"), "{\"name\":\"\",\"phone\":\"12\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").exists());
        send(post("/api/customers"), "{bad json").andExpect(status().isBadRequest());
        call(get("/api/customers/999999")).andExpect(status().isNotFound());
        call(get("/api/customers/abc")).andExpect(status().isBadRequest());

        String documents = "/api/customers/" + customer + "/documents";
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 1, 2, 3};
        String body = mvc.perform(multipart(documents).file(new MockMultipartFile("file", "../a card.png", "x/y", png))
                        .param("docType", "AADHAAR"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.fileName").value("a card.png"))
                .andReturn().getResponse().getContentAsString();
        int document = JsonPath.read(body, "$.id");
        mvc.perform(multipart(documents).file(new MockMultipartFile("file", "a.png", "image/png", "hello".getBytes()))
                .param("docType", "PAN")).andExpect(status().isBadRequest());
        call(get(documents)).andExpect(jsonPath("$.length()").value(1));
        call(get(documents + "/" + document)).andExpect(status().isOk());
        call(get("/api/customers/" + createCustomer("Other", phone) + "/documents/" + document))
                .andExpect(status().isNotFound());
    }

    @Test
    void loanFromEntryToClose() throws Exception {
        long customer = createCustomer("Meena", "9876500000");
        LocalDate loanDate = today.minusMonths(2).minusDays(3);
        String request = loanJson(customer, "MONTHLY", loanDate);

        send(post("/api/loans/preview"), request).andExpect(jsonPath("$.interestCutUpfront").value(2000.0))
                .andExpect(jsonPath("$.customerReceives").value(98000.0));

        send(post("/api/loans"), request).andExpect(status().isServiceUnavailable());
        connectAccounting();
        long loan = createLoan(request);
        String base = "/api/loans/" + loan;

        call(get(base)).andExpect(jsonPath("$.pendingInterest").value(4000.0))
                .andExpect(jsonPath("$.guarantors.length()").value(1));
        call(get("/api/loans?status=ACTIVE&collectionType=MONTHLY&name=meen&phone=98765&amount=100000&rate=2&loanDate="
                + loanDate)).andExpect(status().isOk()).andExpect(jsonPath("$.content[0].customerName").value("Meena"));
        call(get("/api/loans/pending-interest")).andExpect(status().isOk());

        String due = "{\"amount\":5000,\"date\":\"" + today + "\",\"receivedInLedgerId\":1}";
        send(post(base + "/receipts/preview"), due).andExpect(jsonPath("$.interestCleared").value(4000.0))
                .andExpect(jsonPath("$.principalCleared").value(1000.0));
        send(post(base + "/receipts"), due).andExpect(status().isCreated());
        call(get(base + "/receipts")).andExpect(jsonPath("$.length()").value(1));
        call(get(base + "/instalments")).andExpect(jsonPath("$.length()").value(0));
        send(post(base + "/receipts"), due.replace("5000", "500000")).andExpect(status().isBadRequest());
        send(post(base + "/receipts"), due.replace(today.toString(), today.plusDays(1).toString()))
                .andExpect(status().isBadRequest());

        send(post(base + "/default-charges"), "{\"amount\":500,\"date\":\"" + today + "\"}")
                .andExpect(status().isCreated());
        String pledgeBody = send(post(base + "/pledges"),
                "{\"itemType\":\"GOLD\",\"description\":\"Chain\",\"receivedDate\":\"" + today + "\"}")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        int pledge = JsonPath.read(pledgeBody, "$.id");
        call(get(base + "/pledges")).andExpect(jsonPath("$[0].status").value("HELD"));

        send(post(base + "/closure/preview"), "{\"date\":\"" + today + "\",\"interestRefund\":500}")
                .andExpect(jsonPath("$.totalDue").value(99500.0)).andExpect(jsonPath("$.netToPay").value(99000.0));
        String close = "{\"date\":\"" + today + "\",\"receivedInLedgerId\":1,\"interestRefund\":500}";
        send(post(base + "/close"), close.replace(":500}", ":999999}")).andExpect(status().isBadRequest());
        send(post(base + "/close"), close).andExpect(status().isConflict());
        send(post(base + "/pledges/" + pledge + "/return"),
                "{\"returnedDate\":\"" + today + "\",\"returnedTo\":\"Meena\"}").andExpect(status().isOk());
        send(post(base + "/close"), close).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CLOSED"));
        send(post(base + "/close"), close).andExpect(status().isConflict());

        call(get(base)).andExpect(jsonPath("$.closure.interestRefund").value(500.0))
                .andExpect(jsonPath("$.remainingPrincipal").value(0));
        call(get("/api/customers/" + customer + "/loans")).andExpect(jsonPath("$[0].status").value("CLOSED"));
        call(get("/api/customers/" + customer + "/ledger")).andExpect(jsonPath("$.entries.length()").value(2));
        call(get("/api/loans?closedDate=" + today)).andExpect(status().isOk());
        assertEquals(1, count("SELECT count(*) FROM audit_log WHERE entity_name = 'loan' AND action = 'CLOSED' "
                + "AND entity_id = " + loan));
    }

    @Test
    void settlementAndReports() throws Exception {
        long customer = createCustomer("Selvi", "9876511111");
        connectAccounting();
        long loan = createLoan(loanJson(customer, "DAILY", today.minusDays(10)));
        String settle = "{\"date\":\"" + today + "\",\"receivedInLedgerId\":1,\"amount\":90000,"
                + "\"reason\":\"Hardship\",\"approvedByUserId\":" + admin + "}";

        send(post("/api/loans/" + loan + "/settle"), settle.replace("\"approvedByUserId\":" + admin,
                "\"approvedByUserId\":999999")).andExpect(status().isConflict());
        send(post("/api/loans/" + loan + "/settle"), settle).andExpect(status().isOk())
                .andExpect(jsonPath("$.amountWaived").value(10000.0));

        call(get("/api/loans/dashboard")).andExpect(status().isOk()).andExpect(jsonPath("$.settled.count").exists());
        call(get("/api/loans/dashboard?collectionType=DAILY")).andExpect(status().isOk());
        call(get("/api/loans/reports/principal-balance")).andExpect(status().isOk());
        call(get("/api/loans/reports/balance-sheet?collectionType=WEEKLY")).andExpect(status().isOk());
        call(get("/api/loans/999999")).andExpect(status().isNotFound());
        call(get("/api/loans?status=WRONG")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("status has a wrong value"));
        call(get("/api/loans?sort=anything,desc")).andExpect(status().isOk());
    }

    /** Two PCs open the same loan. The first to finish wins; the other is told to refresh. */
    @Test
    void secondSaveOnTheSameLoanIsRejected() throws Exception {
        connectAccounting();
        long loan = createLoan(loanJson(createCustomer("Anbu", "9876522222"), "MONTHLY", today.minusDays(5)));
        DefaultChargeRequest charge = new DefaultChargeRequest(new BigDecimal("50"), today, null);

        assertThrows(OptimisticLockingFailureException.class, () -> transaction.executeWithoutResult(pcOne -> {
            receiptService.addDefaultCharge(loan, charge);
            CompletableFuture.runAsync(() -> receiptService.addDefaultCharge(loan, charge))
                    .orTimeout(10, TimeUnit.SECONDS).join();
        }));
        assertEquals(1, count("SELECT count(*) FROM loan_default_charge WHERE loan_id = " + loan));
    }

    private String loanJson(long customer, String type, LocalDate date) {
        return "{\"customerId\":" + customer + ",\"collectionType\":\"" + type + "\",\"amount\":100000,"
                + "\"monthlyRate\":2,\"loanDate\":\"" + date + "\",\"documentCharge\":100,\"payFromLedgerId\":1,"
                + "\"guarantors\":[{\"name\":\"Kumar\",\"phone\":\"9000000000\"}]}";
    }

    private long createLoan(String json) throws Exception {
        return created(send(post("/api/loans"), json));
    }

    private long createCustomer(String name, String phone) throws Exception {
        return created(send(post("/api/customers"), "{\"name\":\"" + name + "\",\"phone\":\"" + phone
                + "\",\"aadhaarNo\":\"123456789012\",\"panNo\":\"ABCDE1234F\"}"));
    }

    private long created(ResultActions result) throws Exception {
        String body = result.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private ResultActions call(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request);
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String json) throws Exception {
        return mvc.perform(request.contentType("application/json").content(json));
    }

    private long voucher(Loan loan, String type, Long debit, Long credit,
                         BigDecimal amount) {
        long debitLedger = debit != null ? debit : loan.getLedgerId();
        long voucher = id("INSERT INTO voucher (branch_id, fy_id, loan_id, type, voucher_no, voucher_date) "
                        + "VALUES (?, 1, ?, ?, ?, ?) RETURNING id",
                loan.getBranchId(), loan.getId(), type, voucherNo.incrementAndGet(), loan.getLoanDate());
        jdbc.update("INSERT INTO voucher_line (voucher_id, line_no, ledger_id, debit) VALUES (?, 1, ?, ?)",
                voucher, debitLedger, amount);
        jdbc.update("INSERT INTO voucher_line (voucher_id, line_no, ledger_id, credit) VALUES (?, 2, ?, ?)",
                voucher, credit, amount);
        return voucher;
    }

    private long cash() {
        return ledger("CASH");
    }

    private long ledger(String code) {
        return id("SELECT id FROM ledger WHERE code = ?", code);
    }

    private long id(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    private long count(String sql) {
        return jdbc.queryForObject(sql, Long.class);
    }
}
