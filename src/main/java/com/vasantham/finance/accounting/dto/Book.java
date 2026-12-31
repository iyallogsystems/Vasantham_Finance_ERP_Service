package com.vasantham.finance.accounting.dto;

import com.vasantham.finance.common.dto.PageResponse;

import java.math.BigDecimal;
import java.time.LocalDate;

/** The totals are for the whole period, not only the page shown. */
public record Book(LocalDate from, LocalDate to, BigDecimal opening, BigDecimal totalDebit, BigDecimal totalCredit,
                   BigDecimal closing, PageResponse<BookEntry> entries) {
}
