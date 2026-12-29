package com.vasantham.finance.loan.dto;

import com.vasantham.finance.loan.enums.CollectionType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Used by both the preview and the create call. requestId stops a double click from posting twice. */
public record LoanRequest(
        @NotNull Long customerId,
        @NotNull CollectionType collectionType,
        @NotNull @Positive @Digits(integer = 13, fraction = 2) BigDecimal amount,
        @NotNull @DecimalMin("0.01") @Digits(integer = 3, fraction = 2) BigDecimal monthlyRate,
        @NotNull LocalDate loanDate,
        @PositiveOrZero @Digits(integer = 13, fraction = 2) BigDecimal documentCharge,
        @NotNull Long payFromLedgerId,
        @Size(max = 10) List<@Valid @NotNull GuarantorRequest> guarantors,
        @Size(max = 50) String requestId
) {
}
