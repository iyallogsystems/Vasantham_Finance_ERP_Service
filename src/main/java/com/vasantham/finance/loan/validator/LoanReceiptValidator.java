package com.vasantham.finance.loan.validator;

import com.vasantham.finance.common.error.Exception.BusinessException;
import com.vasantham.finance.loan.dto.LoanPosition;
import com.vasantham.finance.loan.dto.RepaymentRequest;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
public class LoanReceiptValidator {

    public void validateAmount(BigDecimal amount, LoanPosition owed) {
        if (amount.compareTo(owed.dueLimit()) > 0) {
            throw BusinessException.invalid("A due can be at most " + owed.dueLimit()
                    + ": what is pending and the next month's interest. To reduce the principal, use principal repayment");
        }
    }

    /** Stops a mistyped amount. An added default cannot be removed. */
    public void validateDefaultCharge(BigDecimal amount, LoanPosition owed) {
        BigDecimal limit = owed.principal().subtract(owed.defaultAmount()).max(BigDecimal.ZERO);
        if (amount.compareTo(limit) > 0) {
            throw BusinessException.invalid("A default can be at most " + limit
                    + ": the unpaid default cannot be more than the remaining principal");
        }
    }

    /** Amounts that were entered must fit what is owed. */
    public void validateRepayment(RepaymentRequest request, LoanPosition owed) {
        if (request.principal().compareTo(owed.principal()) >= 0) {
            throw BusinessException.invalid("A part repayment must be less than the remaining principal of "
                    + owed.principal() + ". For the full amount, close the loan");
        }
        BigDecimal share = owed.interestOn(request.principal());
        if (request.interest() != null && request.interest().compareTo(share) > 0) {
            throw BusinessException.invalid("Interest on the repaid amount is " + share
                    + ". Collect interest on the remaining loan as a due, so it gets its own voucher");
        }
        requireWithin(request.defaultAmount(), owed.defaultAmount(), "Default");
    }

    /** Staff decide how much of a pending amount to collect, but they must decide: 0 is an answer, blank is not. */
    public void requirePendingEntered(RepaymentRequest request, LoanPosition owed) {
        if (isMissing(request.interest(), owed.interest())) {
            throw BusinessException.conflict("Interest of " + owed.interest()
                    + " is pending, " + owed.interestOn(request.principal())
                    + " of it on the repaid amount. Enter how much interest is collected now (0 if none)");
        }
        if (isMissing(request.defaultAmount(), owed.defaultAmount())) {
            throw BusinessException.conflict("Default of " + owed.defaultAmount()
                    + " is pending. Enter how much default is collected now (0 if none)");
        }
    }

    public boolean isMissing(BigDecimal entered, BigDecimal pending) {
        return entered == null && pending.signum() > 0;
    }

    private static void requireWithin(BigDecimal entered, BigDecimal pending, String what) {
        if (entered != null && entered.compareTo(pending) > 0) {
            throw BusinessException.invalid(what + " collected cannot be more than the pending " + pending);
        }
    }
}
