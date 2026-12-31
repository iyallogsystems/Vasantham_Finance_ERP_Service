package com.vasantham.finance.accounting.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

/** The cash counted, or the balance on the bank statement. Remarks are needed when it differs from the system. */
public record MatchRequest(
        @NotNull Long ledgerId,
        @NotNull @PastOrPresent LocalDate date,
        @NotNull @PositiveOrZero @Digits(integer = 13, fraction = 2) BigDecimal countedAmount,
        @Size(max = 300) String remarks,
        Long branchId
) {
}
