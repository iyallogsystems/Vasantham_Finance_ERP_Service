package com.vasantham.finance.loan.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

/** approvedByUserId is needed only when a pledged item is still held. */
public record CloseRequest(
        @NotNull LocalDate date,
        @NotNull Long receivedInLedgerId,
        @PositiveOrZero @Digits(integer = 13, fraction = 2) BigDecimal interestRefund,
        Long approvedByUserId,
        @Size(max = 50) String requestId
) {
}
