package com.vasantham.finance.loan.service;

import com.jayway.jsonpath.JsonPath;
import com.vasantham.finance.common.security.CurrentUser;
import com.vasantham.finance.loan.dto.DefaultChargeRequest;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Runs every API against a real database, with the real accounting module.
 * It WRITES DATA: run it only against a throwaway database, with FINANCE_TEST_DATABASE=disposable.
 */
@SpringBootTest(properties = "finance.documents.storage-path=build/test-documents")
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "FINANCE_TEST_DATABASE", matches = "disposable")
class ApiIntegrationTest {

    private static final String ALREADY_SAVED = "This entry was already saved. Refresh to see it";

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionTemplate transaction;
    @Autowired LoanReceiptService receiptService;
    @MockitoSpyBean CurrentUser currentUser;

    private final LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
    private long admin;

    @BeforeEach
    void setUp() throws Exception {
        admin = id("INSERT INTO app_user (branch_id, username, password_hash) "
                + "VALUES (1, 'test' || nextval('customer_code_seq'), 'x') RETURNING id");
        jdbc.update("INSERT INTO role (name) VALUES ('ADMIN') ON CONFLICT DO NOTHING");
        jdbc.update("INSERT INTO user_role (user_id, role_id) SELECT ?, id FROM role WHERE name = 'ADMIN'", admin);
        doReturn(Optional.of(admin)).when(currentUser).id();
        doReturn(admin).when(currentUser).requireId();
        addCash(1_000_000);
    }

