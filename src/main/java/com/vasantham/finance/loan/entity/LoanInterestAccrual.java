package com.vasantham.finance.loan.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Maps the loan_interest_accrual table. It is not used yet: the table counts 30-day months,
 * while interest is now per calendar month and is calculated when asked (see LoanBalanceService).
 */
@Entity
@Table(name = "loan_interest_accrual")
@IdClass(LoanInterestAccrual.Key.class)
public class LoanInterestAccrual {

    /** Composite primary key: one row per loan per day. */
    public record Key(Long loanId, LocalDate accrualDate) implements Serializable {
    }

    @Id
    @Column(name = "loan_id")
    private Long loanId;

    @Id
    @Column(name = "accrual_date")
    private LocalDate accrualDate;

    @Column(name = "principal_base", nullable = false, precision = 15, scale = 2)
    private BigDecimal principalBase;

    @Column(name = "rate", nullable = false, precision = 5, scale = 2)
    private BigDecimal rate;

    @Column(name = "day_count", nullable = false)
    private Integer dayCount;

    @Column(name = "amount", nullable = false, precision = 15, scale = 4)
    private BigDecimal amount;

    protected LoanInterestAccrual() {
    }
}
