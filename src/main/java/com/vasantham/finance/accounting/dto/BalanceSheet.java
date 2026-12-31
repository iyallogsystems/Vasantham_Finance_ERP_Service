package com.vasantham.finance.accounting.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * A profit is counted in the liabilities total and a loss (negative) in the assets total. Earlier profit is what
 * past years earned but was not moved to capital, because those years are not closed.
 */
public record BalanceSheet(LocalDate asOn, List<GroupTotal> liabilities, List<GroupTotal> assets,
                           BigDecimal profitThisYear, BigDecimal profitEarlierYears,
                           BigDecimal totalLiabilities, BigDecimal totalAssets) {
}
