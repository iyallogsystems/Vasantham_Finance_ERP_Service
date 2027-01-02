package com.vasantham.finance.loan.dto;

import com.vasantham.finance.loan.enums.CollectionType;

import java.math.BigDecimal;

public record PendingInterest(Long loanId, Integer loanNo, Long customerId, String customerName, String phone,
                              CollectionType collectionType, BigDecimal monthlyRate, BigDecimal loanAmount,
                              BigDecimal interestAmount, long pendingDays, BigDecimal defaultAmount) {
}
