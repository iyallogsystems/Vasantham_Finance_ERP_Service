package com.vasantham.finance.loan.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.vasantham.finance.loan.entity.LoanDefaultCharge;

public record DefaultChargeResponse(Long id, LocalDate date, BigDecimal amount, String reason) {

    public static DefaultChargeResponse from(LoanDefaultCharge c) {
        return new DefaultChargeResponse(c.getId(), c.getChargeDate(), c.getAmount(), c.getReason());
    }
}
