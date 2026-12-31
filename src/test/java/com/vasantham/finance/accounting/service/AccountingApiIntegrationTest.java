package com.vasantham.finance.accounting.service;

import com.jayway.jsonpath.JsonPath;
import com.vasantham.finance.accounting.dto.VoucherCommand;
import com.vasantham.finance.accounting.enums.VoucherSource;
import com.vasantham.finance.accounting.enums.VoucherType;
import com.vasantham.finance.common.error.Exception.BusinessException;
import com.vasantham.finance.common.security.CurrentUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Runs the accounting APIs against a real database. Each test uses ledgers of its own.
 * It WRITES DATA: run it only against a throwaway database, with FINANCE_TEST_DATABASE=disposable.
 */
@SpringBootTest(properties = "finance.documents.storage-path=build/test-documents")
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "FINANCE_TEST_DATABASE", matches = "disposable")
class AccountingApiIntegrationTest {

    private static final String API = "/api/accounting";

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionTemplate transaction;
    @Autowired VoucherService vouchers;
    @MockitoSpyBean CurrentUser currentUser;

    private final String tag = UUID.randomUUID().toString().substring(0, 8);
    private final LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
    private long cash;
    private long bank;
    private long income;
    private long rent;
    private long capital;
    private long drawings;

    @BeforeEach
    void setUp() throws Exception {
        long admin = user("admin");
        jdbc.update("INSERT INTO role (name) VALUES ('ADMIN') ON CONFLICT DO NOTHING");
        jdbc.update("INSERT INTO user_role (user_id, role_id) SELECT ?, id FROM role WHERE name = 'ADMIN'", admin);
        signIn(admin);
        cash = ledger("Cash " + tag, "Cash-in-hand");
        income = ledger("Fees " + tag, "Indirect Incomes");
        rent = ledger("Rent " + tag, "Indirect Expenses");
        bank = id(send(post(API + "/bank-accounts"), "{\"name\":\"Bank " + tag + "\"}").andExpect(status().isCreated()),
                "$.id");
        capital = one("SELECT id FROM ledger WHERE code = 'CAPITAL'");
        drawings = one("SELECT id FROM ledger WHERE code = 'DRAWINGS'");
    }

