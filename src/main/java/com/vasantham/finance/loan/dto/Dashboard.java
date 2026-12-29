package com.vasantham.finance.loan.dto;

import java.math.BigDecimal;

public record Dashboard(Total active, Total closed, Total settled, BigDecimal pendingInterest,
                        BigDecimal pendingDefault, BigDecimal remainingPrincipal) {

    /** Number of loans and the amount given. */
    public record Total(long count, BigDecimal amount) {
    }
}
