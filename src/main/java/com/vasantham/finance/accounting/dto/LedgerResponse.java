package com.vasantham.finance.accounting.dto;

import com.vasantham.finance.accounting.enums.AccountSide;

import java.math.BigDecimal;

/** The balance is the current one: debit positive, credit negative. */
public record LedgerResponse(Long id, String code, String name, Long groupId, String groupName, AccountSide side,
                             boolean cashBank, Long branchId, boolean system, boolean active, BigDecimal balance) {
}
