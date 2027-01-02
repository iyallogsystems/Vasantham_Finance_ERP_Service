package com.vasantham.finance.loan.dto;

import java.math.BigDecimal;

public record PrincipalBalance(Long loanId, Integer loanNo, Long customerId, String customerName,
                               BigDecimal given, BigDecimal remaining, BigDecimal paid) {
}
