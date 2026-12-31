package com.vasantham.finance.accounting.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Leave code out to have it made from the name. Leave branchId out for a ledger the whole company uses. */
public record LedgerRequest(
        @NotBlank @Size(max = 150) String name,
        @Size(max = 30) @Pattern(regexp = "[A-Za-z0-9_-]*", message = "can only have letters, digits, - and _") String code,
        @NotNull Long groupId,
        Long branchId
) {
}
