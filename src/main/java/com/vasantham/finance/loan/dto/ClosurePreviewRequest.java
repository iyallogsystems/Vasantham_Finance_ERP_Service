package com.vasantham.finance.loan.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Give settlementAmount to preview a settlement; leave it out to preview a full close. */
public record ClosurePreviewRequest(
        @NotNull LocalDate date,
        @PositiveOrZero @Digits(integer = 13, fraction = 2) BigDecimal interestRefund,
        @Positive @Digits(integer = 13, fraction = 2) BigDecimal settlementAmount
) {
}
