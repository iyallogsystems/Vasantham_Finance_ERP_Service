package com.vasantham.finance.accounting.entity;

import com.vasantham.finance.accounting.dto.VoucherCommand;
import com.vasantham.finance.accounting.enums.VoucherSource;
import com.vasantham.finance.accounting.enums.VoucherStatus;
import com.vasantham.finance.accounting.enums.VoucherType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.LocalDate;

/** A posted voucher never changes, except that it can be cancelled. */
@Entity
@Table(name = "voucher")
public class Voucher {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "branch_id", nullable = false, updatable = false)
    private Long branchId;

    @Column(name = "fy_id", nullable = false, updatable = false)
    private Long fyId;

    @Column(name = "loan_id", updatable = false)
    private Long loanId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, updatable = false, length = 10)
    private VoucherType type;

    @Column(name = "voucher_no", nullable = false, updatable = false)
    private Integer voucherNo;

    @Column(name = "voucher_date", nullable = false, updatable = false)
    private LocalDate voucherDate;

    @Column(name = "narration", updatable = false, length = 500)
    private String narration;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 10)
    private VoucherStatus status = VoucherStatus.POSTED;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, updatable = false, length = 15)
    private VoucherSource source;

    @Column(name = "request_id", updatable = false, length = 64)
    private String requestId;

    @Column(name = "cancel_reason", length = 300)
    private String cancelReason;

    @Column(name = "created_by", updatable = false)
    private Long createdBy;

    @Column(name = "cancelled_by")
    private Long cancelledBy;

    /** Two people cancelling at once: the second one fails. */
    @Version
    @Column(name = "version", nullable = false)
    private Integer version;

    protected Voucher() {
    }

    public Voucher(VoucherCommand command, Long fyId, int voucherNo, Long createdBy) {
        this.branchId = command.branchId();
        this.fyId = fyId;
        this.loanId = command.loanId();
        this.type = command.type();
        this.voucherNo = voucherNo;
        this.voucherDate = command.date();
        this.narration = command.narration();
        this.source = command.source();
        this.requestId = command.requestId();
        this.createdBy = createdBy;
    }

    public void cancel(String reason, Long userId) {
        this.status = VoucherStatus.CANCELLED;
        this.cancelReason = reason;
        this.cancelledBy = userId;
    }

    public Long getId() { return id; }
    public Long getBranchId() { return branchId; }
    public Long getFyId() { return fyId; }
    public Long getLoanId() { return loanId; }
    public VoucherType getType() { return type; }
    public Integer getVoucherNo() { return voucherNo; }
    public LocalDate getVoucherDate() { return voucherDate; }
    public String getNarration() { return narration; }
    public VoucherStatus getStatus() { return status; }
    public VoucherSource getSource() { return source; }
    public String getRequestId() { return requestId; }
    public String getCancelReason() { return cancelReason; }
}
