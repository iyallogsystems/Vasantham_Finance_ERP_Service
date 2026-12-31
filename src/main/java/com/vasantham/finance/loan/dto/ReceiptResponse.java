package com.vasantham.finance.loan.dto;

import com.vasantham.finance.loan.entity.LoanReceipt;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ReceiptResponse(Long id, Long voucherId, LocalDate date, BigDecimal amount, BigDecimal defaultPaid,
                              BigDecimal interestPaid, BigDecimal principalPaid, BigDecimal interestRefund,
                              Long refundVoucherId) {

    public static ReceiptResponse from(LoanReceipt r) {
        return new ReceiptResponse(r.getId(), r.getVoucherId(), r.getReceiptDate(), r.getAmountReceived(),
                r.getDefaultPaid(), r.getInterestPaid(), r.getPrincipalPaid(), r.getInterestRefund(),
                r.getRefundVoucherId());
    }
}
