package com.vasantham.finance.loan.entity;

import com.vasantham.finance.loan.enums.ClosureType;
import com.vasantham.finance.loan.enums.CollectionType;
import com.vasantham.finance.loan.enums.LoanStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.LocalDate;

/** The basic facts of a loan never change (updatable = false), matching the database rule. */
@Entity
@Table(name = "loan")
public class Loan {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "loan_no", nullable = false, updatable = false)
    private Integer loanNo;

    @Column(name = "customer_id", nullable = false, updatable = false)
    private Long customerId;

    @Column(name = "branch_id", nullable = false, updatable = false)
    private Long branchId;

    @Column(name = "ledger_id", nullable = false, updatable = false)
    private Long ledgerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "collection_type", nullable = false, length = 10)
    private CollectionType collectionType;

    @Column(name = "principal_amount", nullable = false, updatable = false, precision = 15, scale = 2)
    private BigDecimal principalAmount;

    @Column(name = "monthly_rate", nullable = false, precision = 5, scale = 2)
    private BigDecimal monthlyRate;

    @Column(name = "document_charge", nullable = false, precision = 15, scale = 2)
    private BigDecimal documentCharge;

    @Column(name = "loan_date", nullable = false, updatable = false)
    private LocalDate loanDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 10)
    private LoanStatus status = LoanStatus.ACTIVE;

    @Column(name = "created_by", nullable = false, updatable = false)
    private Long createdBy;

    @Version
    @Column(name = "version", nullable = false)
    private Integer version;

    protected Loan() {
    }

    public Loan(Integer loanNo, Long customerId, Long branchId, Long ledgerId, CollectionType collectionType,
                BigDecimal principalAmount, BigDecimal monthlyRate, BigDecimal documentCharge,
                LocalDate loanDate, Long createdBy) {
        this.loanNo = loanNo;
        this.customerId = customerId;
        this.branchId = branchId;
        this.ledgerId = ledgerId;
        this.collectionType = collectionType;
        this.principalAmount = principalAmount;
        this.monthlyRate = monthlyRate;
        this.documentCharge = documentCharge;
        this.loanDate = loanDate;
        this.createdBy = createdBy;
    }

    /** Save the LoanClosure in the same transaction. */
    public void close(ClosureType type) {
        this.status = type == ClosureType.CLOSED ? LoanStatus.CLOSED : LoanStatus.SETTLED;
    }

    public boolean isActive() { return status == LoanStatus.ACTIVE; }
    public Long getId() { return id; }
    public Integer getLoanNo() { return loanNo; }
    public Long getCustomerId() { return customerId; }
    public Long getBranchId() { return branchId; }
    public Long getLedgerId() { return ledgerId; }
    public CollectionType getCollectionType() { return collectionType; }
    public BigDecimal getPrincipalAmount() { return principalAmount; }
    public BigDecimal getMonthlyRate() { return monthlyRate; }
    public BigDecimal getDocumentCharge() { return documentCharge; }
    public LocalDate getLoanDate() { return loanDate; }
    public LoanStatus getStatus() { return status; }
}
