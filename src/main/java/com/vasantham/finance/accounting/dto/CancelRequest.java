package com.vasantham.finance.accounting.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Why a voucher is cancelled, or a financial year is reopened. */
public record CancelRequest(@NotBlank @Size(max = 300) String reason) {
}
