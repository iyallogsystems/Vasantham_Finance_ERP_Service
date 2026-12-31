package com.vasantham.finance.accounting.dto;

import java.math.BigDecimal;

/** Totals of a set of ledgers for a period. Balances are debit positive. */
public record BookTotals(BigDecimal opening, BigDecimal debit, BigDecimal credit) {

    public BigDecimal closing() {
        return opening.add(debit).subtract(credit);
    }
}
