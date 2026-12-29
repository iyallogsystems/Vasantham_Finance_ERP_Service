package com.vasantham.finance.loan.validator;

import com.vasantham.finance.common.error.BusinessException;
import com.vasantham.finance.loan.dto.LoanPosition;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
public class LoanClosureValidator {

    public void validateRefund(BigDecimal refund, LoanPosition owed) {
        if (refund.compareTo(owed.currentMonthPaid()) > 0) {
            throw BusinessException.invalid("The refund cannot be more than the interest paid for this month: "
                    + owed.currentMonthPaid());
        }
    }

    public void validateSettlement(BigDecimal amount, BigDecimal refund, LoanPosition owed) {
        if (refund.signum() > 0) {
            throw BusinessException.invalid("A refund is given only on a full close");
        }
        if (amount.compareTo(owed.totalDue()) >= 0) {
            throw BusinessException.invalid("A settlement must be less than the total due of " + owed.totalDue()
                    + ". For the full amount, close the loan");
        }
    }

    public void requireApproval(boolean approvedByAdmin, String message) {
        if (!approvedByAdmin) {
            throw BusinessException.conflict(message);
        }
    }
}
