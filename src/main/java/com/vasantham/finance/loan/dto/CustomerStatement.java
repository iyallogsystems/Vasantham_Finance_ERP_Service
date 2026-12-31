package com.vasantham.finance.loan.dto;

import com.vasantham.finance.loan.enums.LoanStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** One customer's loans, and their payments in the financial year. */
public record CustomerStatement(Long customerId, String customerName, String phone, LocalDate from, LocalDate to,
                                List<LoanLine> loans, List<Entry> entries) {

    public record LoanLine(Long loanId, Integer loanNo, BigDecimal amount, BigDecimal monthlyRate,
                           LocalDate loanDate, LoanStatus status, BigDecimal remainingPrincipal) {
    }

    public record Entry(LocalDate date, Long loanId, Integer loanNo, Long voucherId, BigDecimal principalPaid,
                        BigDecimal interestPaid, BigDecimal defaultPaid, BigDecimal interestRefund,
                        BigDecimal loanBalance) {
    }
}
