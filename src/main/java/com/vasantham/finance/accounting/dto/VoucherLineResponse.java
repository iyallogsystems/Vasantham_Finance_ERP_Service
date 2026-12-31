package com.vasantham.finance.accounting.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record VoucherLineResponse(Long id, Long voucherId, Long ledgerId, String ledgerName, BigDecimal debit,
                                  BigDecimal credit, LocalDate bankDate) {
}
