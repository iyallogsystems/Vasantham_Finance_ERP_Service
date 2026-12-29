package com.vasantham.finance.loan.dto;

import com.vasantham.finance.loan.enums.CollectionType;
import com.vasantham.finance.loan.enums.LoanStatus;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Filters of the loan list, taken from the URL. Leave one out to ignore it. */
public record LoanFilter(LoanStatus status, CollectionType collectionType, String name, String phone,
                         BigDecimal amount, BigDecimal rate, LocalDate loanDate, LocalDate closedDate) {
}
