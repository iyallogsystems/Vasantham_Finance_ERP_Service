package com.vasantham.finance.loan.dto;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

public record InterestDatePreviewRequest(@NotNull LocalDate newDate) {
}
