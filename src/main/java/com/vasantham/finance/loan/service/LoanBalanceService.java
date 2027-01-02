package com.vasantham.finance.loan.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;

import com.vasantham.finance.common.error.Exception.NotFoundException;
import com.vasantham.finance.loan.dto.LoanPosition;
import com.vasantham.finance.loan.dto.MonthDue;
import com.vasantham.finance.loan.entity.Loan;
import com.vasantham.finance.loan.entity.LoanDefaultCharge;
import com.vasantham.finance.loan.entity.LoanInterestDateChange;
import com.vasantham.finance.loan.entity.LoanReceipt;
import com.vasantham.finance.loan.enums.CollectionType;
import com.vasantham.finance.loan.repository.LoanDefaultChargeRepository;
import com.vasantham.finance.loan.repository.LoanInterestDateChangeRepository;
import com.vasantham.finance.loan.repository.LoanReceiptRepository;
import com.vasantham.finance.loan.repository.LoanRepository;
import com.vasantham.finance.loan.strategy.InterestStrategy;
import com.vasantham.finance.loan.validator.LoanValidator;

/**
 * Finds a loan and works out what it owes. Previews, saves and reports all use this one class,
 * so they always show the same figures.
 */
@Service
public class LoanBalanceService {

    /** What happened on a loan, oldest first. */
    private record History(List<LoanReceipt> receipts, List<LoanDefaultCharge> charges,
                           List<LoanInterestDateChange> dateChanges) {
    }

    private record Period(LocalDate start, BigDecimal interest) {
    }

    /** One date interest is due. fixedInterest is null for a normal month, or the amount for the days of a date change. */
    private record InterestDate(LocalDate date, BigDecimal fixedInterest) {
    }

    private final LoanRepository loanRepository;
    private final LoanReceiptRepository loanReceiptRepository;
    private final LoanDefaultChargeRepository loanDefaultChargeRepository;
    private final LoanInterestDateChangeRepository loanInterestDateChangeRepository;
    private final LoanValidator loanValidator;
    private final Map<CollectionType, InterestStrategy> strategies;

    public LoanBalanceService(LoanRepository loanRepository, LoanReceiptRepository loanReceiptRepository,
                              LoanDefaultChargeRepository loanDefaultChargeRepository,
                              LoanInterestDateChangeRepository loanInterestDateChangeRepository,
                              LoanValidator loanValidator,
                              List<InterestStrategy> strategies) {
        this.loanRepository = loanRepository;
        this.loanReceiptRepository = loanReceiptRepository;
        this.loanDefaultChargeRepository = loanDefaultChargeRepository;
        this.loanInterestDateChangeRepository = loanInterestDateChangeRepository;
        this.loanValidator = loanValidator;
        this.strategies = strategies.stream().collect(Collectors.toMap(InterestStrategy::type, Function.identity()));
    }

    public Loan find(Long loanId) {
        return loanRepository.findById(loanId).orElseThrow(() -> notFound(loanId));
    }

    /** For saves: see {@link LoanRepository#findForChange}. */
    public Loan findForChange(Long loanId) {
        return loanRepository.getLoanById(loanId).orElseThrow(() -> notFound(loanId));
    }

    public void requireExists(Long loanId) {
        if (!loanRepository.existsById(loanId)) {
            throw notFound(loanId);
        }
    }

    public BigDecimal firstInterest(CollectionType type, BigDecimal amount, BigDecimal monthlyRate) {
        return strategies.get(type).interestFor(amount, monthlyRate);
    }

    /** What is owed on the date of a new entry. Checks the loan and the date before reading its receipts. */
    public LoanPosition positionForEntry(Loan loan, LocalDate date) {
        loanValidator.validateEntry(loan, date);
        LoanPosition position = positions(List.of(loan), date).get(loan.getId());
        loanValidator.requireNotBeforeLastReceipt(position, date);
        return position;
    }

    /** Positions by loan id. Always three queries, however many loans are given. */
    public Map<Long, LoanPosition> positions(List<Loan> forLoans, LocalDate asOf) {
        return withHistory(forLoans, (loan, h) -> calculate(loan, h.receipts(), h.charges(), h.dateChanges(), asOf));
    }

    /** What each loan has to pay in a month, by loan id. Payments already made count, also those made early. */
    public Map<Long, MonthDue> monthDues(List<Loan> forLoans, YearMonth month) {
        return withHistory(forLoans, (loan, h) -> monthDue(loan, h.receipts(), h.charges(), h.dateChanges(), month));
    }

    private <T> Map<Long, T> withHistory(List<Loan> forLoans, BiFunction<Loan, History, T> calculation) {
        if (forLoans.isEmpty()) {
            return Map.of();
        }
        List<Long> ids = forLoans.stream().map(Loan::getId).toList();
        Map<Long, List<LoanReceipt>> receiptsByLoan = loanReceiptRepository.findLive(ids).stream()
                .collect(Collectors.groupingBy(LoanReceipt::getLoanId));
        Map<Long, List<LoanDefaultCharge>> chargesByLoan = loanDefaultChargeRepository.findByLoanIdIn(ids).stream()
                .collect(Collectors.groupingBy(LoanDefaultCharge::getLoanId));
        Map<Long, List<LoanInterestDateChange>> dateChangesByLoan = loanInterestDateChangeRepository
                .findByLoanIdInOrderByOldDate(ids).stream()
                .collect(Collectors.groupingBy(LoanInterestDateChange::getLoanId));
        return forLoans.stream().collect(Collectors.toMap(Loan::getId, loan -> calculation.apply(loan, new History(
                receiptsByLoan.getOrDefault(loan.getId(), List.of()),
                chargesByLoan.getOrDefault(loan.getId(), List.of()),
                dateChangesByLoan.getOrDefault(loan.getId(), List.of())))));
    }

