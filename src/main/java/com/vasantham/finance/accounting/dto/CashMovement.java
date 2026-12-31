package com.vasantham.finance.accounting.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Money in minus money out on one day. */
public record CashMovement(LocalDate date, BigDecimal cash, BigDecimal bank) {
}
