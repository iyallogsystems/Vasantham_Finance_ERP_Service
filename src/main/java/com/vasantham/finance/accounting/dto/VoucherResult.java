package com.vasantham.finance.accounting.dto;

import com.vasantham.finance.accounting.enums.VoucherType;

public record VoucherResult(Long id, VoucherType type, int voucherNo) {
}
