package com.vasantham.finance.loan.service;

import com.vasantham.finance.common.audit.AuditLog;
import com.vasantham.finance.common.error.NotFoundException;
import com.vasantham.finance.loan.dto.PledgeRequest;
import com.vasantham.finance.loan.dto.PledgeResponse;
import com.vasantham.finance.loan.dto.PledgeReturnRequest;
import com.vasantham.finance.loan.entity.LoanPledge;
import com.vasantham.finance.loan.repository.LoanPledgeRepository;
import com.vasantham.finance.loan.validator.LoanPledgeValidator;
import com.vasantham.finance.loan.validator.LoanValidator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/** Items pledged against a loan. */
@Service
@Transactional(readOnly = true)
public class LoanPledgeService {

    private final LoanPledgeRepository pledges;
    private final LoanBalanceService balances;
    private final LoanValidator loanValidator;
    private final LoanPledgeValidator pledgeValidator;
    private final AuditLog auditLog;

    public LoanPledgeService(LoanPledgeRepository pledges, LoanBalanceService balances, LoanValidator loanValidator,
                             LoanPledgeValidator pledgeValidator, AuditLog auditLog) {
        this.pledges = pledges;
        this.balances = balances;
        this.loanValidator = loanValidator;
        this.pledgeValidator = pledgeValidator;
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

    /** Also allowed on a closed loan: an admin can close one while an item is still held. */
    @Transactional
    public PledgeResponse markReturned(Long loanId, Long pledgeId, PledgeReturnRequest request) {
        balances.findForChange(loanId);
        LoanPledge pledge = pledges.findByIdAndLoanId(pledgeId, loanId)
                .orElseThrow(() -> new NotFoundException("Pledge " + pledgeId + " not found on this loan"));
        pledgeValidator.validateReturn(pledge, request.returnedDate());
        pledge.markReturned(request.returnedDate(), request.returnedTo().trim());
        auditLog.record("loan_pledge", pledgeId, "RETURNED", Map.of("status", "HELD"),
                Map.of("status", "RETURNED", "returnedTo", pledge.getReturnedTo()));
        return PledgeResponse.from(pledge);
    }
}
