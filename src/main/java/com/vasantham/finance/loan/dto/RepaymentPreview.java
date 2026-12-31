package com.vasantham.finance.loan.dto;

import java.math.BigDecimal;

/**
 * interestRequired and defaultRequired mean something is pending and staff have not entered how much to collect.
 *
 * @param interestOnRepaid the pending interest on the repaid amount: the most that can be collected with it
 * @param refundLimit the most interest that can be given back
 * @param netToPay    what the customer hands over, after the refund
 */
public record RepaymentPreview(BigDecimal interestDue, BigDecimal defaultDue, BigDecimal interestOnRepaid,
                               boolean interestRequired, boolean defaultRequired, BigDecimal principalCleared, BigDecimal interestCleared,
                               BigDecimal defaultCleared, BigDecimal interestStillPending,
                               BigDecimal defaultStillPending, BigDecimal refundLimit, BigDecimal interestRefund,
                               BigDecimal netToPay, BigDecimal principalAfter) {
}
