package com.vasantham.finance.loan.dto;

import java.math.BigDecimal;

public record PrincipalBalance(Long loanId, Integer loanNo, String customerName, BigDecimal given,
                               BigDecimal remaining, BigDecimal paid) {
}
