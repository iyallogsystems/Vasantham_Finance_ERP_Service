package com.vasantham.finance.loan.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Part of the principal given back while the loan continues.
 * interest and defaultAmount are what staff collect now. They must be sent (0 if none) when something is pending,
 * and whatever is not collected stays pending. interest covers the repaid amount only; interest on the rest of the
 * loan is taken as a due, so it gets its own voucher.
 */
public record RepaymentRequest(
        @NotNull LocalDate date,
        @NotNull Long receivedInLedgerId,
        @NotNull @Positive @Digits(integer = 13, fraction = 2) BigDecimal principal,
        @PositiveOrZero @Digits(integer = 13, fraction = 2) BigDecimal interest,
        @PositiveOrZero @Digits(integer = 13, fraction = 2) BigDecimal defaultAmount,
        @PositiveOrZero @Digits(integer = 13, fraction = 2) BigDecimal interestRefund,
        @Size(max = 50) String requestId
) {
}
