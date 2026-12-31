package com.vasantham.finance.accounting.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** The group and code of a ledger never change. */
public record LedgerUpdateRequest(@NotBlank @Size(max = 150) String name, @NotNull Boolean active) {
}
