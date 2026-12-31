package com.vasantham.finance.accounting.service;

import com.vasantham.finance.accounting.dto.BalanceSheet;
import com.vasantham.finance.accounting.dto.Book;
import com.vasantham.finance.accounting.dto.BookTotals;
import com.vasantham.finance.accounting.dto.CashMovement;
import com.vasantham.finance.accounting.dto.CashPosition;
import com.vasantham.finance.accounting.dto.GroupTotal;
import com.vasantham.finance.accounting.dto.LedgerNet;
import com.vasantham.finance.accounting.dto.MonthMovement;
import com.vasantham.finance.accounting.dto.MonthlyReport;
import com.vasantham.finance.accounting.dto.ProfitLoss;
import com.vasantham.finance.accounting.dto.TrialBalance;
import com.vasantham.finance.accounting.dto.VoucherDetail;
import com.vasantham.finance.accounting.dto.VoucherLineResponse;
import com.vasantham.finance.accounting.dto.VoucherSummary;
import com.vasantham.finance.accounting.entity.AccountGroup;
import com.vasantham.finance.accounting.enums.AccountSide;
import com.vasantham.finance.accounting.enums.BookType;
import com.vasantham.finance.accounting.repository.AccountingReportRepository;
import com.vasantham.finance.accounting.repository.LedgerRepository;
import com.vasantham.finance.accounting.repository.VoucherViewRepository;
import com.vasantham.finance.common.BranchResolver;
import com.vasantham.finance.common.dto.PageResponse;
import com.vasantham.finance.common.error.Exception.BusinessException;
import com.vasantham.finance.common.error.Exception.NotFoundException;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** The accounting reports and books. */
@Service
@Transactional(readOnly = true)
public class AccountingReportService {

    private static final int MAX_DAYS = 366;
    private static final int MAX_MONTHS = 24;

    private final AccountingReportRepository reports;
    private final VoucherViewRepository vouchers;
    private final LedgerRepository ledgers;
    private final LedgerService ledgerService;
    private final FinancialYearService years;
    private final BranchResolver branches;
    private final Clock clock;

    public AccountingReportService(AccountingReportRepository reports, VoucherViewRepository vouchers,
                                   LedgerRepository ledgers, LedgerService ledgerService, FinancialYearService years,
                                   BranchResolver branches, Clock clock) {
        this.reports = reports;
        this.vouchers = vouchers;
        this.ledgers = ledgers;
        this.ledgerService = ledgerService;
        this.years = years;
        this.branches = branches;
        this.clock = clock;
    }

    public TrialBalance trialBalance(LocalDate asOnOrNull, boolean includeClosing, Long branchId) {
        LocalDate asOn = orToday(asOnOrNull);
        List<TrialBalance.Row> rows = reports.balances(branches.resolve(branchId), years.startOf(asOn), asOn,
                        includeClosing).stream()
                .filter(l -> l.net().signum() != 0)
                .map(l -> new TrialBalance.Row(l.ledgerId(), l.ledgerName(), l.groupName(),
                        l.net().max(BigDecimal.ZERO), l.net().negate().max(BigDecimal.ZERO)))
                .toList();
        return new TrialBalance(asOn, rows, total(rows, TrialBalance.Row::debit),
                total(rows, TrialBalance.Row::credit));
    }

    public BalanceSheet balanceSheet(LocalDate asOnOrNull, Long branchId) {
        LocalDate asOn = orToday(asOnOrNull);
        List<LedgerNet> all = reports.balances(branches.resolve(branchId), years.startOf(asOn), asOn, true);
        List<GroupTotal> liabilities = groups(all, AccountSide.LIABILITY);
        List<GroupTotal> assets = groups(all, AccountSide.ASSET);
        List<LedgerNet> results = all.stream()
                .filter(l -> l.side() == AccountSide.INCOME || l.side() == AccountSide.EXPENSE).toList();
        BigDecimal thisYear = total(results, LedgerNet::yearNet).negate();
        BigDecimal earlier = total(results, LedgerNet::net).negate().subtract(thisYear);
        return new BalanceSheet(asOn, liabilities, assets, thisYear, earlier,
                total(liabilities, GroupTotal::amount)
                        .add(thisYear.max(BigDecimal.ZERO)).add(earlier.max(BigDecimal.ZERO)),
                total(assets, GroupTotal::amount)
                        .subtract(thisYear.min(BigDecimal.ZERO)).subtract(earlier.min(BigDecimal.ZERO)));
    }

