package com.vasantham.finance.loan.dto;

import java.math.BigDecimal;

/** How one payment is divided. */
public record PaymentSplit(BigDecimal defaultAmount, BigDecimal interest, BigDecimal principal) {

    public BigDecimal total() {
        return defaultAmount.add(interest).add(principal);
    }
}
