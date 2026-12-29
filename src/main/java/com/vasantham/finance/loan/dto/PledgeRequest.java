package com.vasantham.finance.loan.dto;

import com.vasantham.finance.loan.enums.PledgeItemType;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public record PledgeRequest(
        @NotNull PledgeItemType itemType,
        @NotBlank @Size(max = 300) String description,
        @Size(max = 100) String referenceNo,
        @PositiveOrZero @Digits(integer = 13, fraction = 2) BigDecimal estimatedValue,
        @NotNull LocalDate receivedDate
) {
}
