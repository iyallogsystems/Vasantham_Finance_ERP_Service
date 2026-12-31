package com.vasantham.finance.accounting.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** A negative profit is a loss. */
public record ProfitLoss(LocalDate from, LocalDate to, List<GroupTotal> income, List<GroupTotal> expenses,
                         BigDecimal totalIncome, BigDecimal totalExpenses, BigDecimal profit) {
}
