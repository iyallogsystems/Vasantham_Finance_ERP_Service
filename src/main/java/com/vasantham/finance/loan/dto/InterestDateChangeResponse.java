package com.vasantham.finance.loan.dto;

import com.vasantham.finance.loan.entity.LoanInterestDateChange;

import java.math.BigDecimal;
import java.time.LocalDate;

public record InterestDateChangeResponse(Long id, LocalDate oldDate, LocalDate newDate, BigDecimal extraInterest,
                                         String reason, Long changedBy) {

    public static InterestDateChangeResponse from(LoanInterestDateChange c) {
        return new InterestDateChangeResponse(c.getId(), c.getOldDate(), c.getNewDate(), c.getExtraInterest(),
                c.getReason(), c.getChangedBy());
    }
}