    /** Interest dates after the loan date, up to and including the first one after "until". */
    List<LocalDate> interestDates(Loan loan, List<LoanInterestDateChange> dateChanges, LocalDate until) {
        return schedule(loan, dateChanges, until).stream().map(InterestDate::date).toList();
    }

    LocalDate monthAfter(Loan loan, LocalDate date) {
        return strategies.get(loan.getCollectionType()).periodStart(date, 1);
    }

    /** Months are counted from the loan date, and after a date change from the new date. Changes: oldest first. */
    private List<InterestDate> schedule(Loan loan, List<LoanInterestDateChange> dateChanges, LocalDate until) {
        InterestStrategy strategy = strategies.get(loan.getCollectionType());
        List<InterestDate> dates = new ArrayList<>();
        LocalDate countFrom = loan.getLoanDate();
        int month = 1;
        int change = 0;
        LocalDate date;
        do {
            date = strategy.periodStart(countFrom, month++);
            if (change < dateChanges.size() && dateChanges.get(change).getOldDate().equals(date)) {
                LoanInterestDateChange moved = dateChanges.get(change++);
                dates.add(new InterestDate(date, moved.getExtraInterest()));
                countFrom = moved.getNewDate();
                month = 0;
            } else {
                dates.add(new InterestDate(date, null));
            }
        } while (!date.isAfter(until));
        return dates;
    }

    /** No database access. Payments clear the oldest month first, so what is unpaid belongs to this month first. */
    MonthDue monthDue(Loan loan, List<LoanReceipt> receipts, List<LoanDefaultCharge> charges,
                      List<LoanInterestDateChange> dateChanges, YearMonth month) {
        LoanPosition atEnd = calculate(loan, receipts, charges, dateChanges, month.atEndOfMonth());
        List<Period> inMonth = periods(loan, receipts, schedule(loan, dateChanges, month.atEndOfMonth())).stream()
                .filter(p -> !p.start().isBefore(month.atDay(1))).toList();
        BigDecimal interest = sum(inMonth.stream().map(Period::interest));
        BigDecimal unpaid = atEnd.interest().min(interest);
        return new MonthDue(inMonth.isEmpty() ? null : inMonth.getFirst().start(), interest,
                interest.subtract(unpaid), atEnd.interest().subtract(unpaid), atEnd.defaultAmount());
    }

    /** The months that have started: every date except the last, which is still to come. */
    private List<Period> periods(Loan loan, List<LoanReceipt> receipts, List<InterestDate> dates) {
        InterestStrategy strategy = strategies.get(loan.getCollectionType());
        return dates.subList(0, dates.size() - 1).stream()
                .map(d -> new Period(d.date(), d.fixedInterest() != null ? d.fixedInterest()
                        : strategy.interestFor(principalBefore(loan, receipts, d.date()), loan.getMonthlyRate())))
                .toList();
    }

    /** No database access. Receipts and date changes must be oldest first. */
    LoanPosition calculate(Loan loan, List<LoanReceipt> allReceipts, List<LoanDefaultCharge> charges,
                           List<LoanInterestDateChange> dateChanges, LocalDate asOf) {
        InterestStrategy strategy = strategies.get(loan.getCollectionType());
        List<LoanReceipt> received = allReceipts.stream().filter(r -> !r.getReceiptDate().isAfter(asOf)).toList();

        List<InterestDate> dates = schedule(loan, dateChanges, asOf);
        LocalDate nextDate = dates.getLast().date();
        List<Period> periods = periods(loan, received, dates);
        BigDecimal unpaidOrAhead = sum(periods.stream().map(Period::interest))
                .subtract(sum(received.stream().map(LoanReceipt::getInterestPaid)));
        BigDecimal pending = unpaidOrAhead.max(BigDecimal.ZERO);
        BigDecimal inAdvance = unpaidOrAhead.negate().max(BigDecimal.ZERO);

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
        // A refund already given for the running period cannot be given again. It does not make interest due again.
        LocalDate currentStart = periods.isEmpty() ? loan.getLoanDate() : periods.getLast().start();
        BigDecimal refunded = sum(received.stream().filter(r -> !r.getReceiptDate().isBefore(currentStart))
                .map(LoanReceipt::getInterestRefund));
        BigDecimal defaultDue = sum(charges.stream().filter(c -> !c.getChargeDate().isAfter(asOf))
                .map(LoanDefaultCharge::getAmount))
                .subtract(sum(received.stream().map(LoanReceipt::getDefaultPaid))).max(BigDecimal.ZERO);

        BigDecimal principal = loan.getPrincipalAmount()
                .subtract(sum(received.stream().map(LoanReceipt::getPrincipalPaid)));
        return new LoanPosition(principal, pending, defaultDue, pendingDays, nextDate,
                currentInterest.subtract(pending.min(currentInterest)).subtract(refunded).max(BigDecimal.ZERO),
                inAdvance, strategy.interestFor(principal, loan.getMonthlyRate()),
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
