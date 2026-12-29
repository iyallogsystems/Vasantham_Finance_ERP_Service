package com.vasantham.finance.loan.dto;

import com.vasantham.finance.loan.enums.LoanStatus;

import java.math.BigDecimal;

public record ClosureResponse(Long loanId, LoanStatus status, BigDecimal totalDue, BigDecimal amountReceived,
                              BigDecimal amountWaived, BigDecimal interestRefund, Long receiptVoucherId,
                              Long waiverVoucherId, Long refundVoucherId) {
}
