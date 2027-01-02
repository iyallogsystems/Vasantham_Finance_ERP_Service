package com.vasantham.finance.loan.service;

import com.vasantham.finance.common.audit.AuditLog;
import com.vasantham.finance.common.error.Exception.BusinessException;
import com.vasantham.finance.common.security.CurrentUser;
import com.vasantham.finance.loan.dto.InterestDateChangeResponse;
import com.vasantham.finance.loan.dto.InterestDatePreview;
import com.vasantham.finance.loan.dto.InterestDateRequest;
import com.vasantham.finance.loan.entity.Loan;
import com.vasantham.finance.loan.entity.LoanInterestDateChange;
import com.vasantham.finance.loan.enums.CollectionType;
import com.vasantham.finance.loan.repository.LoanInterestDateChangeRepository;
import com.vasantham.finance.loan.validator.LoanValidator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

/** Moves the monthly interest date from a coming month onwards. The loan date and past months stay as they are. */
@Service
@Transactional(readOnly = true)
public class LoanInterestDateService {

    private final LoanBalanceService balances;
    private final LoanInterestDateChangeRepository changes;
    private final LoanValidator loanValidator;
    private final CurrentUser currentUser;
    private final AuditLog auditLog;
    private final Clock clock;

    public LoanInterestDateService(LoanBalanceService balances, LoanInterestDateChangeRepository changes,
                                   LoanValidator loanValidator, CurrentUser currentUser, AuditLog auditLog,
                                   Clock clock) {
        this.balances = balances;
        this.changes = changes;
        this.loanValidator = loanValidator;
        this.currentUser = currentUser;
        this.auditLog = auditLog;
        this.clock = clock;
    }

    public InterestDatePreview preview(Long loanId, LocalDate newDate) {
        Loan loan = balances.find(loanId);
        LocalDate oldDate = dateReplacedBy(loan, newDate);
        long days = ChronoUnit.DAYS.between(oldDate, newDate);
        BigDecimal month = balances.positions(List.of(loan), LocalDate.now(clock)).get(loanId).nextInterest();
        return new InterestDatePreview(oldDate, newDate, days,
                month.multiply(BigDecimal.valueOf(days)).divide(BigDecimal.valueOf(30), 2, RoundingMode.HALF_UP),
                balances.monthAfter(loan, newDate));
    }

    @Transactional
    public InterestDateChangeResponse change(Long loanId, InterestDateRequest request) {
        Loan loan = balances.findForChange(loanId);
        LocalDate oldDate = dateReplacedBy(loan, request.newDate());
        LoanInterestDateChange saved = changes.save(new LoanInterestDateChange(loanId, oldDate, request.newDate(),
                request.extraInterest(), request.reason().trim(), currentUser.id().orElse(null)));
        auditLog.record("loan", loanId, "INTEREST_DATE_CHANGED", Map.of("interestDate", oldDate.toString()),
                Map.of("interestDate", request.newDate().toString(), "extraInterest", request.extraInterest(),
                        "reason", saved.getReason()));
        return InterestDateChangeResponse.from(saved);
    }

    public List<InterestDateChangeResponse> history(Long loanId) {
        balances.requireExists(loanId);
        return changes.findByLoanIdInOrderByOldDate(List.of(loanId)).stream()
                .map(InterestDateChangeResponse::from).toList();
    }

    /** The interest date just before newDate. It must still be to come, so nothing already due is changed. */
    private LocalDate dateReplacedBy(Loan loan, LocalDate newDate) {
        loanValidator.requireActive(loan);
        if (loan.getCollectionType() != CollectionType.MONTHLY) {
            throw BusinessException.conflict("Only a monthly loan's interest date can be changed");
        }
        LocalDate today = LocalDate.now(clock);
        // Far dates are never needed, and would make the schedule long.
        if (newDate.isAfter(today.plusYears(1))) {
            throw BusinessException.invalid("The new date must be within one year");
        }
        List<LoanInterestDateChange> earlier = changes.findByLoanIdInOrderByOldDate(List.of(loan.getId()));
        if (!earlier.isEmpty() && newDate.isBefore(earlier.getLast().getNewDate())) {
            throw BusinessException.conflict("The interest date already changes on " + earlier.getLast().getNewDate()
                    + ". Choose a later date");
        }
        // Up to today at least, so an old newDate still finds the next interest date for the message below.
        List<LocalDate> dates = balances.interestDates(loan, earlier, newDate.isAfter(today) ? newDate : today);
        if (dates.contains(newDate)) {
            throw BusinessException.invalid(newDate + " is already an interest date of this loan");
        }
        LocalDate next = dates.stream().filter(d -> d.isAfter(today)).findFirst().orElseThrow();
        if (newDate.isBefore(next)) {
            throw BusinessException.invalid("The new date must be after the next interest date, " + next);
        }
        return dates.stream().filter(d -> d.isBefore(newDate)).toList().getLast();
    }
}
