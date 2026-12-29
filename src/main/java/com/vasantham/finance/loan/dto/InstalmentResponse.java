package com.vasantham.finance.loan.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record InstalmentResponse(Integer instalmentNo, LocalDate dueDate, BigDecimal dueAmount,
                                 BigDecimal paidAmount) {
}