    @Test
    void customerApis() throws Exception {
        String phone = "9" + String.format("%09d", System.nanoTime() % 1_000_000_000);
        long customer = createCustomer("Ravi Kumar", phone);

        call(get("/api/customers/" + customer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.aadhaarMasked").value("XXXX XXXX 9012"))
                .andExpect(jsonPath("$.panMasked").value("XXXXXX234F"));
        call(get("/api/customers/" + customer + "/identity")).andExpect(jsonPath("$.aadhaarNo").value("123456789012"));
        call(get("/api/customers?phone=" + phone + "&name=ravi")).andExpect(jsonPath("$.totalElements").value(1));
        call(get("/api/customers?phone=" + phone.substring(3) + "&name=ravi")).andExpect(jsonPath("$.totalElements").value(1));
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

        long loan = createLoan(request);
        String base = "/api/loans/" + loan;
        assertEquals(List.of("PAYMENT CASH -98000.00, INTEREST -2000.00, LOAN 100000.00",
                "RECEIPT CASH 100.00, DOCCHARGE -100.00"), vouchersOf(loan));
        assertEquals(2, count("SELECT count(*) FROM voucher WHERE source = 'LOAN_SCREEN' AND created_by = " + admin
                + " AND voucher_date = '" + loanDate + "' AND loan_id = " + loan));

        call(get(base)).andExpect(jsonPath("$.pendingInterest").value(4000.0))
                .andExpect(jsonPath("$.guarantors.length()").value(1));
        call(get("/api/loans?status=ACTIVE&collectionType=MONTHLY&name=meen&phone=98765&amount=100000&rate=2&loanDate="
                + loanDate)).andExpect(status().isOk()).andExpect(jsonPath("$.content[0].customerName").value("Meena"));
        call(get("/api/loans/pending-interest")).andExpect(status().isOk());
        call(get("/api/loans/interest-due")).andExpect(status().isOk());

        String due = "{\"amount\":5000,\"date\":\"" + today + "\",\"receivedInLedgerId\":" + cash() + "}";
        send(post(base + "/receipts/preview"), due).andExpect(jsonPath("$.interestCleared").value(4000.0))
                .andExpect(jsonPath("$.interestInAdvance").value(1000.0));
        send(post(base + "/receipts"), due).andExpect(status().isCreated());
        call(get(base + "/receipts")).andExpect(jsonPath("$.length()").value(1));
        call(get(base + "/instalments")).andExpect(jsonPath("$.length()").value(0));
        send(post(base + "/receipts"), due.replace("5000", "500000")).andExpect(status().isBadRequest());
        send(post(base + "/receipts"), due.replace(today.toString(), today.plusDays(1).toString()))
                .andExpect(status().isBadRequest());

        send(post(base + "/default-charges"), "{\"amount\":500,\"date\":\"" + today + "\"}")
                .andExpect(status().isCreated());
        call(get(base + "/default-charges")).andExpect(jsonPath("$.length()").value(1));
        call(get("/api/customers/" + customer + "/loans")).andExpect(jsonPath("$[0].defaultAmount").value(500.0));
        String pledgeBody = send(post(base + "/pledges"),
                "{\"itemType\":\"GOLD\",\"description\":\"Chain\",\"receivedDate\":\"" + today + "\"}")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        int pledge = JsonPath.read(pledgeBody, "$.id");
        call(get(base + "/pledges")).andExpect(jsonPath("$[0].status").value("HELD"));

        send(post(base + "/closure/preview"), "{\"date\":\"" + today + "\",\"interestRefund\":500}")
                .andExpect(jsonPath("$.totalDue").value(100500.0)).andExpect(jsonPath("$.netToPay").value(100000.0));
        String close = "{\"date\":\"" + today + "\",\"receivedInLedgerId\":" + cash() + ",\"interestRefund\":500}";
        send(post(base + "/close"), close.replace(":500}", ":999999}")).andExpect(status().isBadRequest());
        send(post(base + "/close"), close).andExpect(status().isConflict());
        send(post(base + "/pledges/" + pledge + "/return"),
                "{\"returnedDate\":\"" + today + "\",\"returnedTo\":\"Meena\"}").andExpect(status().isConflict());   // still active, no approval
        String closeAndReturn = close.replace(":500}", ":500,\"returnedPledgeIds\":[" + pledge
                + "],\"returnedTo\":\"Meena\"}");
        send(post(base + "/close"), closeAndReturn).andExpect(status().isOk())
               .andExpect(jsonPath("$.status").value("CLOSED"));
        call(get(base + "/pledges")).andExpect(jsonPath("$[0].status").value("RETURNED"));
        send(post(base + "/close"), close).andExpect(status().isConflict());
        assertEquals(List.of("RECEIPT CASH 5000.00, INTEREST -5000.00",
                "RECEIPT CASH 100500.00, DEFAULT -500.00, LOAN -100000.00",
                "PAYMENT CASH -500.00, INTEREST 500.00"), vouchersOf(loan).subList(2, 5));
        assertBooksMatch(loan, 0);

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
        long loan = createLoan(loanJson(customer, "DAILY", today.minusDays(10)));
        String settle = "{\"date\":\"" + today + "\",\"receivedInLedgerId\":" + cash() + ",\"amount\":90000,"
                + "\"reason\":\"Hardship\",\"approvedByUserId\":" + admin + "}";

        send(post("/api/loans/" + loan + "/settle"), settle.replace("\"approvedByUserId\":" + admin,
                "\"approvedByUserId\":999999")).andExpect(status().isConflict());
        send(post("/api/loans/" + loan + "/settle"), settle).andExpect(status().isOk())
                .andExpect(jsonPath("$.amountWaived").value(10000.0));
        assertEquals(List.of("RECEIPT CASH 90000.00, LOAN -90000.00", "JOURNAL LOAN -10000.00, WAIVER 10000.00"),
                vouchersOf(loan).subList(2, 4));
        assertBooksMatch(loan, 0);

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
        long loan = createLoan(loanJson(createCustomer("Anbu", "9876522222"), "MONTHLY", today.minusDays(5)));
        DefaultChargeRequest charge = new DefaultChargeRequest(new BigDecimal("50"), today, null);

        assertThrows(OptimisticLockingFailureException.class, () -> transaction.executeWithoutResult(pcOne -> {
            receiptService.addDefaultCharge(loan, charge);
            CompletableFuture.runAsync(() -> receiptService.addDefaultCharge(loan, charge))
                    .orTimeout(10, TimeUnit.SECONDS).join();
        }));
        assertEquals(1, count("SELECT count(*) FROM loan_default_charge WHERE loan_id = " + loan));
    }

    @Test
    void partRepaymentWithRefund() throws Exception {
        long loan = createLoan(loanJson(createCustomer("Devi", "9876533333"), "MONTHLY", today.minusDays(5)));
        String repay = "{\"date\":\"" + today + "\",\"receivedInLedgerId\":" + cash()
                + ",\"principal\":40000,\"interestRefund\":300,\"requestId\":\"" + UUID.randomUUID() + "\"}";

        send(post("/api/loans/" + loan + "/repayments"), repay).andExpect(status().isCreated())
                .andExpect(jsonPath("$.refundVoucherId").isNumber());
        send(post("/api/loans/" + loan + "/repayments"), repay).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(ALREADY_SAVED));

        assertEquals(List.of("RECEIPT CASH 40000.00, LOAN -40000.00", "PAYMENT CASH -300.00, INTEREST 300.00"),
                vouchersOf(loan).subList(2, 4));
        assertBooksMatch(loan, 60000);
        call(get("/api/loans/" + loan)).andExpect(jsonPath("$.remainingPrincipal").value(60000.0));
    }

    /** The second click must not save, and must say so even when the amount no longer fits. */
    @Test
    void doubleClickSavesOnce() throws Exception {
        long customer = createCustomer("Banu", "9876544444");
        String request = withRequestId(loanJson(customer, "MONTHLY", today.minusMonths(1).minusDays(3)));
        long loan = createLoan(request);
        send(post("/api/loans"), request).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(ALREADY_SAVED));
        assertEquals(1, count("SELECT count(*) FROM loan WHERE customer_id = " + customer));

        String due = withRequestId("{\"amount\":4000,\"date\":\"" + today + "\",\"receivedInLedgerId\":" + cash() + "}");
        send(post("/api/loans/" + loan + "/receipts"), due).andExpect(status().isCreated());
        send(post("/api/loans/" + loan + "/receipts"), due).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(ALREADY_SAVED));
        assertEquals(1, count("SELECT count(*) FROM loan_receipt WHERE loan_id = " + loan));

