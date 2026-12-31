package com.vasantham.finance.accounting.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDate;

/** The cash or bank check of one account on one day. It changes no balance. */
@Entity
@Table(name = "day_close")
public class DayClose {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "branch_id", nullable = false, updatable = false)
    private Long branchId;

    @Column(name = "ledger_id", nullable = false, updatable = false)
    private Long ledgerId;

    @Column(name = "close_date", nullable = false, updatable = false)
    private LocalDate closeDate;

    @Column(name = "system_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal systemAmount;

    @Column(name = "counted_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal countedAmount;

    @Column(name = "remarks", length = 300)
    private String remarks;

    @Column(name = "closed_by")
    private Long closedBy;

    protected DayClose() {
    }

    public DayClose(Long branchId, Long ledgerId, LocalDate closeDate) {
        this.branchId = branchId;
        this.ledgerId = ledgerId;
        this.closeDate = closeDate;
    }

    public void record(BigDecimal newSystemAmount, BigDecimal newCountedAmount, String newRemarks, Long userId) {
        this.systemAmount = newSystemAmount;
        this.countedAmount = newCountedAmount;
        this.remarks = newRemarks;
        this.closedBy = userId;
    }

    public Long getId() { return id; }
    public LocalDate getCloseDate() { return closeDate; }
    public BigDecimal getSystemAmount() { return systemAmount; }
    public BigDecimal getCountedAmount() { return countedAmount; }
    public String getRemarks() { return remarks; }
}
