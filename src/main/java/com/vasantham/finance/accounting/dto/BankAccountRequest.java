package com.vasantham.finance.accounting.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Leave code out to have it made from the name. */
public record BankAccountRequest(
        @NotBlank @Size(max = 150) String name,
        @Size(max = 30) @Pattern(regexp = "[A-Za-z0-9_-]*", message = "can only have letters, digits, - and _") String code
) {
}