        String together = withRequestId(loanJson(customer, "MONTHLY", today));
        List<CompletableFuture<Integer>> clicks = IntStream.range(0, 4)
                .mapToObj(i -> CompletableFuture.supplyAsync(() -> {
                    try {
                        return send(post("/api/loans"), together).andReturn().getResponse().getStatus();
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                })).toList();
        List<Integer> results = clicks.stream().map(CompletableFuture::join).sorted().toList();
        assertEquals(List.of(201, 409, 409, 409), results);
        assertEquals(2, count("SELECT count(*) FROM loan WHERE customer_id = " + customer));
    }

    /** Accounting refuses, so neither the loan nor its ledger is left behind. */
    @Test
    void refusedVoucherSavesNothing() throws Exception {
        long customer = createCustomer("Gopal", "9876555555");
        String request = loanJson(customer, "MONTHLY", today);
        long ledgersBefore = count("SELECT count(*) FROM ledger");
        String cash = "\"payFromLedgerId\":" + cash();

        send(post("/api/loans"), request.replace("\"amount\":100000", "\"amount\":900000000"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(startsWith("Cash has only")));
        send(post("/api/loans"), request.replace(cash, "\"payFromLedgerId\":" + ledger("CAPITAL")))
                .andExpect(status().isBadRequest());
        send(post("/api/loans"), request.replace(cash, "\"payFromLedgerId\":99999999"))
                .andExpect(status().isBadRequest());
        assertEquals(0, count("SELECT count(*) FROM loan WHERE customer_id = " + customer));
        assertEquals(ledgersBefore, count("SELECT count(*) FROM ledger"));

        long loan = createLoan(request);
        send(post("/api/loans/" + loan + "/receipts"), "{\"amount\":500,\"date\":\"" + today
                + "\",\"receivedInLedgerId\":" + ledger("INTEREST") + "}").andExpect(status().isBadRequest());
        assertEquals(0, count("SELECT count(*) FROM loan_receipt WHERE loan_id = " + loan));
        long voucher = count("SELECT min(id) FROM voucher WHERE loan_id = " + loan);
        send(post("/api/accounting/vouchers/" + voucher + "/cancel"), "{\"reason\":\"Test\"}")
                .andExpect(status().isConflict());
    }

    private static String withRequestId(String json) {
        return "{\"requestId\":\"" + UUID.randomUUID() + "\"," + json.substring(1);
    }

    /** The loan's posted vouchers in order. Lines are by ledger code, debit positive; the loan's own ledger is LOAN. */
    private List<String> vouchersOf(long loan) {
        return jdbc.queryForList("""
                SELECT v.type || ' ' || string_agg(x.code || ' ' || (vl.debit - vl.credit), ', ' ORDER BY x.code)
                  FROM voucher v
                  JOIN voucher_line vl ON vl.voucher_id = v.id
                  JOIN loan ln ON ln.id = v.loan_id
                  CROSS JOIN LATERAL (SELECT CASE WHEN l.id = ln.ledger_id THEN 'LOAN' ELSE l.code END AS code
                                        FROM ledger l WHERE l.id = vl.ledger_id) x
                 WHERE v.loan_id = ? AND v.status = 'POSTED'
                 GROUP BY v.id, v.type ORDER BY v.id""", String.class, loan);
    }

    /** The loan ledger holds the outstanding principal, and every stored balance equals its voucher lines. */
    private void assertBooksMatch(long loan, int principal) {
        assertEquals(0, new BigDecimal(principal).compareTo(jdbc.queryForObject("SELECT b.balance FROM ledger_balance b "
                + "JOIN loan l ON l.ledger_id = b.ledger_id WHERE l.id = ?", BigDecimal.class, loan)));
        assertEquals(0, count("""
                SELECT count(*) FROM ledger_balance b
                 WHERE b.balance <> (SELECT COALESCE(SUM(vl.debit - vl.credit), 0) FROM voucher_line vl
                                       JOIN voucher v ON v.id = vl.voucher_id
                                      WHERE v.status = 'POSTED' AND vl.ledger_id = b.ledger_id)
                    OR b.balance <> (SELECT COALESCE(SUM(d.debit - d.credit), 0) FROM ledger_daily_balance d
                                      WHERE d.ledger_id = b.ledger_id)"""));
    }

    private void addCash(int amount) throws Exception {
        send(post("/api/accounting/vouchers"), "{\"type\":\"OPENING\",\"voucherDate\":\"" + today
                + "\",\"lines\":[{\"ledgerId\":" + cash() + ",\"debit\":" + amount + "},{\"ledgerId\":"
                + ledger("CAPITAL") + ",\"credit\":" + amount + "}]}").andExpect(status().isCreated());
    }

    private String loanJson(long customer, String type, LocalDate date) {
        return "{\"customerId\":" + customer + ",\"collectionType\":\"" + type + "\",\"amount\":100000,"
                + "\"monthlyRate\":2,\"loanDate\":\"" + date + "\",\"documentCharge\":100,\"payFromLedgerId\":" + cash() + ","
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
