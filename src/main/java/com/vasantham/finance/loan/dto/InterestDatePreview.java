package com.vasantham.finance.loan.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/** extraInterestByDay is only a guide for staff: one month's interest / 30 x extra days. */
public record InterestDatePreview(LocalDate oldDate, LocalDate newDate, long extraDays,
                                  BigDecimal extraInterestByDay, LocalDate dateAfterThat) {
}
