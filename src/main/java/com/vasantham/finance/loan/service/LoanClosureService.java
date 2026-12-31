package com.vasantham.finance.loan.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.vasantham.finance.common.audit.AuditLog;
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
import com.vasantham.finance.loan.repository.LoanClosureRepository;
import com.vasantham.finance.loan.repository.LoanReceiptRepository;
import com.vasantham.finance.loan.strategy.PaymentSplitter;
import com.vasantham.finance.loan.validator.LoanClosureValidator;
import com.vasantham.finance.loan.validator.LoanValidator;

/** Closing a loan in full, or settling it for less. */
@Service
@Transactional(readOnly = true)
public class LoanClosureService {

    private final LoanBalanceService balanceService;
    private final LoanReceiptRepository loanReceiptRepository;
    private final LoanClosureRepository loanClosureRepository;
    private final LoanPledgeService loanPledgeService;
    private final LoanVoucherService loanVoucherService;
    private final LoanValidator loanValidator;
    private final LoanClosureValidator loanClosureValidator;
    private final PaymentSplitter paymentSplitter;
    private final CurrentUser currentUser;
    private final AuditLog auditLog;

    public LoanClosureService(LoanBalanceService balanceService, LoanReceiptRepository loanReceiptRepository,
                              LoanClosureRepository loanClosureRepository, LoanPledgeService loanPledgeService,
                              LoanVoucherService loanVoucherService, LoanValidator loanValidator,
                              LoanClosureValidator loanClosureValidator, PaymentSplitter paymentSplitter,
                              CurrentUser currentUser, AuditLog auditLog) {
        this.balanceService = balanceService;
        this.loanReceiptRepository = loanReceiptRepository;
        this.loanClosureRepository = loanClosureRepository;
        this.loanPledgeService = loanPledgeService;
        this.loanVoucherService = loanVoucherService;
        this.loanValidator = loanValidator;
        this.loanClosureValidator = loanClosureValidator;
        this.paymentSplitter = paymentSplitter;
        this.currentUser = currentUser;
        this.auditLog = auditLog;
    }

    public ClosurePreview preview(Long loanId, ClosurePreviewRequest request) {
        LoanPosition owed = balanceService.positionForEntry(balanceService.find(loanId), request.date());
        BigDecimal refund = orZero(request.interestRefund());
        BigDecimal settlement = request.settlementAmount();
        if (settlement == null) {
            loanValidator.validateRefund(refund, owed.closingRefundLimit());
            return preview(owed, refund, owed.totalDue().subtract(refund), BigDecimal.ZERO);
        }
        loanClosureValidator.validateSettlement(settlement, refund, owed);
        return preview(owed, refund, settlement, owed.totalDue().subtract(settlement));
    }

    /** Receives the money, hands back the pledged items and closes the loan, all or nothing. */
    @Transactional
    public ClosureResponse close(Long loanId, CloseRequest request) {
        Loan loan = balanceService.findForChange(loanId);
        LoanPosition owed = balanceService.positionForEntry(loan, request.date());
        BigDecimal refund = orZero(request.interestRefund());
        loanValidator.validateRefund(refund, owed.closingRefundLimit());
        boolean stillHeld = loanPledgeService.returnOnClosing(loanId, request.returnedPledgeIds(),
                request.returnedTo(), request.date(), request.approvedByUserId());
        if (stillHeld) {
            loanValidator.requireApproval(currentUser.isActiveAdmin(request.approvedByUserId()),
                    "A pledged item is still held. Return it with this close or get admin approval");
        }

        PaymentSplit split = new PaymentSplit(owed.defaultAmount(), owed.interest(), owed.principal());
        Long receiptVoucherId = receive(loan, request.date(), request.receivedInLedgerId(), split,
                "loan closed", request.requestId());
        Long refundVoucherId = refund.signum() > 0
                ? loanVoucherService.postInterestRefund(loan, request.date(), request.receivedInLedgerId(), refund,
                        request.requestId())
                : null;
        return save(loan, new LoanClosure(loanId, ClosureType.CLOSED, request.date(), owed.totalDue(),
                split.total(), refund, null, receiptVoucherId, null, refundVoucherId, request.approvedByUserId()));
    }

    @Transactional
    public ClosureResponse settle(Long loanId, SettleRequest request) {
        Loan loan = balanceService.findForChange(loanId);
        LoanPosition owed = balanceService.positionForEntry(loan, request.date());
        loanClosureValidator.validateSettlement(request.amount(), BigDecimal.ZERO, owed);
        loanValidator.requireApproval(currentUser.isActiveAdmin(request.approvedByUserId()),
                "A settlement needs an admin's approval");
        // Items may stay held after a settlement: the admin's approval above covers it.
        loanPledgeService.returnOnClosing(loanId, request.returnedPledgeIds(), request.returnedTo(), request.date(),
                request.approvedByUserId());

        PaymentSplit split = paymentSplitter.forSettlement(request.amount(), owed);
        Long receiptVoucherId = receive(loan, request.date(), request.receivedInLedgerId(), split,
                "loan settled", request.requestId());
        BigDecimal principalWaived = owed.principal().subtract(split.principal());
        Long waiverVoucherId = principalWaived.signum() > 0
                ? loanVoucherService.postWaiver(loan, request.date(), principalWaived, request.requestId())
                : null;
        return save(loan, new LoanClosure(loanId, ClosureType.SETTLED, request.date(), owed.totalDue(),
                split.total(), BigDecimal.ZERO, request.reason().trim(), receiptVoucherId, waiverVoucherId, null,
                request.approvedByUserId()));
    }

    /** Posts the voucher and records the payment. A loan that owes nothing has neither. */
    private Long receive(Loan loan, LocalDate date, Long ledgerId, PaymentSplit split, String what,
                         String requestId) {
        if (split.total().signum() == 0) {
            return null;
        }
        Long voucherId = loanVoucherService.postReceipt(loan, date, ledgerId, split, what, requestId);
        loanReceiptRepository.save(new LoanReceipt(loan.getId(), voucherId, date, split.defaultAmount(), split.interest(),
                split.principal()));
        return voucherId;
    }

    /** The status and the closure record are saved together: the database rejects one without the other. */
    private ClosureResponse save(Loan loan, LoanClosure closure) {
        loan.close(closure.getClosureType());
        loanClosureRepository.save(closure);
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

    private static ClosurePreview preview(LoanPosition owed, BigDecimal refund, BigDecimal net, BigDecimal waived) {
        return new ClosurePreview(owed.principal(), owed.interest(), owed.defaultAmount(), owed.totalDue(),
                owed.closingRefundLimit(), refund,
                net, waived);
    }

    private static BigDecimal orZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
