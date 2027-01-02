package com.vasantham.finance.accounting.dto;

import java.math.BigDecimal;

/** What posting needs to know about a ledger. loan: it belongs to a customer loan. The balance is debit positive. */
public record LedgerFacts(Long id, String name, Long branchId, boolean active, boolean cashBank, boolean loan,
                          BigDecimal balance) {
}
