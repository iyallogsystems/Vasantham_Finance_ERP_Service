package com.vasantham.finance.loan.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Interest due on oldDate moves to newDate, and later months follow it. Never updated or deleted. */
@Entity
@Immutable
@Table(name = "loan_interest_date_change")
public class LoanInterestDateChange {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "loan_id", nullable = false)
    private Long loanId;

    @Column(name = "old_date", nullable = false)
    private LocalDate oldDate;

    @Column(name = "new_date", nullable = false)
    private LocalDate newDate;

    /** For the days from oldDate to newDate. */
    @Column(name = "extra_interest", nullable = false, precision = 15, scale = 2)
    private BigDecimal extraInterest;

    @Column(name = "reason", nullable = false, length = 300)
    private String reason;

    @Column(name = "changed_by")
    private Long changedBy;

    protected LoanInterestDateChange() {
    }

    public LoanInterestDateChange(Long loanId, LocalDate oldDate, LocalDate newDate, BigDecimal extraInterest,
                                  String reason, Long changedBy) {
        this.loanId = loanId;
        this.oldDate = oldDate;
        this.newDate = newDate;
        this.extraInterest = extraInterest;
        this.reason = reason;
        this.changedBy = changedBy;
    }

    public Long getId() { return id; }
    public Long getLoanId() { return loanId; }
    public LocalDate getOldDate() { return oldDate; }
    public LocalDate getNewDate() { return newDate; }
    public BigDecimal getExtraInterest() { return extraInterest; }
    public String getReason() { return reason; }
    public Long getChangedBy() { return changedBy; }
}
