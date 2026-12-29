package com.vasantham.finance.loan.entity;

import com.vasantham.finance.loan.enums.ClosureType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import org.springframework.data.domain.Persistable;

import java.math.BigDecimal;
import java.time.LocalDate;

/** One per loan. Persistable lets a save be a plain insert, without a select first. */
@Entity
@Table(name = "loan_closure")
public class LoanClosure implements Persistable<Long> {

    @Id
    @Column(name = "loan_id")
    private Long loanId;

    @Enumerated(EnumType.STRING)
    @Column(name = "closure_type", nullable = false, length = 10)
    private ClosureType closureType;

    @Column(name = "closed_date", nullable = false)
    private LocalDate closedDate;

    @Column(name = "total_due", nullable = false, precision = 15, scale = 2)
    private BigDecimal totalDue;

    @Column(name = "amount_received", nullable = false, precision = 15, scale = 2)
    private BigDecimal amountReceived;

    @Column(name = "amount_waived", nullable = false, precision = 15, scale = 2)
    private BigDecimal amountWaived;

    @Column(name = "interest_refund", nullable = false, precision = 15, scale = 2)
    private BigDecimal interestRefund;

    @Column(name = "reason", length = 300)
    private String reason;

    @Column(name = "receipt_voucher_id")
    private Long receiptVoucherId;

    @Column(name = "waiver_voucher_id")
    private Long waiverVoucherId;

    @Column(name = "refund_voucher_id")
    private Long refundVoucherId;

    @Column(name = "approved_by")
    private Long approvedBy;

    @Transient
    private boolean isNew = true;

    protected LoanClosure() {
    }

    public LoanClosure(Long loanId, ClosureType closureType, LocalDate closedDate, BigDecimal totalDue,
                       BigDecimal amountReceived, BigDecimal interestRefund, String reason,
                       Long receiptVoucherId, Long waiverVoucherId, Long refundVoucherId, Long approvedBy) {
        this.loanId = loanId;
        this.closureType = closureType;
        this.closedDate = closedDate;
        this.totalDue = totalDue;
        this.amountReceived = amountReceived;
        this.amountWaived = totalDue.subtract(amountReceived);
        this.interestRefund = interestRefund;
        this.reason = reason;
        this.receiptVoucherId = receiptVoucherId;
        this.waiverVoucherId = waiverVoucherId;
        this.refundVoucherId = refundVoucherId;
        this.approvedBy = approvedBy;
    }

    @PostLoad
    @PostPersist
    void markStored() {
        isNew = false;
    }

    @Override
    public Long getId() { return loanId; }

    @Override
    public boolean isNew() { return isNew; }

    public ClosureType getClosureType() { return closureType; }
    public LocalDate getClosedDate() { return closedDate; }
    public BigDecimal getTotalDue() { return totalDue; }
    public BigDecimal getAmountReceived() { return amountReceived; }
    public BigDecimal getAmountWaived() { return amountWaived; }
    public BigDecimal getInterestRefund() { return interestRefund; }
    public String getReason() { return reason; }
    public Long getReceiptVoucherId() { return receiptVoucherId; }
    public Long getWaiverVoucherId() { return waiverVoucherId; }
    public Long getRefundVoucherId() { return refundVoucherId; }
    public Long getApprovedBy() { return approvedBy; }
}
