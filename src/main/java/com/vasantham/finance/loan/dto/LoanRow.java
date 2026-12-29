package com.vasantham.finance.loan.dto;

import com.vasantham.finance.loan.entity.Loan;

import java.time.LocalDate;

/** A loan with the customer and closing details that lists show, read in one query. */
public record LoanRow(Loan loan, String customerName, String phone, LocalDate closedDate) {
}
