package com.vasantham.finance.customer.dto;

import com.vasantham.finance.customer.entity.Customer;

import java.time.OffsetDateTime;

/** Customer details with Aadhaar and PAN masked. */
public record CustomerResponse(
        Long id,
        String customerCode,
        String name,
        String phone,
        String address,
        String aadhaarMasked,
        String panMasked,
        OffsetDateTime createdAt
) {

    public static CustomerResponse from(Customer c) {
        return new CustomerResponse(c.getId(), c.getCustomerCode(), c.getName(), c.getPhone(), c.getAddress(),
                c.getAadhaarLast4() == null ? null : "XXXX XXXX " + c.getAadhaarLast4(),
                c.getPanLast4() == null ? null : "XXXXXX" + c.getPanLast4(),
                c.getCreatedAt());
    }
}
