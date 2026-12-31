package com.vasantham.finance.loan.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;

/**
 * returnedPledgeIds are the items handed back now, and returnedTo is who took them.
 * approvedByUserId is needed only when a pledged item is still held after that.
 */
public record CloseRequest(
        @NotNull LocalDate date,
        @NotNull Long receivedInLedgerId,
        @PositiveOrZero @Digits(integer = 13, fraction = 2) BigDecimal interestRefund,
        @Size(max = 100) Set<@NotNull Long> returnedPledgeIds,
        @Size(max = 100) String returnedTo,
        Long approvedByUserId,
        @Size(max = 50) String requestId
) {
}