    public ProfitLoss profitLoss(LocalDate fromOrNull, LocalDate toOrNull, Long branchId) {
        Period period = period(fromOrNull, toOrNull);
        List<LedgerNet> all = reports.incomeAndExpense(branches.resolve(branchId), period.from(), period.to());
        List<GroupTotal> income = groups(all, AccountSide.INCOME);
        List<GroupTotal> expenses = groups(all, AccountSide.EXPENSE);
        BigDecimal totalIncome = total(income, GroupTotal::amount);
        BigDecimal totalExpenses = total(expenses, GroupTotal::amount);
        return new ProfitLoss(period.from(), period.to(), income, expenses, totalIncome, totalExpenses,
                totalIncome.subtract(totalExpenses));
    }

    public PageResponse<VoucherDetail> dayBook(LocalDate fromOrNull, LocalDate toOrNull, Long branchId,
                                               Pageable page) {
        Period period = period(fromOrNull, toOrNull);
        PageResponse<VoucherSummary> found = vouchers.dayBook(branches.resolve(branchId), period.from(), period.to(),
                page);
        Map<Long, List<VoucherLineResponse>> lines = vouchers.lines(
                found.content().stream().map(VoucherSummary::id).toList());
        return new PageResponse<>(found.content().stream()
                .map(v -> new VoucherDetail(v, lines.getOrDefault(v.id(), List.of()))).toList(),
                found.page(), found.size(), found.totalElements());
    }

    public Book book(BookType type, Long ledgerId, LocalDate fromOrNull, LocalDate toOrNull, Long branchId,
                     Pageable page) {
        Period period = period(fromOrNull, toOrNull);
        long branch = branches.resolve(branchId);
        List<Long> ids = ledgerIds(type, ledgerId);
        if (ids.isEmpty()) {
            throw new NotFoundException("There is no " + type.name().toLowerCase(Locale.ROOT) + " account yet");
        }
        BookTotals totals = reports.totals(branch, ids, period.from(), period.to());
        return new Book(period.from(), period.to(), totals.opening(), totals.debit(), totals.credit(),
                totals.closing(), reports.entries(branch, ids, type == BookType.ALL, period.from(), period.to(),
                totals.opening(), page));
    }

    /** Without dates, today: opening is yesterday's closing. */
    public CashPosition cashPosition(LocalDate fromOrNull, LocalDate toOrNull, Long branchId) {
        LocalDate to = orToday(toOrNull);
        Period period = period(fromOrNull == null ? to : fromOrNull, to);
        if (ChronoUnit.DAYS.between(period.from(), period.to()) >= MAX_DAYS) {
            throw BusinessException.invalid("Choose at most " + MAX_DAYS + " days");
        }
        long branch = branches.resolve(branchId);
        List<CashPosition.Account> accounts = reports.cashAccounts(branch, period.from(), period.to());
        List<CashPosition.Account> cash = accounts.stream().filter(a -> !a.bank()).toList();
        List<CashPosition.Account> bank = accounts.stream().filter(CashPosition.Account::bank).toList();
        return new CashPosition(period.from(), period.to(),
                total(accounts, CashPosition.Account::opening), total(accounts, CashPosition.Account::operated),
                total(accounts, CashPosition.Account::closing), total(cash, CashPosition.Account::closing),
                total(bank, CashPosition.Account::closing), accounts,
                days(branch, period, total(cash, CashPosition.Account::opening),
                        total(bank, CashPosition.Account::opening)));
    }

    /** Without months, this financial year up to now. */
    public MonthlyReport monthly(YearMonth fromOrNull, YearMonth toOrNull, Long branchId) {
        YearMonth to = toOrNull == null ? YearMonth.now(clock) : toOrNull;
        YearMonth from = fromOrNull == null ? YearMonth.from(years.startOf(to.atDay(1))) : fromOrNull;
        requireOrder(!from.isAfter(to));
        if (ChronoUnit.MONTHS.between(from, to) >= MAX_MONTHS) {
            throw BusinessException.invalid("Choose at most " + MAX_MONTHS + " months");
        }
        long branch = branches.resolve(branchId);
        Map<YearMonth, MonthMovement> byMonth = reports.monthMovements(branch, from.atDay(1), to.atEndOfMonth())
                .stream().collect(Collectors.toMap(m -> YearMonth.from(m.month()), Function.identity()));
        BigDecimal balance = total(reports.cashAccounts(branch, from.atDay(1), from.atDay(1)),
                CashPosition.Account::opening);

        List<MonthlyReport.Month> months = new ArrayList<>();
        BigDecimal zero = BigDecimal.ZERO;
        for (YearMonth month = from; !month.isAfter(to); month = month.plusMonths(1)) {
            MonthMovement m = byMonth.getOrDefault(month,
                    new MonthMovement(month.atDay(1), zero, zero, zero, zero, zero, zero, zero));
            balance = balance.add(m.cashMovement());
            months.add(new MonthlyReport.Month(month, m.loansGiven(), m.principalCollected(), m.interest(),
                    m.defaultIncome(), m.otherIncome(), m.expenses(), balance));
        }
        return new MonthlyReport(months);
    }

