package com.vasantham.finance.loan.service;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.vasantham.finance.common.audit.AuditLog;
import com.vasantham.finance.common.error.Exception.BusinessException;
import com.vasantham.finance.common.error.Exception.NotFoundException;
import com.vasantham.finance.common.security.CurrentUser;
import com.vasantham.finance.loan.dto.PledgeRequest;
import com.vasantham.finance.loan.dto.PledgeResponse;
import com.vasantham.finance.loan.dto.PledgeReturnRequest;
import com.vasantham.finance.loan.entity.Loan;
import com.vasantham.finance.loan.entity.LoanPledge;
import com.vasantham.finance.loan.enums.PledgeStatus;
import com.vasantham.finance.loan.repository.LoanPledgeRepository;
import com.vasantham.finance.loan.validator.LoanPledgeValidator;
import com.vasantham.finance.loan.validator.LoanValidator;

/** Items pledged against a loan. */
@Service
@Transactional(readOnly = true)
public class LoanPledgeService {

    private final LoanPledgeRepository pledges;
    private final LoanBalanceService balances;
    private final LoanValidator loanValidator;
    private final LoanPledgeValidator pledgeValidator;
    private final CurrentUser currentUser;
    private final AuditLog auditLog;

    public LoanPledgeService(LoanPledgeRepository pledges, LoanBalanceService balances, LoanValidator loanValidator,
                             LoanPledgeValidator pledgeValidator, CurrentUser currentUser, AuditLog auditLog) {
        this.pledges = pledges;
        this.balances = balances;
        this.loanValidator = loanValidator;
        this.pledgeValidator = pledgeValidator;
        this.currentUser = currentUser;
        this.auditLog = auditLog;
    }

    @Transactional
    public PledgeResponse add(Long loanId, PledgeRequest request) {
        loanValidator.requireNotFuture(request.receivedDate(), "Received date");
        loanValidator.requireActive(balances.findForChange(loanId));
        return PledgeResponse.from(pledges.save(new LoanPledge(loanId, request.itemType(),
                request.description().trim(), request.referenceNo(), request.estimatedValue(),
                request.receivedDate())));
    }

    public List<PledgeResponse> list(Long loanId) {
        balances.requireExists(loanId);
        return pledges.findByLoanIdOrderById(loanId).stream().map(PledgeResponse::from).toList();
    }

    /**
     * For an item collected after the loan was closed. While the loan is active the item is its security,
     * so an admin must approve; normally items go back as part of closing.
     */
    @Transactional
    public PledgeResponse markReturned(Long loanId, Long pledgeId, PledgeReturnRequest request) {
        Loan loan = balances.findForChange(loanId);
        if (loan.isActive()) {
            loanValidator.requireApproval(currentUser.isActiveAdmin(request.approvedByUserId()),
                    "The loan is still active. Return the item while closing the loan, or get admin approval");
        }
        return PledgeResponse.from(giveBack(loanId, pledgeId, request.returnedDate(), request.returnedTo(),
                request.approvedByUserId()));
    }

    /**
     * Hands items back as part of closing. Runs in the closing transaction, so if the close fails they stay held.
     *
     * @return true when the loan still holds an item after this
     */
    @Transactional
    public boolean returnOnClosing(Long loanId, Set<Long> pledgeIds, String returnedTo, LocalDate date,
                                   Long approvedBy) {
        if (pledgeIds != null && !pledgeIds.isEmpty()) {
            if (returnedTo == null || returnedTo.isBlank()) {
                throw BusinessException.invalid("Enter who received the returned items");
            }
            pledgeIds.forEach(id -> giveBack(loanId, id, date, returnedTo, approvedBy));
        }
        return pledges.existsByLoanIdAndStatus(loanId, PledgeStatus.HELD);
    }

    private LoanPledge giveBack(Long loanId, Long pledgeId, LocalDate date, String returnedTo, Long approvedBy) {
        LoanPledge pledge = pledges.findByIdAndLoanId(pledgeId, loanId)
                .orElseThrow(() -> new NotFoundException("Pledge " + pledgeId + " not found on this loan"));
        pledgeValidator.validateReturn(pledge, date);
        pledge.markReturned(date, returnedTo.trim());
        auditLog.record("loan_pledge", pledgeId, "RETURNED", Map.of("status", "HELD"),
                Map.of("status", "RETURNED", "returnedTo", pledge.getReturnedTo(),
                        "approvedBy", String.valueOf(approvedBy)));
        return pledge;
    }
}
