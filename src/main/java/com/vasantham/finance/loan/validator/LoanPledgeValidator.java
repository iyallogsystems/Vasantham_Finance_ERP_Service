package com.vasantham.finance.loan.validator;

import com.vasantham.finance.common.error.Exception.BusinessException;
import com.vasantham.finance.loan.entity.LoanPledge;
import com.vasantham.finance.loan.enums.PledgeStatus;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

@Component
public class LoanPledgeValidator {

    private final LoanValidator loanValidator;

    public LoanPledgeValidator(LoanValidator loanValidator) {
        this.loanValidator = loanValidator;
    }

    public void validateReturn(LoanPledge pledge, LocalDate returnedDate) {
        if (pledge.getStatus() == PledgeStatus.RETURNED) {
            throw BusinessException.conflict("This item is already returned");
        }
        loanValidator.requireNotFuture(returnedDate, "Returned date");
        loanValidator.requireNotBefore(returnedDate, pledge.getReceivedDate(), "the received date");
    }
}
