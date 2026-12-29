package com.vasantham.finance.loan.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "loan_default_charge")
public class LoanDefaultCharge {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "loan_id", nullable = false, updatable = false)
    private Long loanId;

    @Column(name = "charge_date", nullable = false)
    private LocalDate chargeDate;

    @Column(name = "amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal amount;

    @Column(name = "reason", length = 300)
    private String reason;

    protected LoanDefaultCharge() {
    }

    public LoanDefaultCharge(Long loanId, LocalDate chargeDate, BigDecimal amount, String reason) {
        this.loanId = loanId;
        this.chargeDate = chargeDate;
        this.amount = amount;
        this.reason = reason;
    }

    public Long getId() { return id; }
    public Long getLoanId() { return loanId; }
    public LocalDate getChargeDate() { return chargeDate; }
    public BigDecimal getAmount() { return amount; }
    public String getReason() { return reason; }
}
