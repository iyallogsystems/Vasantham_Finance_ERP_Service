package com.vasantham.finance.loan.service;

import com.vasantham.finance.loan.dto.LoanPosition;
import com.vasantham.finance.loan.dto.MonthDue;
import com.vasantham.finance.loan.dto.PaymentSplit;
import com.vasantham.finance.loan.entity.Loan;
import com.vasantham.finance.loan.entity.LoanInterestDateChange;
import com.vasantham.finance.loan.entity.LoanReceipt;
import com.vasantham.finance.loan.enums.CollectionType;
import com.vasantham.finance.loan.enums.PaymentPart;
import com.vasantham.finance.loan.strategy.DailyInterestStrategy;
import com.vasantham.finance.loan.strategy.LoanRuleProperties;
import com.vasantham.finance.loan.strategy.MonthlyInterestStrategy;
import com.vasantham.finance.loan.strategy.PaymentSplitter;
import com.vasantham.finance.loan.strategy.WeeklyInterestStrategy;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LoanBalanceServiceTest {

    private final LoanBalanceService balances = new LoanBalanceService(null, null, null, null, null,
            List.of(new DailyInterestStrategy(), new WeeklyInterestStrategy(), new MonthlyInterestStrategy()));

    private static BigDecimal money(String value) {
        return new BigDecimal(value);
    }

    private static Loan loanOn(String date) {
        return new Loan(101, 1L, 1L, 1L, CollectionType.MONTHLY, money("100000"), money("2"), BigDecimal.ZERO,
                LocalDate.parse(date), 1L);
    }

    private static LoanReceipt paid(String date, String interest, String principal) {
        return new LoanReceipt(1L, 1L, LocalDate.parse(date), BigDecimal.ZERO, money(interest), money(principal));
    }

    private LoanPosition on(Loan loan, String date, LoanReceipt... receipts) {
        return balances.calculate(loan, List.of(receipts), List.of(), List.of(), LocalDate.parse(date));
    }

    private LoanPosition moved(String date, List<LoanInterestDateChange> changes, LoanReceipt... receipts) {
        return balances.calculate(loanOn("2026-01-05"), List.of(receipts), List.of(), changes, LocalDate.parse(date));
    }

    private static LoanInterestDateChange change(String oldDate, String newDate, String extra) {
        return new LoanInterestDateChange(1L, LocalDate.parse(oldDate), LocalDate.parse(newDate), money(extra), "x", 1L);
    }

    private static void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, money(expected).compareTo(actual), "expected " + expected + " but was " + actual);
    }

    @Test
    void firstMonthWasCutUpfrontSoNothingIsDueBeforeTheSameDateNextMonth() {
        LoanPosition p = on(loanOn("2026-01-05"), "2026-02-04");
        assertMoney("0", p.interest());
        assertEquals(LocalDate.parse("2026-02-05"), p.nextInterestDate());
        assertMoney("2000", p.currentMonthPaid());
    }

    @Test
    void interestIsDueInAdvanceOnTheMonthlyDate() {
        LoanPosition p = on(loanOn("2026-01-05"), "2026-02-05");
        assertMoney("2000", p.interest());
        assertMoney("0", p.currentMonthPaid());
        assertEquals(0, p.pendingDays());
    }

    @Test
    void monthLengthDoesNotChangeTheAmountAndShortMonthsUseTheirLastDay() {
        Loan loan = loanOn("2026-01-31");
        assertMoney("2000", on(loan, "2026-02-28").interest());
        assertMoney("2000", on(loan, "2026-03-30").interest());
        assertMoney("4000", on(loan, "2026-03-31").interest());
    }

    @Test
    void paymentsClearTheOldestMonthFirst() {
        LoanPosition p = on(loanOn("2026-01-05"), "2026-03-10", paid("2026-02-05", "2000", "0"));
        assertMoney("2000", p.interest());
        assertEquals(5, p.pendingDays());
    }

    @Test
    void repaidPrincipalLowersLaterMonthsOnly() {
        LoanReceipt repayment = paid("2026-02-05", "2000", "50000");
        assertMoney("0", on(loanOn("2026-01-05"), "2026-02-20", repayment).interest());
        assertMoney("1000", on(loanOn("2026-01-05"), "2026-03-05", repayment).interest());
    }

    @Test
    void interestPaidEarlyCoversTheNextMonthAndLeavesThePrincipal() {
        LoanReceipt early = paid("2026-02-03", "2000", "0");
        LoanPosition before = on(loanOn("2026-01-05"), "2026-02-04", early);
        assertMoney("100000", before.principal());
        assertMoney("2000", before.interestInAdvance());
        assertMoney("0", before.dueLimit());
        assertMoney("2000", before.currentMonthPaid());
        assertMoney("4000", before.closingRefundLimit());

        LoanPosition onDueDate = on(loanOn("2026-01-05"), "2026-02-05", early);
        assertMoney("0", onDueDate.interest());
        assertMoney("0", onDueDate.interestInAdvance());
        assertMoney("2000", onDueDate.currentMonthPaid());
        assertMoney("2000", on(loanOn("2026-01-05"), "2026-03-05", early).interest());
    }

    @Test
    void movingTheInterestDateChargesTheExtraDaysAndLaterMonthsFollowTheNewDate() {
        List<LoanInterestDateChange> changes = List.of(change("2026-03-05", "2026-03-10", "333"));
        LoanReceipt february = paid("2026-02-05", "2000", "0");

        assertMoney("0", moved("2026-03-04", changes, february).interest());
        LoanPosition extraDays = moved("2026-03-07", changes, february);
        assertMoney("333", extraDays.interest());
        assertEquals(LocalDate.parse("2026-03-10"), extraDays.nextInterestDate());
        assertMoney("2333", moved("2026-03-10", changes, february).interest());
        assertEquals(LocalDate.parse("2026-04-10"), moved("2026-04-05", changes, february).nextInterestDate());
        assertMoney("4333", moved("2026-04-10", changes, february).interest());
    }

    @Test
    void theInterestDateCanMoveMoreThanOnce() {
        List<LoanInterestDateChange> changes = List.of(change("2026-03-05", "2026-03-10", "0"),
                change("2026-05-10", "2026-05-20", "500"));
        assertMoney("8500", moved("2026-05-20", changes).interest());
        assertEquals(LocalDate.parse("2026-06-20"), moved("2026-05-20", changes).nextInterestDate());
    }

    @Test
    void refundCannotBeGivenTwiceInOneMonthAndDoesNotMakeInterestDueAgain() {
        LoanReceipt repayment = new LoanReceipt(1L, 1L, LocalDate.parse("2026-02-10"), BigDecimal.ZERO,
                money("2000"), money("50000"), money("700"), 2L);
        LoanPosition sameMonth = on(loanOn("2026-01-05"), "2026-02-20", repayment);
        assertMoney("0", sameMonth.interest());
        assertMoney("1300", sameMonth.currentMonthPaid());

        LoanPosition nextMonth = on(loanOn("2026-01-05"), "2026-03-06", repayment,
                paid("2026-03-05", "1000", "0"));
        assertMoney("0", nextMonth.interest());
        assertMoney("1000", nextMonth.currentMonthPaid());
    }

    @Test
    void monthListShowsTheComingDateWhatWasPaidEarlyAndWhatIsOld() {
        LoanReceipt february = paid("2026-02-05", "2000", "50000");
        assertDue("2026-02-05", "2000", "2000", "0", due("2026-02", List.of(), february));
        assertDue("2026-03-05", "1000", "0", "0", due("2026-03", List.of(), february));
        assertDue("2026-04-05", "1000", "0", "1000", due("2026-04", List.of(), february));
        // 1,500 in March clears March and half of April.
        assertDue("2026-04-05", "1000", "500", "0", due("2026-04", List.of(), february, paid("2026-03-05", "1500", "0")));
        // The first month was cut upfront.
        assertEquals(null, due("2026-01", List.of()).interestDate());
        assertMoney("0", due("2026-01", List.of()).total());
        // A moved date: the extra days and the new month both fall in March.
        assertDue("2026-03-05", "2333", "0", "2000", due("2026-03", List.of(change("2026-03-05", "2026-03-10", "333"))));
    }

    private MonthDue due(String month, List<LoanInterestDateChange> changes, LoanReceipt... receipts) {
        return balances.monthDue(loanOn("2026-01-05"), List.of(receipts), List.of(), changes, YearMonth.parse(month));
    }

    private static void assertDue(String date, String interest, String paid, String old, MonthDue due) {
        assertEquals(LocalDate.parse(date), due.interestDate());
        assertMoney(interest, due.interest());
        assertMoney(paid, due.paid());
        assertMoney(old, due.oldInterest());
    }

    @Test
    void moneyIsSplitInTheConfiguredOrder() {
        LoanPosition owed = new LoanPosition(money("1000"), money("200"), money("50"), 0, LocalDate.EPOCH,
                BigDecimal.ZERO, BigDecimal.ZERO, money("20"), null);
        PaymentSplitter splitter = new PaymentSplitter(new LoanRuleProperties("MAIN", 4,
                ordered(PaymentPart.DEFAULT, PaymentPart.INTEREST),
                ordered(PaymentPart.PRINCIPAL, PaymentPart.INTEREST, PaymentPart.DEFAULT)));

        PaymentSplit due = splitter.forDue(money("270"), owed);
        assertMoney("50", due.defaultAmount());
        assertMoney("220", due.interest());
        assertMoney("0", due.principal());
        assertMoney("270", owed.dueLimit());

        PaymentSplit settlement = splitter.forSettlement(money("1100"), owed);
        assertMoney("1000", settlement.principal());
        assertMoney("100", settlement.interest());
        assertMoney("0", settlement.defaultAmount());
    }

    private static Set<PaymentPart> ordered(PaymentPart... parts) {
        return new LinkedHashSet<>(List.of(parts));
    }
}
