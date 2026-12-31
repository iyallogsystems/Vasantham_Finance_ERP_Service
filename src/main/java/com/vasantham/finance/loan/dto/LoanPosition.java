package com.vasantham.finance.loan.dto;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

/**
 * What is owed on a loan on one day.
 *
 * @param pendingDays      days since the oldest unpaid interest date
 * @param currentMonthPaid interest received for the running month, less refunds already given; the most that can be
 *                         refunded while the loan continues
 * @param interestInAdvance interest received for months that have not started
 * @param nextInterest     interest for the next month on today's principal
 * @param lastReceiptDate  null when nothing has been received
 */
public record LoanPosition(BigDecimal principal, BigDecimal interest, BigDecimal defaultAmount, long pendingDays,
                           LocalDate nextInterestDate, BigDecimal currentMonthPaid, BigDecimal interestInAdvance,
                           BigDecimal nextInterest, LocalDate lastReceiptDate) {

    public BigDecimal totalDue() {
        return principal.add(interest).add(defaultAmount);
    }

    /** The most a due can take: what is pending, and interest for one month ahead. Never principal. */
    public BigDecimal dueLimit() {
        return defaultAmount.add(interest).add(nextInterest.subtract(interestInAdvance).max(BigDecimal.ZERO));
    }

    /** Closing also gives back interest for months that will not happen. */
    public BigDecimal closingRefundLimit() {
        return currentMonthPaid.add(interestInAdvance);
    }

    /** The pending interest that belongs to a part of the principal. The rest belongs to what stays on loan. */
    public BigDecimal interestOn(BigDecimal part) {
        return principal.signum() == 0 ? BigDecimal.ZERO
                : interest.multiply(part).divide(principal, 2, RoundingMode.HALF_UP);
    }
}
