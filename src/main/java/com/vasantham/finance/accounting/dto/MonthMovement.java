package com.vasantham.finance.accounting.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/** One month's figures, as read from the vouchers. */
public record MonthMovement(LocalDate month, BigDecimal loansGiven, BigDecimal principalCollected,
                            BigDecimal interest, BigDecimal defaultIncome, BigDecimal otherIncome,
                            BigDecimal expenses, BigDecimal cashMovement) {
}
