package com.vasantham.finance.loan.dto;

import com.vasantham.finance.loan.enums.CollectionType;

import java.math.BigDecimal;
import java.time.LocalDate;

/** One line of the monthly collection list. The amounts are explained in {@link MonthDue}. */
public record InterestDue(Long loanId, Integer loanNo, Long customerId, String customerName, String phone,
                          CollectionType collectionType, LocalDate interestDate, BigDecimal interest,
                          BigDecimal paid, BigDecimal oldInterest, BigDecimal defaultAmount,
                          BigDecimal totalToCollect) {
}
