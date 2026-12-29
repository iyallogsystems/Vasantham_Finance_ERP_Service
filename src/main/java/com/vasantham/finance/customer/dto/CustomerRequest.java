package com.vasantham.finance.customer.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Aadhaar and PAN are optional. On an update, leaving them out keeps the stored number. */
public record CustomerRequest(
        @NotBlank @Size(max = 100) String name,
        @NotBlank @Pattern(regexp = "[0-9]{10}", message = "must be 10 digits") String phone,
        @Size(max = 300) String address,
        @Pattern(regexp = "[0-9]{12}", message = "must be 12 digits") String aadhaarNo,
        @Pattern(regexp = "[A-Z]{5}[0-9]{4}[A-Z]", message = "must be a valid PAN") String panNo
) {

    /** Keeps the numbers out of logs. */
    @Override
    public String toString() {
        return "CustomerRequest[name=" + name + "]";
    }
}
