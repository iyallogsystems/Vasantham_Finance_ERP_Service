package com.vasantham.finance.loan.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.vasantham.finance.loan.entity.Loan;
import com.vasantham.finance.loan.enums.CollectionType;
import com.vasantham.finance.loan.enums.LoanStatus;

/** One loan on the customer page, with what is owed today. A closed or settled loan owes nothing. */
public record CustomerLoan(Long id, Integer loanNo, Long customerId, String customerName, String phone,
                           CollectionType collectionType, BigDecimal amount, BigDecimal monthlyRate,
                           LocalDate loanDate, LoanStatus status, LocalDate closedDate,
                           BigDecimal remainingPrincipal, BigDecimal pendingInterest, BigDecimal defaultAmount,
                           LocalDate nextInterestDate) {

    /** Position is null for a loan that is not active. */
    public static CustomerLoan from(LoanRow row, LoanPosition position) {
        Loan l = row.loan();
        boolean owes = position != null;
        return new CustomerLoan(l.getId(), l.getLoanNo(), l.getCustomerId(), row.customerName(), row.phone(),
                l.getCollectionType(), l.getPrincipalAmount(), l.getMonthlyRate(), l.getLoanDate(), l.getStatus(),
                row.closedDate(),
                owes ? position.principal() : BigDecimal.ZERO,
                owes ? position.interest() : BigDecimal.ZERO,
                owes ? position.defaultAmount() : BigDecimal.ZERO,
                owes ? position.nextInterestDate() : null);
    }
}
