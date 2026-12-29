package com.vasantham.finance.loan.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * What is owed on a loan on one day.
 *
 * @param pendingDays      days since the oldest unpaid interest date
 * @param currentMonthPaid interest already received for the running month; the most that can be refunded
 * @param lastReceiptDate  null when nothing has been received
 */
public record LoanPosition(BigDecimal principal, BigDecimal interest, BigDecimal defaultAmount, long pendingDays,
                           LocalDate nextInterestDate, BigDecimal currentMonthPaid, LocalDate lastReceiptDate) {

    public BigDecimal totalDue() {
        return principal.add(interest).add(defaultAmount);
    }
}
