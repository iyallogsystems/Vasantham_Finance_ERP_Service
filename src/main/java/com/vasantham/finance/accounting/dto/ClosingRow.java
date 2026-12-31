package com.vasantham.finance.accounting.dto;

import com.vasantham.finance.accounting.enums.AccountSide;

import java.math.BigDecimal;

/** An income, expense or drawings ledger with its total for the year. Debit positive. */
public record ClosingRow(Long branchId, Long ledgerId, String ledgerName, AccountSide side, boolean active,
                         BigDecimal net) {
}