    @Test
    void ledgersAreAddedAndMadeInactive() throws Exception {
        call(get(API + "/account-groups")).andExpect(jsonPath("$.length()").value(11));
        call(get(API + "/ledgers?cashBank=true&active=true&search=" + tag)).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));
        call(get(API + "/ledgers/" + rent)).andExpect(jsonPath("$.code").value("RENT_" + tag.toUpperCase()))
                .andExpect(jsonPath("$.balance").value(0.0)).andExpect(jsonPath("$.side").value("EXPENSE"));
        call(get(API + "/ledgers/99999999")).andExpect(status().isNotFound());

        long group = one("SELECT id FROM account_group WHERE name = 'Indirect Expenses'");
        send(post(API + "/ledgers"), "{\"name\":\"RENT " + tag + "\",\"groupId\":" + group + "}")
                .andExpect(status().isConflict());
        send(post(API + "/ledgers"), "{\"name\":\"Rent-" + tag + "\",\"groupId\":" + group + "}")
                .andExpect(jsonPath("$.code").value("RENT_" + tag.toUpperCase() + "_2"));
        long banks = one("SELECT id FROM account_group WHERE name = 'Bank Accounts'");
        send(post(API + "/ledgers"), "{\"name\":\"Sneaky " + tag + "\",\"groupId\":" + banks + "}")
                .andExpect(status().isBadRequest());

        save("OPENING", today, cash, capital, 50);
        send(put(API + "/ledgers/" + cash), "{\"name\":\"Cash " + tag + "\",\"active\":false}")
                .andExpect(status().isConflict());
        send(put(API + "/ledgers/" + capital), "{\"name\":\"Owner's capital\",\"active\":false}")
                .andExpect(status().isConflict());
        send(put(API + "/ledgers/" + rent), "{\"name\":\"Old rent " + tag + "\",\"active\":false}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));
        send(post(API + "/vouchers"), voucher("PAYMENT", today, rent, cash, 10, null)).andExpect(status().isConflict());
    }

    @Test
    void onlyAdminsChangeBankAccounts() throws Exception {
        signIn(user("staff"));
        send(post(API + "/bank-accounts"), "{\"name\":\"Mine " + tag + "\"}").andExpect(status().isForbidden());
        send(put(API + "/bank-accounts/" + bank), "{\"name\":\"X\",\"active\":true}").andExpect(status().isForbidden());
        send(put(API + "/ledgers/" + bank), "{\"name\":\"X\",\"active\":true}").andExpect(status().isBadRequest());
        call(get(API + "/bank-accounts")).andExpect(status().isOk());
        save("OPENING", today, bank, capital, 10);
    }

    @Test
    void postingAndCancellingKeepsBalancesRight() throws Exception {
        List<Long> made = List.of(
                save("OPENING", today.minusDays(3), cash, capital, 1000),
                save("RECEIPT", today.minusDays(2), cash, income, 300),
                save("CONTRA", today.minusDays(1), bank, cash, 600),
                save("PAYMENT", today, rent, bank, 200),
                save("JOURNAL", today, rent, capital, 40));
        assertBalancesMatchLines();
        assertEquals(700, balance(cash));
        assertEquals(400, balance(bank));

        send(post(API + "/vouchers"), voucher("PAYMENT", today, rent, cash, 701, null))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Cash " + tag + " has only 700.00, so it would go below zero"));
        cancel(made.get(0)).andExpect(status().isConflict());
        for (long voucher : made.reversed()) {
            cancel(voucher).andExpect(status().isOk()).andExpect(jsonPath("$.voucher.status").value("CANCELLED"));
            assertBalancesMatchLines();
        }
        cancel(made.get(0)).andExpect(status().isConflict());
        assertEquals(0, balance(cash));
        call(get(API + "/vouchers?search=" + tag)).andExpect(jsonPath("$.totalElements").value(5));
        call(get(API + "/vouchers?type=CONTRA&search=" + tag + "&from=" + today.minusDays(1) + "&to=" + today))
                .andExpect(jsonPath("$.content[0].amount").value(600.0));
    }

    @Test
    void badVouchersAreRefused() throws Exception {
        String api = API + "/vouchers";
        send(post(api), voucher("CLOSING", today, rent, capital, 10, null)).andExpect(status().isBadRequest());
        send(post(api), voucher("RECEIPT", today.plusDays(1), cash, income, 10, null)).andExpect(status().isBadRequest());
        send(post(api), voucher("JOURNAL", today, rent, cash, 10, null)).andExpect(status().isBadRequest());
        send(post(api), voucher("RECEIPT", today, cash, 99999999, 10, null)).andExpect(status().isBadRequest());
        send(post(api), "{\"type\":\"RECEIPT\"}").andExpect(status().isBadRequest());
        call(get(api + "/99999999")).andExpect(status().isNotFound());
        assertBalancesMatchLines();
    }

    @Test
    void repeatedRequestPostsOnce() throws Exception {
        String key = UUID.randomUUID().toString();
        String body = voucher("RECEIPT", today, cash, income, 75, key);
        List<Long> ids = together(5, i -> id(send(post(API + "/vouchers"), body).andExpect(status().isCreated()),
                "$.voucher.id"));
        assertEquals(1, ids.stream().distinct().count());
        assertEquals(75, balance(cash));
        send(post(API + "/vouchers"), voucher("RECEIPT", today, cash, income, 80, key)).andExpect(status().isConflict());

        VoucherCommand command = new VoucherCommand(1L, VoucherType.RECEIPT, today, null, VoucherSource.LOAN_SCREEN,
                null, key, List.of(VoucherCommand.Line.debit(cash, BigDecimal.ONE),
                VoucherCommand.Line.credit(income, BigDecimal.ONE)));
        assertThrows(IllegalTransactionStateException.class, () -> vouchers.post(command));
        assertThrows(BusinessException.class, () -> transaction.execute(t -> vouchers.post(command)));
    }

    @Test
    void loanVouchersAreNotCancelledHere() throws Exception {
        long id = transaction.execute(t -> vouchers.post(new VoucherCommand(1L, VoucherType.RECEIPT, today, null,
                VoucherSource.LOAN_SCREEN, null, null, List.of(VoucherCommand.Line.debit(cash, BigDecimal.TEN),
                VoucherCommand.Line.credit(income, BigDecimal.TEN))))).id();
        cancel(id).andExpect(status().isConflict());
        assertEquals(0, new BigDecimal("10").compareTo(vouchers.balance(cash)));
    }

    /** Cash of 100 and ten payments of 30 at the same moment: exactly three fit. */
    @Test
    void paymentsAtTheSameMomentCannotOverspend() throws Exception {
        save("OPENING", today, cash, capital, 100);
        List<Integer> results = together(10, i -> send(post(API + "/vouchers"),
                voucher("PAYMENT", today, rent, cash, 30, null)).andReturn().getResponse().getStatus());
        assertEquals(3, results.stream().filter(s -> s == 201).count());
        assertEquals(7, results.stream().filter(s -> s == 409).count());
        assertEquals(10, balance(cash));
        assertBalancesMatchLines();
    }

    @Test
    void twoPeopleCancellingAtOnceReverseItOnce() throws Exception {
        long voucher = save("RECEIPT", today, cash, income, 90);
        List<Integer> results = together(4, i -> cancel(voucher).andReturn().getResponse().getStatus());
        assertEquals(1, results.stream().filter(s -> s == 200).count(), results.toString());
        assertEquals(3, results.stream().filter(s -> s == 409).count(), results.toString());
        assertEquals(0, balance(cash));
        assertBalancesMatchLines();
    }

    @Test
    void reports() throws Exception {
        LocalDate from = today.minusDays(3);
        save("OPENING", today.minusDays(4), cash, capital, 1000);
        save("RECEIPT", from, cash, income, 300);
        save("CONTRA", today.minusDays(1), bank, cash, 600);
        save("PAYMENT", today, rent, bank, 200);

        String book = "?from=" + from + "&to=" + today + "&ledgerId=";
        call(get(API + "/reports/books/LEDGER" + book + cash)).andExpect(status().isOk())
                .andExpect(jsonPath("$.opening").value(1000.0)).andExpect(jsonPath("$.closing").value(700.0))
                .andExpect(jsonPath("$.entries.content[0].balance").value(1300.0))
                .andExpect(jsonPath("$.entries.content[0].particulars").value("Fees " + tag));
        // The running balance is still right on the second page.
        call(get(API + "/reports/books/CASH" + book + cash + "&size=1&page=1"))
                .andExpect(jsonPath("$.entries.content[0].balance").value(700.0))
                .andExpect(jsonPath("$.entries.totalElements").value(2));
        call(get(API + "/reports/books/BANK" + book + bank)).andExpect(jsonPath("$.closing").value(400.0));
        call(get(API + "/reports/books/BANK" + book + cash)).andExpect(status().isBadRequest());
        call(get(API + "/reports/books/BANK")).andExpect(status().isOk());
        call(get(API + "/reports/books/ALL?size=5")).andExpect(status().isOk());
        call(get(API + "/reports/books/LEDGER")).andExpect(status().isBadRequest());

        String trial = body(call(get(API + "/reports/trial-balance")).andExpect(status().isOk()));
        assertEquals(number(trial, "$.totalDebit"), number(trial, "$.totalCredit"));
        assertEquals(List.of(700.0), JsonPath.read(trial, "$.rows[?(@.ledgerId == " + cash + ")].debit"));
        assertBalanceSheetMatches(today);

        String profit = body(call(get(API + "/reports/profit-loss?from=" + from + "&to=" + today)));
        assertEquals(List.of(300.0), JsonPath.read(profit, "$.income[*].ledgers[?(@.ledgerId == " + income + ")].amount"));
        assertEquals(List.of(200.0), JsonPath.read(profit, "$.expenses[*].ledgers[?(@.ledgerId == " + rent + ")].amount"));
        call(get(API + "/reports/profit-loss?from=" + today + "&to=" + from)).andExpect(status().isBadRequest());

        call(get(API + "/reports/day-book?size=3")).andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].lines.length()").value(greaterThanOrEqualTo(2)));

        String position = body(call(get(API + "/reports/cash-position?from=" + from + "&to=" + today)));
        assertEquals(List.of(-300.0), JsonPath.read(position, "$.accounts[?(@.ledgerId == " + cash + ")].operated"));
        assertEquals(4, (int) JsonPath.read(position, "$.days.length()"));
        assertEquals(number(position, "$.closing"), number(position, "$.days[3].total"));
        assertEquals(number(position, "$.closing"), number(position, "$.closingCash") + number(position, "$.closingBank"));
        call(get(API + "/reports/cash-position?from=2020-01-01")).andExpect(status().isBadRequest());

        call(get(API + "/reports/monthly?from=2026-04&to=2026-06")).andExpect(jsonPath("$.months.length()").value(3))
                .andExpect(jsonPath("$.months[0].month").value("2026-04"));
    }

    /** A branch of its own, because the loan tests write vouchers of the main branch without updating balances. */
    @Test
    void monthlyReportOfASecondBranch() throws Exception {
        long branch = one("INSERT INTO branch (code, name) VALUES (?, 'Test') RETURNING id", tag);
        long loans = ledger("Loan " + tag, "Loans & Advances (Asset)");
        long interest = one("SELECT id FROM ledger WHERE code = 'INTEREST'");
        LocalDate lastMonth = today.withDayOfMonth(1).minusDays(1);
        saveIn(branch, "OPENING", lastMonth, cash, capital, 1000);
        saveIn(branch, "PAYMENT", lastMonth, loans, cash, 400);
        saveIn(branch, "RECEIPT", today, cash, loans, 100);
        saveIn(branch, "RECEIPT", today, cash, interest, 30);
        saveIn(branch, "RECEIPT", today, bank, income, 7);
        saveIn(branch, "PAYMENT", today, rent, cash, 20);

        String url = "?branchId=" + branch + "&from=";
        call(get(API + "/reports/monthly" + url + lastMonth.toString().substring(0, 7))).andExpect(status().isOk())
                .andExpect(jsonPath("$.months.length()").value(2))
                .andExpect(jsonPath("$.months[0].loansGiven").value(400.0))
                .andExpect(jsonPath("$.months[0].closingBalance").value(600.0))
                .andExpect(jsonPath("$.months[1].principalCollected").value(100.0))
                .andExpect(jsonPath("$.months[1].interest").value(30.0))
                .andExpect(jsonPath("$.months[1].otherIncome").value(7.0))
                .andExpect(jsonPath("$.months[1].expenses").value(20.0))
                .andExpect(jsonPath("$.months[1].closingBalance").value(717.0));
        call(get(API + "/reports/cash-position" + url + today)).andExpect(jsonPath("$.opening").value(600.0))
                .andExpect(jsonPath("$.operated").value(117.0)).andExpect(jsonPath("$.closingCash").value(710.0))
                .andExpect(jsonPath("$.closingBank").value(7.0));
    }

    /** Uses 2020-21 and 2021-22, which do not exist until a voucher needs them. */
    @Test
    void yearEndClosing() throws Exception {
        LocalDate first = LocalDate.of(2020, 6, 1);
        LocalDate firstEnd = LocalDate.of(2021, 3, 31);
        LocalDate second = LocalDate.of(2021, 5, 1);
        save("OPENING", first, cash, capital, 1000);
        long receipt = save("RECEIPT", first, cash, income, 500);
        save("PAYMENT", first, rent, cash, 120);
        save("PAYMENT", first, drawings, cash, 50);
        save("RECEIPT", second, cash, income, 70);
        long year1 = one("SELECT id FROM financial_year WHERE code = '2020-21'");
        long year2 = one("SELECT id FROM financial_year WHERE code = '2021-22'");
        long current = one("SELECT id FROM financial_year WHERE ? BETWEEN start_date AND end_date", today);
        String years = API + "/financial-years/";
        String profitUrl = API + "/reports/profit-loss?from=2020-04-01&to=" + firstEnd;
        String profitBefore = body(call(get(profitUrl)));
        long capitalBefore = netOn(capital, firstEnd);
        double profit = number(profitBefore, "$.profit");
        long drawn = netOn(drawings, firstEnd);
        assertBalanceSheetMatches(second);

        send(post(years + year2 + "/close"), "").andExpect(status().isConflict());
        send(post(years + current + "/close"), "").andExpect(status().isConflict());
        call(get(years + year1 + "/closing/preview")).andExpect(jsonPath("$.problems.length()").value(0))
                .andExpect(jsonPath("$.profit").value(profit)).andExpect(jsonPath("$.vouchers[0].voucherId").isEmpty());

        String closed = body(send(post(years + year1 + "/close"), "").andExpect(status().isOk())
                .andExpect(jsonPath("$.year.closed").value(true)));
        long closing = ((Number) JsonPath.read(closed, "$.vouchers[0].voucherId")).longValue();
        try {
            assertEquals(0, netOn(income, firstEnd));
            assertEquals(0, netOn(rent, firstEnd));
            assertEquals(0, netOn(drawings, firstEnd));
            assertEquals(capitalBefore - profit + drawn, netOn(capital, firstEnd));   // capital is a credit balance
            assertBalancesMatchLines();
            assertEquals(profitBefore, body(call(get(profitUrl))));
            assertBalanceSheetMatches(firstEnd);
            assertBalanceSheetMatches(second);
            String trial = API + "/reports/trial-balance?asOn=" + firstEnd;
            assertEquals(List.of(), JsonPath.read(body(call(get(trial))), "$.rows[?(@.ledgerId == " + income + ")]"));
            assertEquals(List.of(500.0), JsonPath.read(body(call(get(trial + "&includeClosing=false"))),
                    "$.rows[?(@.ledgerId == " + income + ")].credit"));

            send(post(years + year1 + "/close"), "").andExpect(status().isConflict());
            send(post(API + "/vouchers"), voucher("RECEIPT", first, cash, income, 1, null)).andExpect(status().isConflict());
            send(post(API + "/vouchers"), voucher("RECEIPT", LocalDate.of(2018, 5, 5), cash, income, 1, null))
                    .andExpect(status().isConflict());
            cancel(receipt).andExpect(status().isConflict());
            cancel(closing).andExpect(status().isConflict());

            send(post(years + year2 + "/close"), "").andExpect(status().isOk());
            send(post(years + year1 + "/reopen"), "{\"reason\":\"Fix\"}").andExpect(status().isConflict());
            send(post(years + year2 + "/reopen"), "{\"reason\":\"Fix\"}").andExpect(status().isOk());
        } finally {
            send(post(years + year1 + "/reopen"), "{\"reason\":\"Fix\"}").andExpect(status().isOk());
        }
        assertEquals(-500, netOn(income, firstEnd));
        assertEquals(capitalBefore, netOn(capital, firstEnd));
        assertBalancesMatchLines();
        call(get(API + "/vouchers/" + closing)).andExpect(jsonPath("$.voucher.status").value("CANCELLED"));
        cancel(receipt).andExpect(status().isOk());
    }

    @Test
    void matching() throws Exception {
        save("OPENING", today.minusDays(1), cash, capital, 100);
        String check = "{\"ledgerId\":%d,\"date\":\"%s\",\"countedAmount\":%d%s}";
        send(post(API + "/matching"), check.formatted(cash, today, 90, "")).andExpect(status().isBadRequest());
        send(post(API + "/matching"), check.formatted(cash, today, 90, ",\"remarks\":\"Short\""))
                .andExpect(status().isOk()).andExpect(jsonPath("$.difference").value(-10.0));
        send(post(API + "/matching"), check.formatted(cash, today, 100, "")).andExpect(jsonPath("$.difference").value(0.0));
        call(get(API + "/matching/history?ledgerId=" + cash)).andExpect(jsonPath("$.totalElements").value(1));
        call(get(API + "/matching?ledgerId=" + rent)).andExpect(status().isBadRequest());

        save("OPENING", today.minusDays(1), bank, capital, 500);
        save("PAYMENT", today, rent, bank, 80);
        String url = API + "/matching?ledgerId=" + bank;
        String before = body(call(get(url)).andExpect(jsonPath("$.bookBalance").value(420.0))
                .andExpect(jsonPath("$.systemAmount").value(0.0)).andExpect(jsonPath("$.entries.length()").value(2)));
        long opening = ((Number) JsonPath.read(before, "$.entries[0].lineId")).longValue();
        long payment = ((Number) JsonPath.read(before, "$.entries[1].lineId")).longValue();
        String dates = "{\"ledgerId\":" + bank + ",\"entries\":[{\"lineId\":%d,\"bankDate\":%s},{\"lineId\":%d,\"bankDate\":%s}]}";
        String now = "\"" + today + "\"";

        send(put(API + "/matching/bank-dates"), dates.formatted(opening, now, payment, "\"" + today.minusDays(1) + "\""))
                .andExpect(status().isBadRequest());
        send(put(API + "/matching/bank-dates"), dates.formatted(opening, now, 99999999, now)).andExpect(status().isConflict());
        send(put(API + "/matching/bank-dates"), dates.formatted(opening, now, payment, "null"))
                .andExpect(status().isNoContent());
        call(get(url)).andExpect(jsonPath("$.systemAmount").value(500.0)).andExpect(jsonPath("$.notOnStatement").value(-80.0));
        send(put(API + "/matching/bank-dates"), dates.formatted(opening, "null", payment, now))
                .andExpect(status().isNoContent());
        call(get(url)).andExpect(jsonPath("$.systemAmount").value(-80.0));
        assertBalancesMatchLines();
    }

    @Test
    void nextNumberIsTheOneGiven() throws Exception {
        int next = Integer.parseInt(body(call(get(API + "/vouchers/next-number?type=JOURNAL"))));
        send(post(API + "/vouchers"), voucher("JOURNAL", today, rent, capital, 5, null))
                .andExpect(jsonPath("$.voucher.voucherNo").value(next));
    }

    // ----- helpers -----

    /** Both stored balance tables against the voucher lines, for this test's ledgers. */
    private void assertBalancesMatchLines() {
        for (long ledger : List.of(cash, bank, income, rent)) {
            String lines = "SELECT COALESCE(SUM(vl.debit - vl.credit), 0) FROM voucher_line vl "
                    + "JOIN voucher v ON v.id = vl.voucher_id WHERE v.status = 'POSTED' AND vl.ledger_id = " + ledger;
            BigDecimal expected = jdbc.queryForObject(lines, BigDecimal.class);
            BigDecimal stored = jdbc.queryForObject("SELECT balance FROM ledger_balance WHERE ledger_id = " + ledger,
                    BigDecimal.class);
            assertEquals(0, expected.compareTo(stored), () -> "lines " + expected + ", stored " + stored);
            assertEquals(0, one("""
                    SELECT count(*) FROM
                      (SELECT txn_date, debit, credit FROM ledger_daily_balance
                        WHERE ledger_id = ? AND (debit <> 0 OR credit <> 0)) d
                      FULL JOIN
                      (SELECT v.voucher_date, SUM(vl.debit) AS debit, SUM(vl.credit) AS credit
                         FROM voucher_line vl JOIN voucher v ON v.id = vl.voucher_id
                        WHERE v.status = 'POSTED' AND vl.ledger_id = ? GROUP BY v.voucher_date) l
                      ON l.voucher_date = d.txn_date
                     WHERE (d.debit, d.credit) IS DISTINCT FROM (l.debit, l.credit)""", ledger, ledger));
        }
    }

    private void assertBalanceSheetMatches(LocalDate date) throws Exception {
        String sheet = body(call(get(API + "/reports/balance-sheet?asOn=" + date)).andExpect(status().isOk()));
        assertEquals(number(sheet, "$.totalAssets"), number(sheet, "$.totalLiabilities"));
        assertTrue(number(sheet, "$.totalAssets") > 0);
    }

    private long netOn(long ledger, LocalDate date) {
        return one("SELECT COALESCE(SUM(debit - credit), 0)::bigint FROM ledger_daily_balance "
                + "WHERE ledger_id = ? AND txn_date <= ?", ledger, date);
    }

    private long balance(long ledger) {
        return one("SELECT balance::bigint FROM ledger_balance WHERE ledger_id = ?", ledger);
    }

    private long save(String type, LocalDate date, long debit, long credit, int amount) throws Exception {
        return id(send(post(API + "/vouchers"), voucher(type, date, debit, credit, amount, null))
                .andExpect(status().isCreated()), "$.voucher.id");
    }

    private void saveIn(long branch, String type, LocalDate date, long debit, long credit, int amount) throws Exception {
        String body = voucher(type, date, debit, credit, amount, null).replaceFirst("\\{", "{\"branchId\":" + branch + ",");
        send(post(API + "/vouchers"), body).andExpect(status().isCreated());
    }

    private String voucher(String type, LocalDate date, long debit, long credit, int amount, String requestId) {
        return ("{\"type\":\"%s\",\"voucherDate\":\"%s\",\"narration\":\"Test %s\",\"requestId\":%s,"
                + "\"lines\":[{\"ledgerId\":%d,\"debit\":%d},{\"ledgerId\":%d,\"credit\":%d}]}")
                .formatted(type, date, tag, requestId == null ? null : "\"" + requestId + "\"", debit, amount, credit, amount);
    }

    private ResultActions cancel(long voucher) throws Exception {
        return send(post(API + "/vouchers/" + voucher + "/cancel"), "{\"reason\":\"Test\"}");
    }

    private long ledger(String name, String group) throws Exception {
        long groupId = one("SELECT id FROM account_group WHERE name = ?", group);
        return id(send(post(API + "/ledgers"), "{\"name\":\"" + name + "\",\"groupId\":" + groupId + "}")
                .andExpect(status().isCreated()), "$.id");
    }

    private long user(String name) {
        return one("INSERT INTO app_user (branch_id, username, password_hash) VALUES (1, ?, 'x') RETURNING id",
                name + tag);
    }

    private void signIn(long user) {
        doReturn(Optional.of(user)).when(currentUser).id();
        doReturn(user).when(currentUser).requireId();
    }

    private interface Action<T> {
        T run(int i) throws Exception;
    }

    private static <T> List<T> together(int times, Action<T> action) {
        List<CompletableFuture<T>> running = IntStream.range(0, times)
                .mapToObj(i -> CompletableFuture.supplyAsync(() -> {
                    try {
                        return action.run(i);
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                })).toList();
        return running.stream().map(CompletableFuture::join).toList();
    }

    private ResultActions call(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request);
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String json) throws Exception {
        return mvc.perform(request.contentType("application/json").content(json));
    }

    private static String body(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString();
    }

    private static long id(ResultActions result, String path) throws Exception {
        return ((Number) JsonPath.read(body(result), path)).longValue();
    }

    private static double number(String json, String path) {
        return ((Number) JsonPath.read(json, path)).doubleValue();
    }

    private long one(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }
}
