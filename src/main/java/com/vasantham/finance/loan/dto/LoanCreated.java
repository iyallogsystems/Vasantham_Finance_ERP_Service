package com.vasantham.finance.loan.dto;

public record LoanCreated(Long id, Integer loanNo, Long paymentVoucherId, Long documentChargeVoucherId) {
}
