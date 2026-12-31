package com.vasantham.finance.accounting.service;

import com.vasantham.finance.accounting.dto.ClosingRow;
import com.vasantham.finance.accounting.dto.FinancialYearResponse;
import com.vasantham.finance.accounting.dto.VoucherCommand;
import com.vasantham.finance.accounting.dto.VoucherResult;
import com.vasantham.finance.accounting.dto.YearClosing;
import com.vasantham.finance.accounting.entity.FinancialYear;
import com.vasantham.finance.accounting.enums.AccountSide;
import com.vasantham.finance.accounting.enums.VoucherSource;
import com.vasantham.finance.accounting.enums.VoucherStatus;
import com.vasantham.finance.accounting.enums.VoucherType;
import com.vasantham.finance.accounting.repository.BranchRepository;
import com.vasantham.finance.accounting.repository.FinancialYearRepository;
import com.vasantham.finance.accounting.repository.VoucherRepository;
import com.vasantham.finance.accounting.repository.YearClosingRepository;
import com.vasantham.finance.common.audit.AuditLog;
import com.vasantham.finance.common.error.Exception.BusinessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Year-end closing. One voucher per branch, dated the last day of the year, brings income and expense to zero and
 * moves the profit to the owner's capital, together with the owner's drawings. Other balances carry on by themselves.
 */
@Service
@Transactional(readOnly = true)
public class YearClosingService {

    private static final String CAPITAL = "CAPITAL";

    private final FinancialYearService years;
    private final FinancialYearRepository yearRepository;
    private final YearClosingRepository closings;
    private final VoucherRepository voucherRepository;
    private final VoucherService vouchers;
    private final LedgerService ledgers;
    private final BranchRepository branches;
    private final AuditLog auditLog;
    private final Clock clock;

    public YearClosingService(FinancialYearService years, FinancialYearRepository yearRepository,
                              YearClosingRepository closings, VoucherRepository voucherRepository,
                              VoucherService vouchers, LedgerService ledgers, BranchRepository branches,
                              AuditLog auditLog, Clock clock) {
        this.years = years;
        this.yearRepository = yearRepository;
        this.closings = closings;
        this.voucherRepository = voucherRepository;
        this.vouchers = vouchers;
        this.ledgers = ledgers;
        this.branches = branches;
        this.auditLog = auditLog;
        this.clock = clock;
    }

    public YearClosing preview(Long yearId) {
        return plan(years.find(yearId));
    }

    @Transactional
    public YearClosing close(Long yearId) {
        branches.lockAll();   // first, so no voucher can slip into the year after it is read
        FinancialYear year = years.find(yearId);
        YearClosing plan = plan(year);
        if (!plan.problems().isEmpty()) {
            throw BusinessException.conflict(String.join(". ", plan.problems()));
        }
        List<YearClosing.BranchVoucher> posted = plan.vouchers().stream().map(v -> post(year, v)).toList();
        year.close();
        yearRepository.saveAndFlush(year);
        auditLog.record("financial_year", yearId, "CLOSED", null,
                Map.of("code", year.getCode(), "profit", plan.profit(), "drawings", plan.drawings()));
        return new YearClosing(FinancialYearResponse.from(year), plan.income(), plan.expenses(), plan.profit(),
                plan.drawings(), posted, List.of());
    }

    @Transactional
    public FinancialYearResponse reopen(Long yearId, String reason) {
        branches.lockAll();
        FinancialYear year = years.find(yearId);
        if (!year.isClosed()) {
            throw BusinessException.conflict("Financial year " + year.getCode() + " is not closed");
        }
        if (yearRepository.findLastClosedDate().filter(last -> last.isAfter(year.getEndDate())).isPresent()) {
            throw BusinessException.conflict("A later financial year is closed. Reopen that one first");
        }
        year.reopen();
        yearRepository.saveAndFlush(year);
        voucherRepository.findByFyIdAndTypeAndStatus(yearId, VoucherType.CLOSING, VoucherStatus.POSTED)
                .forEach(voucher -> vouchers.cancelClosing(voucher, reason));
        auditLog.record("financial_year", yearId, "REOPENED", null,
                Map.of("code", year.getCode(), "reason", reason.trim()));
        return FinancialYearResponse.from(year);
    }

