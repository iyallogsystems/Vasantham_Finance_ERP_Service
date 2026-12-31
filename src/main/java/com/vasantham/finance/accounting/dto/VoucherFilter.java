package com.vasantham.finance.accounting.dto;

import com.vasantham.finance.accounting.enums.VoucherType;

import java.time.LocalDate;

/** Filters of the voucher list, taken from the URL. Leave one out to ignore it. */
public record VoucherFilter(LocalDate from, LocalDate to, VoucherType type, String search, Long branchId) {
}
