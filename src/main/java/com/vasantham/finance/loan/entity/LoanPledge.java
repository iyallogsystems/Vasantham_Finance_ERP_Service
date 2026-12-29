package com.vasantham.finance.loan.entity;

import com.vasantham.finance.loan.enums.PledgeItemType;
import com.vasantham.finance.loan.enums.PledgeStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "loan_pledge")
public class LoanPledge {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "loan_id", nullable = false, updatable = false)
    private Long loanId;

    @Enumerated(EnumType.STRING)
    @Column(name = "item_type", nullable = false, length = 20)
    private PledgeItemType itemType;

    @Column(name = "description", nullable = false, length = 300)
    private String description;

    @Column(name = "reference_no", length = 100)
    private String referenceNo;

    @Column(name = "estimated_value", precision = 15, scale = 2)
    private BigDecimal estimatedValue;

    @Column(name = "received_date", nullable = false)
    private LocalDate receivedDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 10)
    private PledgeStatus status = PledgeStatus.HELD;

    @Column(name = "returned_date")
    private LocalDate returnedDate;

    @Column(name = "returned_to", length = 100)
    private String returnedTo;

    protected LoanPledge() {
    }

    public LoanPledge(Long loanId, PledgeItemType itemType, String description, String referenceNo,
                      BigDecimal estimatedValue, LocalDate receivedDate) {
        this.loanId = loanId;
        this.itemType = itemType;
        this.description = description;
        this.referenceNo = referenceNo;
        this.estimatedValue = estimatedValue;
        this.receivedDate = receivedDate;
    }

    public void markReturned(LocalDate date, String to) {
        this.status = PledgeStatus.RETURNED;
        this.returnedDate = date;
        this.returnedTo = to;
    }

    public Long getId() { return id; }
    public Long getLoanId() { return loanId; }
    public PledgeItemType getItemType() { return itemType; }
    public String getDescription() { return description; }
    public String getReferenceNo() { return referenceNo; }
    public BigDecimal getEstimatedValue() { return estimatedValue; }
    public LocalDate getReceivedDate() { return receivedDate; }
    public PledgeStatus getStatus() { return status; }
    public LocalDate getReturnedDate() { return returnedDate; }
    public String getReturnedTo() { return returnedTo; }
}
