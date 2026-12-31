package com.vasantham.finance.accounting.dto;

import java.math.BigDecimal;

/** What posting needs to know about a ledger. The balance is debit positive. */
public record LedgerFacts(Long id, String name, Long branchId, boolean active, boolean cashBank, BigDecimal balance) {
}
