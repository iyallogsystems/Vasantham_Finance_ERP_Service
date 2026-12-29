package com.vasantham.finance.loan.dto;

import java.math.BigDecimal;

public record ClosurePreview(BigDecimal remainingPrincipal, BigDecimal interestDue, BigDecimal defaultDue,
                             BigDecimal totalDue, BigDecimal interestRefund, BigDecimal netToPay,
                             BigDecimal amountWaived) {
}
