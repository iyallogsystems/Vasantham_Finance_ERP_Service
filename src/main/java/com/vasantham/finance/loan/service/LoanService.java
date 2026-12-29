package com.vasantham.finance.loan.service;

import com.vasantham.finance.common.audit.AuditLog;
import com.vasantham.finance.common.dto.PageResponse;
import com.vasantham.finance.common.error.BusinessException;
import com.vasantham.finance.common.security.CurrentUser;
import com.vasantham.finance.customer.entity.Customer;
import com.vasantham.finance.customer.service.CustomerService;
import com.vasantham.finance.loan.dto.GuarantorRequest;
import com.vasantham.finance.loan.dto.LoanCreated;
import com.vasantham.finance.loan.dto.LoanDetail;
import com.vasantham.finance.loan.dto.LoanFilter;
import com.vasantham.finance.loan.dto.LoanPosition;
import com.vasantham.finance.loan.dto.LoanPreview;
import com.vasantham.finance.loan.dto.LoanRequest;
import com.vasantham.finance.loan.dto.LoanRow;
import com.vasantham.finance.loan.dto.LoanSummary;
import com.vasantham.finance.loan.entity.Loan;
import com.vasantham.finance.loan.entity.LoanGuarantor;
import com.vasantham.finance.loan.repository.LoanClosureRepository;
import com.vasantham.finance.loan.repository.LoanGuarantorRepository;
import com.vasantham.finance.loan.repository.LoanRepository;
import com.vasantham.finance.loan.strategy.LoanRuleProperties;
import com.vasantham.finance.loan.validator.LoanValidator;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Giving a loan, and finding loans. */
@Service
@Transactional(readOnly = true)
public class LoanService {

    private final LoanRepository loans;
    private final LoanGuarantorRepository guarantors;
    private final LoanClosureRepository closures;
    private final CustomerService customers;
    private final LoanBalanceService balances;
    private final LoanValidator validator;
    private final LoanRuleProperties rules;
    private final CurrentUser currentUser;
    private final AuditLog auditLog;
    private final Clock clock;

    public LoanService(LoanRepository loans, LoanGuarantorRepository guarantors, LoanClosureRepository closures,
                       CustomerService customers, LoanBalanceService balances, LoanValidator validator,
                       LoanRuleProperties rules, CurrentUser currentUser, AuditLog auditLog, Clock clock) {
        this.loans = loans;
        this.guarantors = guarantors;
        this.closures = closures;
        this.customers = customers;
        this.balances = balances;
        this.validator = validator;
        this.rules = rules;
        this.currentUser = currentUser;
        this.auditLog = auditLog;
        this.clock = clock;
    }

