package com.vasantham.finance.loan.service;

import com.vasantham.finance.loan.dto.LoanPosition;
import com.vasantham.finance.loan.dto.PaymentSplit;
import com.vasantham.finance.loan.entity.Loan;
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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LoanBalanceServiceTest {

    private final LoanBalanceService balances = new LoanBalanceService(null, null, null, null,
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
        return balances.calculate(loan, List.of(receipts), List.of(), LocalDate.parse(date));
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
    void moneyIsSplitInTheConfiguredOrder() {
        LoanPosition owed = new LoanPosition(money("1000"), money("200"), money("50"), 0, LocalDate.EPOCH,
                BigDecimal.ZERO, null);
        PaymentSplitter splitter = new PaymentSplitter(new LoanRuleProperties("MAIN", 4,
                ordered(PaymentPart.DEFAULT, PaymentPart.INTEREST, PaymentPart.PRINCIPAL),
                ordered(PaymentPart.PRINCIPAL, PaymentPart.INTEREST, PaymentPart.DEFAULT)));

        PaymentSplit due = splitter.forDue(money("300"), owed);
        assertMoney("50", due.defaultAmount());
        assertMoney("200", due.interest());
        assertMoney("50", due.principal());

        PaymentSplit settlement = splitter.forSettlement(money("1100"), owed);
        assertMoney("1000", settlement.principal());
        assertMoney("100", settlement.interest());
        assertMoney("0", settlement.defaultAmount());
    }

    private static Set<PaymentPart> ordered(PaymentPart... parts) {
        return new LinkedHashSet<>(List.of(parts));
    }
}
