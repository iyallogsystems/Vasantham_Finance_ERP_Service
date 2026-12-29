package com.vasantham.finance.loan.dto;

import com.vasantham.finance.loan.entity.Loan;
import com.vasantham.finance.loan.enums.CollectionType;
import com.vasantham.finance.loan.enums.LoanStatus;

import java.math.BigDecimal;
import java.time.LocalDate;

public record LoanSummary(Long id, Integer loanNo, Long customerId, String customerName, String phone,
                          CollectionType collectionType, BigDecimal amount, BigDecimal monthlyRate,
                          LocalDate loanDate, LoanStatus status, LocalDate closedDate) {

    public static LoanSummary from(LoanRow row) {
        Loan l = row.loan();
        return new LoanSummary(l.getId(), l.getLoanNo(), l.getCustomerId(), row.customerName(), row.phone(),
                l.getCollectionType(), l.getPrincipalAmount(), l.getMonthlyRate(), l.getLoanDate(), l.getStatus(),
                row.closedDate());
    }
}
