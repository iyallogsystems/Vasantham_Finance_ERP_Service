package com.vasantham.finance.accounting.dto;

import com.vasantham.finance.accounting.enums.VoucherSource;
import com.vasantham.finance.accounting.enums.VoucherStatus;
import com.vasantham.finance.accounting.enums.VoucherType;

import java.math.BigDecimal;
import java.time.LocalDate;

/** The amount is the total of the debit side. */
public record VoucherSummary(Long id, Long branchId, VoucherType type, int voucherNo, LocalDate voucherDate,
                             String narration, VoucherStatus status, VoucherSource source, Long loanId,
                             String cancelReason, BigDecimal amount) {
}
