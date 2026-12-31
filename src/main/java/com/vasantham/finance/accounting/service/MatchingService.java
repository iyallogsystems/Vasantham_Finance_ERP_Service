package com.vasantham.finance.accounting.service;

import com.vasantham.finance.accounting.dto.BankDatesRequest;
import com.vasantham.finance.accounting.dto.BankEntry;
import com.vasantham.finance.accounting.dto.LedgerResponse;
import com.vasantham.finance.accounting.dto.MatchRequest;
import com.vasantham.finance.accounting.dto.Matching;
import com.vasantham.finance.accounting.dto.SavedMatch;
import com.vasantham.finance.accounting.entity.AccountGroup;
import com.vasantham.finance.accounting.entity.DayClose;
import com.vasantham.finance.accounting.repository.BankMatchRepository;
import com.vasantham.finance.accounting.repository.DayCloseRepository;
import com.vasantham.finance.common.BranchResolver;
import com.vasantham.finance.common.audit.AuditLog;
import com.vasantham.finance.common.dto.PageResponse;
import com.vasantham.finance.common.error.Exception.BusinessException;
import com.vasantham.finance.common.security.CurrentUser;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Checks the books against the cash counted or the bank statement. It changes no balance. */
@Service
@Transactional(readOnly = true)
public class MatchingService {

    private final BankMatchRepository matches;
    private final DayCloseRepository dayCloses;
    private final LedgerService ledgers;
    private final BranchResolver branches;
    private final CurrentUser currentUser;
    private final AuditLog auditLog;
    private final Clock clock;

    public MatchingService(BankMatchRepository matches, DayCloseRepository dayCloses, LedgerService ledgers,
                           BranchResolver branches, CurrentUser currentUser, AuditLog auditLog, Clock clock) {
        this.matches = matches;
        this.dayCloses = dayCloses;
        this.ledgers = ledgers;
        this.branches = branches;
        this.currentUser = currentUser;
        this.auditLog = auditLog;
        this.clock = clock;
    }

    public Matching get(Long ledgerId, LocalDate dateOrNull) {
        LocalDate date = dateOrNull == null ? LocalDate.now(clock) : dateOrNull;
        LedgerResponse ledger = cashOrBank(ledgerId);
        Amounts amounts = amounts(ledger, date);
        List<BankEntry> entries = isBank(ledger)
                ? matches.entries(ledgerId, date.withDayOfMonth(1), date) : List.of();
        return new Matching(ledgerId, ledger.name(), date, amounts.book(), amounts.notOnStatement(), amounts.system(),
                entries, dayCloses.findByLedgerIdAndCloseDate(ledgerId, date).map(SavedMatch::from).orElse(null));
    }

    /** Saving the same account and day again replaces the earlier check. */
    @Transactional
    public SavedMatch save(MatchRequest request) {
        LedgerResponse ledger = cashOrBank(request.ledgerId());
        BigDecimal system = amounts(ledger, request.date()).system();
        String remarks = request.remarks() == null || request.remarks().isBlank() ? null : request.remarks().trim();
        if (request.countedAmount().compareTo(system) != 0 && remarks == null) {
            throw BusinessException.invalid("The system amount is " + system
                    + ". Enter a remark to explain the difference");
        }
        Long branchId = ledger.branchId() != null ? ledger.branchId() : branches.resolve(request.branchId());
        DayClose check = dayCloses.findByLedgerIdAndCloseDate(ledger.id(), request.date())
                .orElseGet(() -> new DayClose(branchId, ledger.id(), request.date()));
        check.record(system, request.countedAmount(), remarks, currentUser.requireId());
        dayCloses.saveAndFlush(check);
        auditLog.record("day_close", check.getId(), "SAVED", null, Map.of("ledgerId", ledger.id(),
                "date", request.date(), "systemAmount", system, "countedAmount", request.countedAmount()));
        return SavedMatch.from(check);
    }

    @Transactional
    public void setBankDates(BankDatesRequest request) {
        LedgerResponse ledger = cashOrBank(request.ledgerId());
        if (!isBank(ledger)) {
            throw BusinessException.invalid(ledger.name() + " is not a bank account");
        }
        Set<Long> lineIds = request.entries().stream().map(BankDatesRequest.Entry::lineId).collect(Collectors.toSet());
        if (lineIds.size() < request.entries().size()) {
            throw BusinessException.invalid("An entry is in the list twice");
        }
        Map<Long, LocalDate> voucherDates = matches.voucherDates(ledger.id(), lineIds);
        for (BankDatesRequest.Entry entry : request.entries()) {
            LocalDate voucherDate = voucherDates.get(entry.lineId());
            if (voucherDate == null) {
                throw BusinessException.conflict("Entry " + entry.lineId() + " is not a posted entry of "
                        + ledger.name() + ". Refresh and try again");
            }
            if (entry.bankDate() != null && entry.bankDate().isBefore(voucherDate)) {
                throw BusinessException.invalid("The bank date cannot be before the voucher date " + voucherDate);
            }
        }
        matches.setBankDates(request.entries());
        auditLog.record("ledger", ledger.id(), "BANK_DATES_SET", null, Map.of("entries", request.entries()));
    }

    public PageResponse<SavedMatch> history(Long ledgerId, Pageable page) {
        cashOrBank(ledgerId);
        // The order is fixed in the query, so any sort sent by the caller is dropped.
        return PageResponse.of(dayCloses.findHistory(ledgerId,
                PageRequest.of(page.getPageNumber(), page.getPageSize())), SavedMatch::from);
    }

    private Amounts amounts(LedgerResponse ledger, LocalDate date) {
        return new Amounts(matches.bookBalance(ledger.id(), date),
                isBank(ledger) ? matches.notOnStatement(ledger.id(), date) : BigDecimal.ZERO);
    }

    private LedgerResponse cashOrBank(Long ledgerId) {
        LedgerResponse ledger = ledgers.get(ledgerId);
        if (!ledger.cashBank()) {
            throw BusinessException.invalid(ledger.name() + " is not a cash or bank account");
        }
        return ledger;
    }

    private static boolean isBank(LedgerResponse ledger) {
        return ledger.groupName().equals(AccountGroup.BANK);
    }

    private record Amounts(BigDecimal book, BigDecimal notOnStatement) {

        BigDecimal system() {
            return book.subtract(notOnStatement);
        }
    }
}