    private YearClosing.BranchVoucher post(FinancialYear year, YearClosing.BranchVoucher voucher) {
        VoucherResult result = vouchers.post(new VoucherCommand(voucher.branchId(), VoucherType.CLOSING,
                year.getEndDate(), "Closing entry for " + year.getCode(), VoucherSource.SYSTEM, null, null,
                voucher.lines().stream()
                        .map(l -> new VoucherCommand.Line(l.ledgerId(), l.debit(), l.credit())).toList()));
        return new YearClosing.BranchVoucher(voucher.branchId(), result.id(), voucher.lines());
    }

    private YearClosing plan(FinancialYear year) {
        List<ClosingRow> rows = year.isClosed() ? List.of() : closings.toClose(year.getStartDate(), year.getEndDate());
        BigDecimal income = net(rows, r -> r.side() == AccountSide.INCOME).negate();
        BigDecimal expenses = net(rows, r -> r.side() == AccountSide.EXPENSE);
        BigDecimal drawings = net(rows, YearClosingService::isDrawings);
        List<YearClosing.BranchVoucher> planned = rows.stream()
                .collect(Collectors.groupingBy(ClosingRow::branchId, LinkedHashMap::new, Collectors.toList()))
                .entrySet().stream()
                .map(e -> new YearClosing.BranchVoucher(e.getKey(), null, lines(e.getValue())))
                .toList();
        return new YearClosing(FinancialYearResponse.from(year), income, expenses, income.subtract(expenses),
                drawings, planned, problems(year, rows));
    }

    private List<String> problems(FinancialYear year, List<ClosingRow> rows) {
        List<String> problems = new ArrayList<>();
        if (year.isClosed()) {
            problems.add("Financial year " + year.getCode() + " is already closed");
        }
        if (!LocalDate.now(clock).isAfter(year.getEndDate())) {
            problems.add("Financial year " + year.getCode() + " can be closed only after " + year.getEndDate());
        }
        List<String> earlier = yearRepository.findOpenYearsBefore(year.getStartDate());
        if (!earlier.isEmpty()) {
            problems.add("Close the earlier years first: " + String.join(", ", earlier));
        }
        rows.stream().filter(r -> !r.active()).map(ClosingRow::ledgerName).distinct()
                .forEach(name -> problems.add(name + " is inactive. Make it active first"));
        return problems;
    }

    /** Each ledger on its opposite side, then the profit and the drawings on capital. */
    private List<YearClosing.Line> lines(List<ClosingRow> rows) {
        Long capitalId = ledgers.systemLedgerId(CAPITAL);
        String capital = ledgers.get(capitalId).name();
        List<YearClosing.Line> lines = new ArrayList<>();
        rows.forEach(r -> lines.add(line(r.ledgerId(), r.ledgerName(), r.net().negate())));
        for (BigDecimal net : List.of(net(rows, r -> !isDrawings(r)), net(rows, YearClosingService::isDrawings))) {
            if (net.signum() != 0) {
                lines.add(line(capitalId, capital, net));
            }
        }
        return lines;
    }

    /** Positive = debit, negative = credit. */
    private static YearClosing.Line line(Long ledgerId, String name, BigDecimal net) {
        return new YearClosing.Line(ledgerId, name, net.max(BigDecimal.ZERO), net.negate().max(BigDecimal.ZERO));
    }

    private static boolean isDrawings(ClosingRow row) {
        return row.side() == AccountSide.LIABILITY;
    }

    private static BigDecimal net(List<ClosingRow> rows, Predicate<ClosingRow> which) {
        return rows.stream().filter(which).map(ClosingRow::net).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
