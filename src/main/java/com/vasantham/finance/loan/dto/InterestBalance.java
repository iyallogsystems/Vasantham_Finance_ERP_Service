package com.vasantham.finance.loan.dto;

import java.math.BigDecimal;

/** interestBalance is pending interest plus pending default. */
public record InterestBalance(Long loanId, Integer loanNo, Long customerId, String customerName,
                              BigDecimal principalBalance, BigDecimal interestBalance) {
}
