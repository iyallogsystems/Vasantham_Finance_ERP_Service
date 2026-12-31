package com.vasantham.finance.loan.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * newDate is the first date to pay on, for example 10 March to move from the 5th to the 10th.
 * extraInterest is for the days in between, 0 if none.
 */
public record InterestDateRequest(
        @NotNull LocalDate newDate,
        @NotNull @PositiveOrZero @Digits(integer = 13, fraction = 2) BigDecimal extraInterest,
        @NotBlank @Size(max = 300) String reason
) {
}
