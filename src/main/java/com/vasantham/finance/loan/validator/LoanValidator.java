package com.vasantham.finance.loan.validator;

import com.vasantham.finance.common.error.Exception.BusinessException;
import com.vasantham.finance.loan.dto.LoanPosition;
import com.vasantham.finance.loan.entity.Loan;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;

/** Checks used by more than one loan action. Validators never read the database: they check loaded data. */
@Component
public class LoanValidator {

    private final Clock clock;

    public LoanValidator(Clock clock) {
        this.clock = clock;
    }

    public void validateNewLoan(BigDecimal amount, BigDecimal interestCut, LocalDate loanDate) {
        if (interestCut.compareTo(amount) >= 0) {
            throw BusinessException.invalid("Interest is more than the loan");
        }
        requireNotFuture(loanDate, "Loan date");
    }

    public void requireActive(Loan loan) {
        if (!loan.isActive()) {
            throw BusinessException.conflict("Loan " + loan.getLoanNo() + " is already " + loan.getStatus());
        }
    }

    public void requireApproval(boolean approvedByAdmin, String message) {
        if (!approvedByAdmin) {
            throw BusinessException.conflict(message);
        }
    }

    /** The loan is active and the date is between the loan date and today. Needs no receipts. */
    public void validateEntry(Loan loan, LocalDate date) {
        requireActive(loan);
        requireNotFuture(date, "Date");
        requireNotBefore(date, loan.getLoanDate(), "the loan date");
    }

    /** An entry before the last receipt would change amounts that were already collected. */
    public void requireNotBeforeLastReceipt(LoanPosition position, LocalDate date) {
        if (position.lastReceiptDate() != null) {
            requireNotBefore(date, position.lastReceiptDate(), "the last receipt");
        }
    }

    public void validateRefund(BigDecimal refund, BigDecimal limit) {
        if (refund.compareTo(limit) > 0) {
            throw BusinessException.invalid("The refund cannot be more than " + limit
                    + ", the interest already paid that can be given back");
        }
    }

    public void requireNotFuture(LocalDate date, String field) {
        if (date.isAfter(LocalDate.now(clock))) {
            throw BusinessException.invalid(field + " cannot be in the future");
        }
    }

    public void requireNotBefore(LocalDate date, LocalDate earliest, String what) {
        if (date.isBefore(earliest)) {
            throw BusinessException.invalid("Date cannot be before " + what + " (" + earliest + ")");
        }
    }
}
