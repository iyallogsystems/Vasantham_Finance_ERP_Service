package com.vasantham.finance.loan.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public record SettleRequest(
        @NotNull LocalDate date,
        @NotNull Long receivedInLedgerId,
        @NotNull @Positive @Digits(integer = 13, fraction = 2) BigDecimal amount,
        @NotBlank @Size(max = 300) String reason,
        @NotNull Long approvedByUserId,
        @Size(max = 50) String requestId
) {
}
