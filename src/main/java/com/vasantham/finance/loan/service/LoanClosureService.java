package com.vasantham.finance.loan.service;

import com.vasantham.finance.common.audit.AuditLog;
import com.vasantham.finance.common.error.BusinessException;
import com.vasantham.finance.common.security.CurrentUser;
import com.vasantham.finance.loan.dto.CloseRequest;
import com.vasantham.finance.loan.dto.ClosurePreview;
import com.vasantham.finance.loan.dto.ClosurePreviewRequest;
import com.vasantham.finance.loan.dto.ClosureResponse;
import com.vasantham.finance.loan.dto.LoanPosition;
import com.vasantham.finance.loan.dto.PaymentSplit;
import com.vasantham.finance.loan.dto.SettleRequest;
import com.vasantham.finance.loan.entity.Loan;
import com.vasantham.finance.loan.entity.LoanClosure;
import com.vasantham.finance.loan.entity.LoanReceipt;
import com.vasantham.finance.loan.enums.ClosureType;
import com.vasantham.finance.loan.enums.PledgeStatus;
import com.vasantham.finance.loan.repository.LoanClosureRepository;
import com.vasantham.finance.loan.repository.LoanPledgeRepository;
import com.vasantham.finance.loan.repository.LoanReceiptRepository;
import com.vasantham.finance.loan.strategy.PaymentSplitter;
import com.vasantham.finance.loan.validator.LoanClosureValidator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

/** Closing a loan in full, or settling it for less. */
@Service
@Transactional(readOnly = true)
public class LoanClosureService {

    private final LoanBalanceService balances;
    private final LoanReceiptRepository receipts;
    private final LoanClosureRepository closures;
    private final LoanPledgeRepository pledges;
    private final LoanClosureValidator validator;
    private final PaymentSplitter splitter;
    private final CurrentUser currentUser;
    private final AuditLog auditLog;

    public LoanClosureService(LoanBalanceService balances, LoanReceiptRepository receipts,
                              LoanClosureRepository closures, LoanPledgeRepository pledges,
                              LoanClosureValidator validator, PaymentSplitter splitter, CurrentUser currentUser,
                              AuditLog auditLog) {
        this.balances = balances;
        this.receipts = receipts;
        this.closures = closures;
        this.pledges = pledges;
        this.validator = validator;
        this.splitter = splitter;
        this.currentUser = currentUser;
        this.auditLog = auditLog;
    }

    public ClosurePreview preview(Long loanId, ClosurePreviewRequest request) {
        LoanPosition owed = balances.positionForEntry(balances.find(loanId), request.date());
        BigDecimal refund = orZero(request.interestRefund());
        BigDecimal settlement = request.settlementAmount();
        if (settlement == null) {
            validator.validateRefund(refund, owed);
            return preview(owed, refund, owed.totalDue().subtract(refund), BigDecimal.ZERO);
        }
        validator.validateSettlement(settlement, refund, owed);
        return preview(owed, refund, settlement, owed.totalDue().subtract(settlement));
    }

    @Transactional
    public ClosureResponse close(Long loanId, CloseRequest request) {
        Loan loan = balances.findForChange(loanId);
        LoanPosition owed = balances.positionForEntry(loan, request.date());
        BigDecimal refund = orZero(request.interestRefund());
        validator.validateRefund(refund, owed);
        if (pledges.existsByLoanIdAndStatus(loanId, PledgeStatus.HELD)) {
            validator.requireApproval(isAdmin(request.approvedByUserId()),
                    "A pledged item is still held. Return it or get admin approval");
        }

        PaymentSplit split = new PaymentSplit(owed.defaultAmount(), owed.interest(), owed.principal());
        Long receiptVoucherId = receive(loan, request.date(), request.receivedInLedgerId(), split,
                request.requestId());
        Long refundVoucherId = refund.signum() > 0
                ? postRefundVoucher(loan, request.date(), request.receivedInLedgerId(), refund, request.requestId())
                : null;
        return save(loan, new LoanClosure(loanId, ClosureType.CLOSED, request.date(), owed.totalDue(),
                split.total(), refund, null, receiptVoucherId, null, refundVoucherId, request.approvedByUserId()));
    }

