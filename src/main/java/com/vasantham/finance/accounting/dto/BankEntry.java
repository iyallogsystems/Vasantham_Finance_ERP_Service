package com.vasantham.finance.accounting.dto;

import com.vasantham.finance.accounting.enums.VoucherType;

import java.math.BigDecimal;
import java.time.LocalDate;

/** A bank line to tick against the statement. */
public record BankEntry(Long lineId, Long voucherId, LocalDate voucherDate, VoucherType type, int voucherNo,
                        String narration, BigDecimal debit, BigDecimal credit, LocalDate bankDate) {
}
