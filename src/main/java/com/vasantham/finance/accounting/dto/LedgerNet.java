package com.vasantham.finance.accounting.dto;

import com.vasantham.finance.accounting.enums.AccountSide;

import java.math.BigDecimal;

/** A ledger's total up to a date, and the part of it from this financial year. Debit positive. */
public record LedgerNet(Long groupId, String groupName, AccountSide side, Long ledgerId, String ledgerName,
                        BigDecimal net, BigDecimal yearNet) {
}
