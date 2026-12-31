package com.vasantham.finance.accounting.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDate;

/** One debit or credit. After posting only the bank date changes, through BankMatchRepository. */
@Entity
@Table(name = "voucher_line")
public class VoucherLine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "voucher_id", nullable = false, updatable = false)
    private Long voucherId;

    @Column(name = "line_no", nullable = false, updatable = false)
    private Integer lineNo;

    @Column(name = "ledger_id", nullable = false, updatable = false)
    private Long ledgerId;

    @Column(name = "debit", nullable = false, updatable = false, precision = 15, scale = 2)
    private BigDecimal debit;

    @Column(name = "credit", nullable = false, updatable = false, precision = 15, scale = 2)
    private BigDecimal credit;

    @Column(name = "bank_date", insertable = false, updatable = false)
    private LocalDate bankDate;

    protected VoucherLine() {
    }

    public VoucherLine(Long voucherId, int lineNo, Long ledgerId, BigDecimal debit, BigDecimal credit) {
        this.voucherId = voucherId;
        this.lineNo = lineNo;
        this.ledgerId = ledgerId;
        this.debit = debit;
        this.credit = credit;
    }

    public Long getId() { return id; }
    public Long getVoucherId() { return voucherId; }
    public Integer getLineNo() { return lineNo; }
    public Long getLedgerId() { return ledgerId; }
    public BigDecimal getDebit() { return debit; }
    public BigDecimal getCredit() { return credit; }
    public LocalDate getBankDate() { return bankDate; }
}
