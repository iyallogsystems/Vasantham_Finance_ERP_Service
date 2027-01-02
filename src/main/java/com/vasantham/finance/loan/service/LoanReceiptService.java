package com.vasantham.finance.loan.service;

import com.vasantham.finance.common.audit.AuditLog;
import com.vasantham.finance.common.error.Exception.BusinessException;
import com.vasantham.finance.loan.dto.DefaultChargeRequest;
import com.vasantham.finance.loan.dto.DefaultChargeResponse;
import com.vasantham.finance.loan.dto.InstalmentResponse;
import com.vasantham.finance.loan.dto.InterestDue;
import com.vasantham.finance.loan.dto.LoanPosition;
import com.vasantham.finance.loan.dto.LoanRow;
import com.vasantham.finance.loan.dto.MonthDue;
import com.vasantham.finance.loan.dto.PaymentSplit;
import com.vasantham.finance.loan.dto.PendingInterest;
import com.vasantham.finance.loan.dto.ReceiptPreview;
import com.vasantham.finance.loan.dto.ReceiptRequest;
import com.vasantham.finance.loan.dto.ReceiptResponse;
import com.vasantham.finance.loan.dto.RepaymentPreview;
import com.vasantham.finance.loan.dto.RepaymentRequest;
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
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Comparator;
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
    private final LoanVoucherService vouchers;
    private final LoanValidator loanValidator;
    private final LoanReceiptValidator receiptValidator;
    private final PaymentSplitter splitter;
    private final AuditLog auditLog;
    private final Clock clock;

    public LoanReceiptService(LoanRepository loans, LoanReceiptRepository receipts,
                              LoanInstalmentRepository instalments, LoanDefaultChargeRepository defaultCharges,
                              LoanBalanceService balances, LoanVoucherService vouchers,
                              LoanValidator loanValidator,
                              LoanReceiptValidator receiptValidator, PaymentSplitter splitter, AuditLog auditLog,
                              Clock clock) {
        this.loans = loans;
        this.receipts = receipts;
        this.instalments = instalments;
        this.defaultCharges = defaultCharges;
        this.balances = balances;
        this.vouchers = vouchers;
        this.loanValidator = loanValidator;
        this.receiptValidator = receiptValidator;
        this.splitter = splitter;
        this.auditLog = auditLog;
        this.clock = clock;
    }

    /**
     * The collection list of a month, in date order: every active loan with an interest date in it, paid or not,
     * and every loan that still owes something from before.
     */
    public List<InterestDue> interestDue(YearMonth monthOrNull, CollectionType type) {
        YearMonth now = YearMonth.now(clock);
        YearMonth month = monthOrNull == null ? now : monthOrNull;
        // A past month would be wrong: loans closed since then are not in the list.
        if (month.isBefore(now) || month.isAfter(now.plusYears(1))) {
            throw BusinessException.invalid("Choose a month from " + now + " to " + now.plusYears(1));
        }
        List<LoanRow> rows = loans.findActive(type);
        Map<Long, MonthDue> dues = balances.monthDues(rows.stream().map(LoanRow::loan).toList(), month);
        return rows.stream()
                .map(row -> interestDue(row, dues.get(row.loan().getId())))
                .filter(d -> d.interestDate() != null || d.totalToCollect().signum() > 0)
                .sorted(Comparator.comparing(InterestDue::interestDate, Comparator.nullsFirst(Comparator.naturalOrder()))
                        .thenComparing(InterestDue::loanNo))
                .toList();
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
        BigDecimal cleared = split.interest().min(owed.interest());
        return new ReceiptPreview(owed.interest(), split.defaultAmount(), cleared, split.interest().subtract(cleared),
                owed.interest().subtract(cleared), owed.principal());
    }

    @Transactional
    public ReceiptResponse collect(Long loanId, ReceiptRequest request) {
        vouchers.requireNewRequest(request.requestId());
        Loan loan = balances.findForChange(loanId);
        PaymentSplit split = splitter.forDue(request.amount(), owed(loan, request));

        Long voucherId = vouchers.postReceipt(loan, request.date(), request.receivedInLedgerId(), split,
                "due received", request.requestId());
        LoanReceipt receipt = receipts.save(new LoanReceipt(loanId, voucherId, request.date(),
                split.defaultAmount(), split.interest(), split.principal()));
        // TODO phase 2, daily loans: once the schedule rule is confirmed, add the payment to loan_instalment.paid_amount.
        auditLog.record("loan_receipt", receipt.getId(), "RECORDED", null,
                Map.of("loanId", loanId, "amount", request.amount(), "voucherId", voucherId));
        return ReceiptResponse.from(receipt);
    }

    /** Pending amounts not entered yet are flagged, not refused, so the screen can ask for them. */
    public RepaymentPreview previewRepayment(Long loanId, RepaymentRequest request) {
        LoanPosition owed = owed(balances.find(loanId), request);
        PaymentSplit split = split(request);
        BigDecimal refund = orZero(request.interestRefund());
        return new RepaymentPreview(owed.interest(), owed.defaultAmount(), owed.interestOn(request.principal()),
                receiptValidator.isMissing(request.interest(), owed.interest()),
                receiptValidator.isMissing(request.defaultAmount(), owed.defaultAmount()),
                split.principal(), split.interest(), split.defaultAmount(),
                owed.interest().subtract(split.interest()), owed.defaultAmount().subtract(split.defaultAmount()),
                owed.currentMonthPaid(), refund, split.total().subtract(refund),
                owed.principal().subtract(split.principal()));
    }

    /** Part of the principal given back. The loan continues, and later periods are charged on what is left. */
    @Transactional
    public ReceiptResponse repay(Long loanId, RepaymentRequest request) {
        vouchers.requireNewRequest(request.requestId());
        Loan loan = balances.findForChange(loanId);
        receiptValidator.requirePendingEntered(request, owed(loan, request));
        PaymentSplit split = split(request);
        BigDecimal refund = orZero(request.interestRefund());

        Long voucherId = vouchers.postReceipt(loan, request.date(), request.receivedInLedgerId(), split,
                "part repayment", request.requestId());
        Long refundVoucherId = refund.signum() > 0
                ? vouchers.postInterestRefund(loan, request.date(), request.receivedInLedgerId(), refund,
                        request.requestId())
                : null;
        LoanReceipt receipt = receipts.save(new LoanReceipt(loanId, voucherId, request.date(),
                split.defaultAmount(), split.interest(), split.principal(), refund, refundVoucherId));
        auditLog.record("loan_receipt", receipt.getId(), "PRINCIPAL_REPAID", null,
                Map.of("loanId", loanId, "principal", split.principal(), "interest", split.interest(),
                        "default", split.defaultAmount(), "interestRefund", refund, "voucherId", voucherId));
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
        Loan loan = balances.findForChange(loanId);
        loanValidator.validateEntry(loan, request.date());
        // As of today, not the entered date, so defaults with a later date count too.
        receiptValidator.validateDefaultCharge(request.amount(),
                balances.positions(List.of(loan), LocalDate.now(clock)).get(loanId));
        LoanDefaultCharge saved = defaultCharges.save(
                new LoanDefaultCharge(loanId, request.date(), request.amount(), request.reason()));
        return DefaultChargeResponse.from(saved);
    }

    public List<DefaultChargeResponse> defaultCharges(Long loanId) {
        balances.requireExists(loanId);
        return defaultCharges.findByLoanIdOrderById(loanId).stream().map(DefaultChargeResponse::from).toList();
    }

    private LoanPosition owed(Loan loan, RepaymentRequest request) {
        LoanPosition owed = balances.positionForEntry(loan, request.date());
        receiptValidator.validateRepayment(request, owed);
        loanValidator.validateRefund(orZero(request.interestRefund()), owed.currentMonthPaid());
        return owed;
    }

    private static PaymentSplit split(RepaymentRequest request) {
        return new PaymentSplit(orZero(request.defaultAmount()), orZero(request.interest()), request.principal());
    }

    private static BigDecimal orZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private LoanPosition owed(Loan loan, ReceiptRequest request) {
        LoanPosition owed = balances.positionForEntry(loan, request.date());
        receiptValidator.validateAmount(request.amount(), owed);
        return owed;
    }

    private static InterestDue interestDue(LoanRow row, MonthDue due) {
        Loan l = row.loan();
        return new InterestDue(l.getId(), l.getLoanNo(), l.getCustomerId(), row.customerName(), row.phone(),
                l.getCollectionType(), due.interestDate(), due.interest(), due.paid(), due.oldInterest(), due.defaultAmount(), due.total());
    }

    private static PendingInterest pendingInterest(LoanRow row, LoanPosition p) {
        Loan l = row.loan();
        return new PendingInterest(l.getId(), l.getLoanNo(), l.getCustomerId(), row.customerName(), row.phone(),
                l.getCollectionType(), l.getMonthlyRate(), l.getPrincipalAmount(), p.interest(), p.pendingDays(), p.defaultAmount());
    }
}
