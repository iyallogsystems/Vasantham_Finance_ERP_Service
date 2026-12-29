package com.vasantham.finance.loan.validator;

import com.vasantham.finance.common.error.BusinessException;
import com.vasantham.finance.loan.dto.LoanPosition;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
public class LoanReceiptValidator {

    public void validateAmount(BigDecimal amount, LoanPosition owed) {
        if (amount.compareTo(owed.totalDue()) > 0) {
            throw BusinessException.invalid("This is " + amount.subtract(owed.totalDue())
                    + " more than the customer owes");
        }
    }
}