    @Transactional
    public ClosureResponse settle(Long loanId, SettleRequest request) {
        Loan loan = balances.findForChange(loanId);
        LoanPosition owed = balances.positionForEntry(loan, request.date());
        validator.validateSettlement(request.amount(), BigDecimal.ZERO, owed);
        validator.requireApproval(isAdmin(request.approvedByUserId()), "A settlement needs an admin's approval");

        PaymentSplit split = splitter.forSettlement(request.amount(), owed);
        Long receiptVoucherId = receive(loan, request.date(), request.receivedInLedgerId(), split,
                request.requestId());
        BigDecimal principalWaived = owed.principal().subtract(split.principal());
        Long waiverVoucherId = principalWaived.signum() > 0
                ? postWaiverVoucher(loan, request.date(), principalWaived, request.requestId())
                : null;
        return save(loan, new LoanClosure(loanId, ClosureType.SETTLED, request.date(), owed.totalDue(),
                split.total(), BigDecimal.ZERO, request.reason().trim(), receiptVoucherId, waiverVoucherId, null,
                request.approvedByUserId()));
    }

    // ----- Accounting: to do when the accounting module is ready. Run inside this transaction. -----

    Long postReceiptVoucher(Loan loan, LocalDate date, Long receivedInLedgerId, PaymentSplit split,
                            String requestId) {
        // TODO accounting: RECEIPT voucher, source LOAN_SCREEN, with loan id, date and created by.
        //   Debit   received-in ledger   total
        //   Credit  DEFAULT ledger       default part
        //   Credit  INTEREST ledger      interest part
        //   Credit  loan ledger          principal part
        // Leave out lines that are zero. Use requestId so a double click cannot post twice.
        throw BusinessException.unavailable("Accounting is not available yet, so nothing was saved");
    }

    Long postRefundVoucher(Loan loan, LocalDate date, Long payFromLedgerId, BigDecimal refund, String requestId) {
        // TODO accounting: PAYMENT voucher.
        //   Debit   INTEREST ledger   refund
        //   Credit  pay-from ledger   refund
        // Request ids are unique, so use requestId + "-refund" here.
        throw BusinessException.unavailable("Accounting is not available yet, so nothing was saved");
    }

    Long postWaiverVoucher(Loan loan, LocalDate date, BigDecimal principalWaived, String requestId) {
        // TODO accounting: JOURNAL voucher.
        //   Debit   WAIVER ledger   principal waived
        //   Credit  loan ledger     principal waived
        // Request ids are unique, so use requestId + "-waiver" here.
        throw BusinessException.unavailable("Accounting is not available yet, so nothing was saved");
    }

    // -----------------------------------------------------------------------------------------------

    /** Posts the voucher and records the payment. A loan that owes nothing has neither. */
    private Long receive(Loan loan, LocalDate date, Long ledgerId, PaymentSplit split, String requestId) {
        if (split.total().signum() == 0) {
            return null;
        }
        Long voucherId = postReceiptVoucher(loan, date, ledgerId, split, requestId);
        receipts.save(new LoanReceipt(loan.getId(), voucherId, date, split.defaultAmount(), split.interest(),
                split.principal()));
        return voucherId;
    }

    /** The status and the closure record are saved together: the database rejects one without the other. */
    private ClosureResponse save(Loan loan, LoanClosure closure) {
        loan.close(closure.getClosureType());
        closures.save(closure);
        ClosureResponse response = new ClosureResponse(loan.getId(), loan.getStatus(), closure.getTotalDue(),
                closure.getAmountReceived(), closure.getAmountWaived(), closure.getInterestRefund(),
                closure.getReceiptVoucherId(), closure.getWaiverVoucherId(), closure.getRefundVoucherId());
        auditLog.record("loan", loan.getId(), closure.getClosureType().name(), Map.of("status", "ACTIVE"),
                Map.of("status", loan.getStatus(), "totalDue", closure.getTotalDue(),
                        "received", closure.getAmountReceived(), "waived", closure.getAmountWaived(),
                        "interestRefund", closure.getInterestRefund(),
                        "approvedBy", String.valueOf(closure.getApprovedBy())));
        return response;
    }

    private boolean isAdmin(Long userId) {
        return userId != null && currentUser.isActiveAdmin(userId);
    }

    private static ClosurePreview preview(LoanPosition owed, BigDecimal refund, BigDecimal net, BigDecimal waived) {
        return new ClosurePreview(owed.principal(), owed.interest(), owed.defaultAmount(), owed.totalDue(), refund,
                net, waived);
    }

    private static BigDecimal orZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
