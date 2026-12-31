package com.vasantham.finance.accounting.dto;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

/** Interest includes what was cut upfront and is less refunds. Closing balance is cash and all banks. */
public record MonthlyReport(List<Month> months) {

    public record Month(YearMonth month, BigDecimal loansGiven, BigDecimal principalCollected, BigDecimal interest,
                        BigDecimal defaultIncome, BigDecimal otherIncome, BigDecimal expenses,
                        BigDecimal closingBalance) {
    }
}
