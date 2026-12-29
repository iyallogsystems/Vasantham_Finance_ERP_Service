package com.vasantham.finance.customer.dto;

/** Full Aadhaar and PAN numbers. */
public record IdentityResponse(String aadhaarNo, String panNo) {

    @Override
    public String toString() {
        return "IdentityResponse[hidden]";
    }
}
