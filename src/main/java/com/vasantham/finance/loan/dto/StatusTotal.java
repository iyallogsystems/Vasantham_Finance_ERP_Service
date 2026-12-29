package com.vasantham.finance.loan.dto;

import com.vasantham.finance.loan.enums.LoanStatus;

import java.math.BigDecimal;

public record StatusTotal(LoanStatus status, long count, BigDecimal principal) {
}
