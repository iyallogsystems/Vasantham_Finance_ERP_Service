package com.vasantham.finance.accounting.dto;

import com.vasantham.finance.accounting.entity.DayClose;

import java.math.BigDecimal;
import java.time.LocalDate;

/** A negative difference means money is short. */
public record SavedMatch(LocalDate date, BigDecimal systemAmount, BigDecimal countedAmount, BigDecimal difference,
                         String remarks) {

    public static SavedMatch from(DayClose d) {
        return new SavedMatch(d.getCloseDate(), d.getSystemAmount(), d.getCountedAmount(),
                d.getCountedAmount().subtract(d.getSystemAmount()), d.getRemarks());
    }
}