    private List<CashPosition.Day> days(long branch, Period period, BigDecimal openingCash, BigDecimal openingBank) {
        Map<LocalDate, CashMovement> byDate = reports.cashMovements(branch, period.from(), period.to()).stream()
                .collect(Collectors.toMap(CashMovement::date, Function.identity()));
        List<CashPosition.Day> days = new ArrayList<>();
        BigDecimal cash = openingCash;
        BigDecimal bank = openingBank;
        for (LocalDate date = period.from(); !date.isAfter(period.to()); date = date.plusDays(1)) {
            CashMovement movement = byDate.get(date);
            if (movement != null) {
                cash = cash.add(movement.cash());
                bank = bank.add(movement.bank());
            }
            days.add(new CashPosition.Day(date, cash, bank, cash.add(bank)));
        }
        return days;
    }

    /** BANK takes an optional account; LEDGER needs one. */
    private List<Long> ledgerIds(BookType type, Long ledgerId) {
        return switch (type) {
            case LEDGER -> {
                if (ledgerId == null) {
                    throw BusinessException.invalid("Choose a ledger");
                }
                yield List.of(ledgerService.get(ledgerId).id());
            }
            case CASH -> inGroup(AccountGroup.CASH, ledgerId);
            case BANK -> inGroup(AccountGroup.BANK, ledgerId);
            case ALL -> ledgers.findIdsInGroups(List.of(AccountGroup.CASH, AccountGroup.BANK));
        };
    }

    private List<Long> inGroup(String group, Long ledgerId) {
        List<Long> ids = ledgers.findIdsInGroups(List.of(group));
        if (ledgerId == null) {
            return ids;
        }
        if (!ids.contains(ledgerId)) {
            throw BusinessException.invalid("Ledger " + ledgerId + " is not in " + group);
        }
        return List.of(ledgerId);
    }

    /** The groups of one side with positive amounts: liabilities and income are credit balances. */
    private static List<GroupTotal> groups(List<LedgerNet> all, AccountSide side) {
        boolean credit = side == AccountSide.LIABILITY || side == AccountSide.INCOME;
        Map<Long, List<LedgerNet>> byGroup = all.stream()
                .filter(l -> l.side() == side && l.net().signum() != 0)
                .collect(Collectors.groupingBy(LedgerNet::groupId, LinkedHashMap::new, Collectors.toList()));
        return byGroup.values().stream().map(group -> {
            List<GroupTotal.Line> lines = group.stream()
                    .map(l -> new GroupTotal.Line(l.ledgerId(), l.ledgerName(), credit ? l.net().negate() : l.net()))
                    .toList();
            return new GroupTotal(group.getFirst().groupId(), group.getFirst().groupName(),
                    total(lines, GroupTotal.Line::amount), lines);
        }).toList();
    }

    private static <T> BigDecimal total(Collection<T> rows, Function<T, BigDecimal> part) {
        return rows.stream().map(part).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private LocalDate orToday(LocalDate date) {
        return date == null ? LocalDate.now(clock) : date;
    }

    /** Without dates, this financial year up to today. */
    private Period period(LocalDate fromOrNull, LocalDate toOrNull) {
        LocalDate to = orToday(toOrNull);
        LocalDate from = fromOrNull == null ? years.startOf(to) : fromOrNull;
        requireOrder(!from.isAfter(to));
        return new Period(from, to);
    }

    private static void requireOrder(boolean inOrder) {
        if (!inOrder) {
            throw BusinessException.invalid("The from date must be before the to date");
        }
    }

    private record Period(LocalDate from, LocalDate to) {
    }
}
