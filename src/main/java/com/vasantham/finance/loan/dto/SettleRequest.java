package com.vasantham.finance.loan.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;

/** returnedPledgeIds are the items handed back now, and returnedTo is who took them. */
public record SettleRequest(
        @NotNull LocalDate date,
        @NotNull Long receivedInLedgerId,
        @NotNull @Positive @Digits(integer = 13, fraction = 2) BigDecimal amount,
        @NotBlank @Size(max = 300) String reason,
        @Size(max = 100) Set<@NotNull Long> returnedPledgeIds,
        @Size(max = 100) String returnedTo,
        @NotNull Long approvedByUserId,
        @Size(max = 50) String requestId
) {
}
