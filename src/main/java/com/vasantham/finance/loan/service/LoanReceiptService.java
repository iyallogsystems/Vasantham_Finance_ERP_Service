package com.vasantham.finance.loan.service;

import com.vasantham.finance.common.audit.AuditLog;
import com.vasantham.finance.common.error.BusinessException;
import com.vasantham.finance.loan.dto.DefaultChargeRequest;
import com.vasantham.finance.loan.dto.DefaultChargeResponse;
import com.vasantham.finance.loan.dto.InstalmentResponse;
import com.vasantham.finance.loan.dto.LoanPosition;
import com.vasantham.finance.loan.dto.LoanRow;
import com.vasantham.finance.loan.dto.PaymentSplit;
import com.vasantham.finance.loan.dto.PendingInterest;
import com.vasantham.finance.loan.dto.ReceiptPreview;
import com.vasantham.finance.loan.dto.ReceiptRequest;
import com.vasantham.finance.loan.dto.ReceiptResponse;
import com.vasantham.finance.loan.entity.Loan;
import com.vasantham.finance.loan.entity.LoanDefaultCharge;
import com.vasantham.finance.loan.entity.LoanReceipt;
import com.vasantham.finance.loan.enums.CollectionType;
import com.vasantham.finance.loan.repository.LoanDefaultChargeRepository;
import com.vasantham.finance.loan.repository.LoanInstalmentRepository;
import com.vasantham.finance.loan.repository.LoanReceiptRepository;
import com.vasantham.finance.loan.repository.LoanRepository;
import com.vasantham.finance.loan.strategy.PaymentSplitter;
import com.vasantham.finance.loan.validator.LoanReceiptValidator;
import com.vasantham.finance.loan.validator.LoanValidator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Due entry: payments, instalments and default charges. */
@Service
@Transactional(readOnly = true)
public class LoanReceiptService {

    private final LoanRepository loans;
    private final LoanReceiptRepository receipts;
    private final LoanInstalmentRepository instalments;
    private final LoanDefaultChargeRepository defaultCharges;
    private final LoanBalanceService balances;
    private final LoanValidator loanValidator;
    private final LoanReceiptValidator receiptValidator;
    private final PaymentSplitter splitter;
    private final AuditLog auditLog;
    private final Clock clock;

    public LoanReceiptService(LoanRepository loans, LoanReceiptRepository receipts,
                              LoanInstalmentRepository instalments, LoanDefaultChargeRepository defaultCharges,
                              LoanBalanceService balances, LoanValidator loanValidator,
                              LoanReceiptValidator receiptValidator, PaymentSplitter splitter, AuditLog auditLog,
                              Clock clock) {
        this.loans = loans;
        this.receipts = receipts;
        this.instalments = instalments;
        this.defaultCharges = defaultCharges;
        this.balances = balances;
        this.loanValidator = loanValidator;
        this.receiptValidator = receiptValidator;
        this.splitter = splitter;
        this.auditLog = auditLog;
        this.clock = clock;
    }

    public List<PendingInterest> pendingInterest(CollectionType type) {
        List<LoanRow> rows = loans.findActive(type);
        Map<Long, LoanPosition> positions = balances.positions(rows.stream().map(LoanRow::loan).toList(),
                LocalDate.now(clock));
        return rows.stream()
                .map(row -> pendingInterest(row, positions.get(row.loan().getId())))
                .filter(p -> p.interestAmount().signum() > 0 || p.defaultAmount().signum() > 0)
                .toList();
    }

    public ReceiptPreview preview(Long loanId, ReceiptRequest request) {
        LoanPosition owed = owed(balances.find(loanId), request);
        PaymentSplit split = splitter.forDue(request.amount(), owed);
        return new ReceiptPreview(owed.interest(), split.defaultAmount(), split.interest(), split.principal(),
                owed.interest().subtract(split.interest()), owed.principal().subtract(split.principal()));
    }

    @Transactional
    public ReceiptResponse collect(Long loanId, ReceiptRequest request) {
        Loan loan = balances.findForChange(loanId);
        PaymentSplit split = splitter.forDue(request.amount(), owed(loan, request));

        Long voucherId = postReceiptVoucher(loan, request, split);
        LoanReceipt receipt = receipts.save(new LoanReceipt(loanId, voucherId, request.date(),
                split.defaultAmount(), split.interest(), split.principal()));
        // TODO daily loans: once the schedule rule is confirmed, add the payment to loan_instalment.paid_amount.
        auditLog.record("loan_receipt", receipt.getId(), "RECORDED", null,
                Map.of("loanId", loanId, "amount", request.amount(), "voucherId", voucherId));
        return ReceiptResponse.from(receipt);
    }

    public List<ReceiptResponse> receipts(Long loanId) {
        balances.requireExists(loanId);
        return receipts.findLive(List.of(loanId)).stream().map(ReceiptResponse::from).toList();
    }

    public List<InstalmentResponse> instalments(Long loanId) {
        if (balances.find(loanId).getCollectionType() == CollectionType.MONTHLY) {
            return List.of();   // monthly loans never have a schedule, so there is nothing to read
        }
        return instalments.findByLoanIdOrderByInstalmentNo(loanId).stream()
                .map(i -> new InstalmentResponse(i.getInstalmentNo(), i.getDueDate(), i.getDueAmount(),
                        i.getPaidAmount()))
                .toList();
    }

    @Transactional
    public DefaultChargeResponse addDefaultCharge(Long loanId, DefaultChargeRequest request) {
        loanValidator.validateEntry(balances.findForChange(loanId), request.date());
        LoanDefaultCharge saved = defaultCharges.save(
                new LoanDefaultCharge(loanId, request.date(), request.amount(), request.reason()));
        return new DefaultChargeResponse(saved.getId(), saved.getChargeDate(), saved.getAmount(), saved.getReason());
    }

    Long postReceiptVoucher(Loan loan, ReceiptRequest request, PaymentSplit split) {
        // TODO accounting: RECEIPT voucher, source LOAN_SCREEN, with loan id, date and created by.
        //   Debit   received-in ledger   total
        //   Credit  DEFAULT ledger       default part
        //   Credit  INTEREST ledger      interest part
        //   Credit  loan ledger          principal part
        // Leave out lines that are zero. Use request.requestId() so a double click cannot post twice.
        // It must run inside this transaction.
        throw BusinessException.unavailable("Accounting is not available yet, so nothing was saved");
    }

    private LoanPosition owed(Loan loan, ReceiptRequest request) {
        LoanPosition owed = balances.positionForEntry(loan, request.date());
        receiptValidator.validateAmount(request.amount(), owed);
        return owed;
    }

    private static PendingInterest pendingInterest(LoanRow row, LoanPosition p) {
        Loan l = row.loan();
        return new PendingInterest(l.getId(), l.getLoanNo(), row.customerName(), row.phone(), l.getCollectionType(),
                l.getMonthlyRate(), l.getPrincipalAmount(), p.interest(), p.pendingDays(), p.defaultAmount());
    }
}
