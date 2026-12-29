package com.vasantham.finance.loan.dto;

import java.math.BigDecimal;

public record ReceiptPreview(BigDecimal interestDue, BigDecimal defaultCleared, BigDecimal interestCleared,
                             BigDecimal principalCleared, BigDecimal interestStillPending,
                             BigDecimal principalAfter) {
}
