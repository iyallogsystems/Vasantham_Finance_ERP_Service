package com.vasantham.finance.loan.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record GuarantorRequest(
        @NotBlank @Size(max = 100) String name,
        @Pattern(regexp = "[0-9]{10}", message = "must be 10 digits") String phone,
        @Size(max = 50) String relationship
) {
}
