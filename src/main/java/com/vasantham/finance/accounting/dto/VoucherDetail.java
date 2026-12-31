package com.vasantham.finance.accounting.dto;

import java.util.List;

public record VoucherDetail(VoucherSummary voucher, List<VoucherLineResponse> lines) {
}
