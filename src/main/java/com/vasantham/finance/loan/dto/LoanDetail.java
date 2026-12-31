package com.vasantham.finance.loan.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record LoanDetail(LoanSummary loan, BigDecimal documentCharge, BigDecimal remainingPrincipal,
                         BigDecimal pendingInterest, BigDecimal interestInAdvance,
                         BigDecimal pendingDefault, LocalDate nextInterestDate,
                         List<Guarantor> guarantors, Closure closure) {

    public record Guarantor(Long id, String name, String phone, String relationship) {
    }

    /** Null while the loan is active. */
    public record Closure(LocalDate closedDate, BigDecimal totalDue, BigDecimal amountReceived,
                          BigDecimal amountWaived, BigDecimal interestRefund, String reason) {
    }
}
