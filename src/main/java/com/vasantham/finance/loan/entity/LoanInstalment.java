package com.vasantham.finance.loan.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Due schedule of a daily loan. How it is generated is still to be confirmed with the client. */
@Entity
@Table(name = "loan_instalment")
public class LoanInstalment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "loan_id", nullable = false, updatable = false)
    private Long loanId;

    @Column(name = "instalment_no", nullable = false)
    private Integer instalmentNo;

    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    @Column(name = "due_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal dueAmount;

    @Column(name = "paid_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal paidAmount = BigDecimal.ZERO;

    protected LoanInstalment() {
    }

    public Long getId() { return id; }
    public Long getLoanId() { return loanId; }
    public Integer getInstalmentNo() { return instalmentNo; }
    public LocalDate getDueDate() { return dueDate; }
    public BigDecimal getDueAmount() { return dueAmount; }
    public BigDecimal getPaidAmount() { return paidAmount; }
}
