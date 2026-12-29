package com.vasantham.finance.loan.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record DefaultChargeResponse(Long id, LocalDate date, BigDecimal amount, String reason) {
}
