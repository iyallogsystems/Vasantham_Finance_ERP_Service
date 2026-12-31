package com.vasantham.finance.accounting.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * The system amount is what the count or statement should show: the balance in the books, less bank entries the
 * statement does not show yet. Entries are for bank accounts only. Saved is null until the day is checked.
 */
public record Matching(Long ledgerId, String ledgerName, LocalDate date, BigDecimal bookBalance,
                       BigDecimal notOnStatement, BigDecimal systemAmount, List<BankEntry> entries,
                       SavedMatch saved) {
}