    /** Reads nothing from the database, so the screen can call it while staff are typing. */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.SUPPORTS)
    public LoanPreview preview(LoanRequest request) {
        BigDecimal interest = balances.firstInterest(request.collectionType(), request.amount(),
                request.monthlyRate());
        validator.validateNewLoan(request.amount(), interest, request.loanDate());
        return new LoanPreview(request.amount(), interest, request.amount().subtract(interest),
                request.documentCharge() == null ? BigDecimal.ZERO : request.documentCharge());
    }

    @Transactional
    public LoanCreated create(LoanRequest request) {
        LoanPreview figures = preview(request);
        Customer customer = customers.find(request.customerId());
        requireFunds(request.payFromLedgerId(), figures.customerReceives());

        Long userId = currentUser.requireId();
        Long branchId = loans.findBranchId(rules.branchCode()).orElseThrow(
                () -> BusinessException.unavailable("Branch " + rules.branchCode() + " is not set up"));
        int loanNo = loans.nextLoanNo();
        Long ledgerId = createLoanLedger(customer.getName() + ", loan " + loanNo, branchId);
        Loan loan = loans.saveAndFlush(new Loan(loanNo, customer.getId(), branchId, ledgerId,
                request.collectionType(), request.amount(), request.monthlyRate(), figures.documentCharge(),
                request.loanDate(), userId));
        saveGuarantors(loan.getId(), request.guarantors());

        Long paymentVoucherId = postPaymentVoucher(loan, request, figures);
        Long chargeVoucherId = figures.documentCharge().signum() > 0
                ? postDocumentChargeVoucher(loan, request) : null;
        auditLog.record("loan", loan.getId(), "CREATED", null,
                Map.of("loanNo", loanNo, "customerId", customer.getId(), "amount", request.amount()));
        return new LoanCreated(loan.getId(), loanNo, paymentVoucherId, chargeVoucherId);
    }

    public PageResponse<LoanSummary> search(LoanFilter f, Pageable page) {
        // The order is fixed in the query, so any sort sent by the caller is dropped.
        return PageResponse.of(loans.search(f.status(), f.collectionType(), null, blankToNull(f.name()),
                blankToNull(f.phone()), f.amount(), f.rate(), f.loanDate(), f.closedDate(),
                PageRequest.of(page.getPageNumber(), page.getPageSize())), LoanSummary::from);
    }

    public List<LoanSummary> ofCustomer(Long customerId) {
        customers.requireExists(customerId);
        return loans.findOfCustomer(customerId).stream().map(LoanSummary::from).toList();
    }

    public LoanDetail get(Long loanId) {
        Loan loan = balances.find(loanId);
        Customer customer = customers.find(loan.getCustomerId());
        List<LoanDetail.Guarantor> people = guarantors.findByLoanIdOrderById(loanId).stream()
                .map(g -> new LoanDetail.Guarantor(g.getId(), g.getName(), g.getPhone(), g.getRelationship()))
                .toList();
        if (loan.isActive()) {
            LoanPosition p = balances.positions(List.of(loan), LocalDate.now(clock)).get(loanId);
            return new LoanDetail(summary(loan, customer, null), loan.getDocumentCharge(), p.principal(),
                    p.interest(), p.defaultAmount(), p.nextInterestDate(), people, null);
        }
        LoanDetail.Closure closure = closures.findById(loanId)
                .map(c -> new LoanDetail.Closure(c.getClosedDate(), c.getTotalDue(), c.getAmountReceived(),
                        c.getAmountWaived(), c.getInterestRefund(), c.getReason()))
                .orElseThrow(() -> new IllegalStateException("Loan " + loanId + " has no closure record"));
        return new LoanDetail(summary(loan, customer, closure.closedDate()), loan.getDocumentCharge(),
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, null, people, closure);
    }

    // ----- Accounting: to do when the accounting module is ready. Run inside this transaction. -----

    void requireFunds(Long payFromLedgerId, BigDecimal amount) {
        // TODO accounting: reject with a clear message if this cash or bank ledger holds less than the amount.
        throw BusinessException.unavailable("Accounting is not available yet, so nothing was saved");
    }

    Long createLoanLedger(String ledgerName, Long branchId) {
        // TODO accounting: create a ledger in group "Loans & Advances (Asset)" and return its id.
        throw BusinessException.unavailable("Accounting is not available yet, so nothing was saved");
    }

    Long postPaymentVoucher(Loan loan, LoanRequest request, LoanPreview figures) {
        // TODO accounting: PAYMENT voucher, source LOAN_SCREEN, with loan id, loan date and created by.
        //   Debit   loan ledger        loan amount
        //   Credit  pay-from ledger    customer receives
        //   Credit  INTEREST ledger    interest cut upfront
        // Use request.requestId() as the voucher request id, so a double click cannot post twice.
        throw BusinessException.unavailable("Accounting is not available yet, so nothing was saved");
    }

    Long postDocumentChargeVoucher(Loan loan, LoanRequest request) {
        // TODO accounting: RECEIPT voucher.
        //   Debit   pay-from ledger    document charge
        //   Credit  DOCCHARGE ledger   document charge
        // Request ids are unique, so use requestId + "-doc" here.
        throw BusinessException.unavailable("Accounting is not available yet, so nothing was saved");
    }

    // -----------------------------------------------------------------------------------------------

    private void saveGuarantors(Long loanId, List<GuarantorRequest> requests) {
        if (requests != null) {
            guarantors.saveAll(requests.stream()
                    .map(g -> new LoanGuarantor(loanId, g.name().trim(), g.phone(), g.relationship()))
                    .toList());
        }
    }

    private static LoanSummary summary(Loan loan, Customer customer, LocalDate closedDate) {
        return LoanSummary.from(new LoanRow(loan, customer.getName(), customer.getPhone(), closedDate));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
