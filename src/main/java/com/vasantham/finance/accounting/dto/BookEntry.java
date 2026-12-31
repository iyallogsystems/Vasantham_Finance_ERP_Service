package com.vasantham.finance.accounting.dto;

import com.vasantham.finance.accounting.enums.VoucherType;

import java.math.BigDecimal;
import java.time.LocalDate;

/** One voucher in a book. For cash and bank, debit is money in and credit is money out. */
public record BookEntry(Long voucherId, LocalDate voucherDate, VoucherType type, int voucherNo, String narration,
                        String particulars, BigDecimal debit, BigDecimal credit, BigDecimal balance) {
}
