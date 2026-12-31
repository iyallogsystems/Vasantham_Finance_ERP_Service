package com.vasantham.finance.loan.validator;

import com.vasantham.finance.common.error.Exception.BusinessException;
import com.vasantham.finance.loan.dto.LoanPosition;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
public class LoanClosureValidator {

    public void validateSettlement(BigDecimal amount, BigDecimal refund, LoanPosition owed) {
        if (refund.signum() > 0) {
            throw BusinessException.invalid("A refund is given only on a full close");
        }
        if (amount.compareTo(owed.totalDue()) >= 0) {
            throw BusinessException.invalid("A settlement must be less than the total due of " + owed.totalDue()
                    + ". For the full amount, close the loan");
        }
    }
}
