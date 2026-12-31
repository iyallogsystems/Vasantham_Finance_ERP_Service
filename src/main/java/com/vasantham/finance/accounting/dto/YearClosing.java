package com.vasantham.finance.accounting.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * What closing a year does, or did. A negative profit is a loss. While problems is not empty, the year cannot be
 * closed.
 */
public record YearClosing(FinancialYearResponse year, BigDecimal income, BigDecimal expenses, BigDecimal profit,
                          BigDecimal drawings, List<BranchVoucher> vouchers, List<String> problems) {

    /** The closing voucher of one branch. The id is null in a preview. */
    public record BranchVoucher(Long branchId, Long voucherId, List<Line> lines) {
    }

    public record Line(Long ledgerId, String ledgerName, BigDecimal debit, BigDecimal credit) {
    }
}
