package com.vasantham.finance.loan.dto;

import java.math.BigDecimal;

/** refundLimit is the most interest that can be given back: this month's and any paid in advance. */
public record ClosurePreview(BigDecimal remainingPrincipal, BigDecimal interestDue, BigDecimal defaultDue,
                             BigDecimal totalDue, BigDecimal refundLimit, BigDecimal interestRefund, BigDecimal netToPay,
                             BigDecimal amountWaived) {
}
