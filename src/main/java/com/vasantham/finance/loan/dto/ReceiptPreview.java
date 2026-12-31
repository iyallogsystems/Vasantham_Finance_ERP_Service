package com.vasantham.finance.loan.dto;

import java.math.BigDecimal;

/** A due never reduces the principal. Money above what is pending is kept as interest paid in advance. */
public record ReceiptPreview(BigDecimal interestDue, BigDecimal defaultCleared, BigDecimal interestCleared,
                             BigDecimal interestInAdvance, BigDecimal interestStillPending,
                             BigDecimal remainingPrincipal) {
}
