package com.vasantham.finance.loan.service;

import com.vasantham.finance.common.error.NotFoundException;
import com.vasantham.finance.loan.dto.LoanPosition;
import com.vasantham.finance.loan.entity.Loan;
import com.vasantham.finance.loan.entity.LoanDefaultCharge;
import com.vasantham.finance.loan.entity.LoanReceipt;
import com.vasantham.finance.loan.enums.CollectionType;
import com.vasantham.finance.loan.repository.LoanDefaultChargeRepository;
import com.vasantham.finance.loan.repository.LoanReceiptRepository;
import com.vasantham.finance.loan.repository.LoanRepository;
import com.vasantham.finance.loan.strategy.InterestStrategy;
import com.vasantham.finance.loan.validator.LoanValidator;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Finds a loan and works out what it owes. Previews, saves and reports all use this one class,
 * so they always show the same figures.
 */
@Service
public class LoanBalanceService {

    private record Period(LocalDate start, BigDecimal interest) {
    }

    private final LoanRepository loans;
    private final LoanReceiptRepository receipts;
    private final LoanDefaultChargeRepository defaultCharges;
    private final LoanValidator validator;
    private final Map<CollectionType, InterestStrategy> strategies;

    public LoanBalanceService(LoanRepository loans, LoanReceiptRepository receipts,
                              LoanDefaultChargeRepository defaultCharges, LoanValidator validator,
                              List<InterestStrategy> strategies) {
        this.loans = loans;
        this.receipts = receipts;
        this.defaultCharges = defaultCharges;
        this.validator = validator;
        this.strategies = strategies.stream().collect(Collectors.toMap(InterestStrategy::type, Function.identity()));
    }

    public Loan find(Long loanId) {
        return loans.findById(loanId).orElseThrow(() -> notFound(loanId));
    }

    /** For saves: see {@link LoanRepository#findForChange}. */
    public Loan findForChange(Long loanId) {
        return loans.findForChange(loanId).orElseThrow(() -> notFound(loanId));
    }

    public void requireExists(Long loanId) {
        if (!loans.existsById(loanId)) {
            throw notFound(loanId);
        }
    }

    public BigDecimal firstInterest(CollectionType type, BigDecimal amount, BigDecimal monthlyRate) {
        return strategies.get(type).interestFor(amount, monthlyRate);
    }

    /** What is owed on the date of a new entry. Checks the loan and the date before reading its receipts. */
    public LoanPosition positionForEntry(Loan loan, LocalDate date) {
        validator.validateEntry(loan, date);
        LoanPosition position = positions(List.of(loan), date).get(loan.getId());
        validator.requireNotBeforeLastReceipt(position, date);
        return position;
    }

    /** Positions by loan id. Always two queries, however many loans are given. */
    public Map<Long, LoanPosition> positions(List<Loan> forLoans, LocalDate asOf) {
        if (forLoans.isEmpty()) {
            return Map.of();
        }
        List<Long> ids = forLoans.stream().map(Loan::getId).toList();
        Map<Long, List<LoanReceipt>> receiptsByLoan = receipts.findLive(ids).stream()
                .collect(Collectors.groupingBy(LoanReceipt::getLoanId));
        Map<Long, List<LoanDefaultCharge>> chargesByLoan = defaultCharges.findByLoanIdIn(ids).stream()
                .collect(Collectors.groupingBy(LoanDefaultCharge::getLoanId));
        return forLoans.stream().collect(Collectors.toMap(Loan::getId, loan -> calculate(loan,
                receiptsByLoan.getOrDefault(loan.getId(), List.of()),
                chargesByLoan.getOrDefault(loan.getId(), List.of()), asOf)));
    }

    /** No database access. Receipts must be oldest first. */
    LoanPosition calculate(Loan loan, List<LoanReceipt> allReceipts, List<LoanDefaultCharge> charges, LocalDate asOf) {
        InterestStrategy strategy = strategies.get(loan.getCollectionType());
        List<LoanReceipt> received = allReceipts.stream().filter(r -> !r.getReceiptDate().isAfter(asOf)).toList();

        List<Period> periods = new ArrayList<>();
        int next = 1;
        LocalDate start = strategy.periodStart(loan.getLoanDate(), next);
        while (!start.isAfter(asOf)) {
            periods.add(new Period(start, strategy.interestFor(principalBefore(loan, received, start),
                    loan.getMonthlyRate())));
            start = strategy.periodStart(loan.getLoanDate(), ++next);
        }
        BigDecimal pending = sum(periods.stream().map(Period::interest))
                .subtract(sum(received.stream().map(LoanReceipt::getInterestPaid))).max(BigDecimal.ZERO);

        // Payments clear the oldest period first, so count back from the newest to find the oldest unpaid one.
        long pendingDays = 0;
        BigDecimal unpaid = pending;
        for (int i = periods.size() - 1; i >= 0 && unpaid.signum() > 0; i--) {
            pendingDays = ChronoUnit.DAYS.between(periods.get(i).start(), asOf);
            unpaid = unpaid.subtract(periods.get(i).interest());
        }

        BigDecimal currentInterest = periods.isEmpty()
                ? strategy.interestFor(loan.getPrincipalAmount(), loan.getMonthlyRate())
                : periods.getLast().interest();
        BigDecimal defaultDue = sum(charges.stream().filter(c -> !c.getChargeDate().isAfter(asOf))
                .map(LoanDefaultCharge::getAmount))
                .subtract(sum(received.stream().map(LoanReceipt::getDefaultPaid))).max(BigDecimal.ZERO);

        return new LoanPosition(
                loan.getPrincipalAmount().subtract(sum(received.stream().map(LoanReceipt::getPrincipalPaid))),
                pending, defaultDue, pendingDays, start,
                currentInterest.subtract(pending.min(currentInterest)),
                allReceipts.isEmpty() ? null : allReceipts.getLast().getReceiptDate());
    }

    /** Principal left when a period starts. A repayment on that same day does not reduce that period. */
    private static BigDecimal principalBefore(Loan loan, List<LoanReceipt> received, LocalDate date) {
        return loan.getPrincipalAmount().subtract(sum(received.stream()
                .filter(r -> r.getReceiptDate().isBefore(date)).map(LoanReceipt::getPrincipalPaid)));
    }

    private static BigDecimal sum(Stream<BigDecimal> values) {
        return values.reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static NotFoundException notFound(Long loanId) {
        return new NotFoundException("Loan " + loanId + " not found");
    }
}
