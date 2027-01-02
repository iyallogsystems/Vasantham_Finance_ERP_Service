package com.vasantham.finance.loan.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * What one loan has to pay in a month. interestDate is null when no interest date falls in it.
 * interest is that month's own amount, and oldInterest is what is unpaid from earlier months.
 */
public record MonthDue(LocalDate interestDate, BigDecimal interest, BigDecimal paid, BigDecimal oldInterest,
                       BigDecimal defaultAmount) {

    public BigDecimal total() {
        return interest.subtract(paid).add(oldInterest).add(defaultAmount);
    }
}
