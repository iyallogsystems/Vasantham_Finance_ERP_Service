package com.vasantham.finance.loan.dto;

import java.math.BigDecimal;

public record LoanPreview(BigDecimal loanAmount, BigDecimal interestCutUpfront, BigDecimal customerReceives,
                          BigDecimal documentCharge) {
}
