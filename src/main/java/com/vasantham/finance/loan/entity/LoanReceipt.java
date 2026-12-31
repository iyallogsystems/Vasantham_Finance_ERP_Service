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

/** Payment history: never updated or deleted. To undo one, its voucher is cancelled. */
@Entity
@Immutable
@Table(name = "loan_receipt")
public class LoanReceipt {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "loan_id", nullable = false)
    private Long loanId;

    @Column(name = "voucher_id", nullable = false)
    private Long voucherId;

    @Column(name = "receipt_date", nullable = false)
    private LocalDate receiptDate;

    @Column(name = "amount_received", nullable = false, precision = 15, scale = 2)
    private BigDecimal amountReceived;

    @Column(name = "default_paid", nullable = false, precision = 15, scale = 2)
    private BigDecimal defaultPaid;

    @Column(name = "interest_paid", nullable = false, precision = 15, scale = 2)
    private BigDecimal interestPaid;

    @Column(name = "principal_paid", nullable = false, precision = 15, scale = 2)
    private BigDecimal principalPaid;

    /** Interest given back with a part repayment. */
    @Column(name = "interest_refund", nullable = false, precision = 15, scale = 2)
    private BigDecimal interestRefund;

    @Column(name = "refund_voucher_id")
    private Long refundVoucherId;

    protected LoanReceipt() {
    }

    public LoanReceipt(Long loanId, Long voucherId, LocalDate receiptDate, BigDecimal defaultPaid,
                       BigDecimal interestPaid, BigDecimal principalPaid) {
        this(loanId, voucherId, receiptDate, defaultPaid, interestPaid, principalPaid, BigDecimal.ZERO, null);
    }

    public LoanReceipt(Long loanId, Long voucherId, LocalDate receiptDate, BigDecimal defaultPaid,
                       BigDecimal interestPaid, BigDecimal principalPaid, BigDecimal interestRefund,
                       Long refundVoucherId) {
        this.loanId = loanId;
        this.voucherId = voucherId;
        this.receiptDate = receiptDate;
        this.defaultPaid = defaultPaid;
        this.interestPaid = interestPaid;
        this.principalPaid = principalPaid;
        this.interestRefund = interestRefund;
        this.refundVoucherId = refundVoucherId;
        this.amountReceived = defaultPaid.add(interestPaid).add(principalPaid);
    }

    public Long getId() { return id; }
    public Long getLoanId() { return loanId; }
    public Long getVoucherId() { return voucherId; }
    public LocalDate getReceiptDate() { return receiptDate; }
    public BigDecimal getAmountReceived() { return amountReceived; }
    public BigDecimal getDefaultPaid() { return defaultPaid; }
    public BigDecimal getInterestPaid() { return interestPaid; }
    public BigDecimal getPrincipalPaid() { return principalPaid; }
    public BigDecimal getInterestRefund() { return interestRefund; }
    public Long getRefundVoucherId() { return refundVoucherId; }
}
