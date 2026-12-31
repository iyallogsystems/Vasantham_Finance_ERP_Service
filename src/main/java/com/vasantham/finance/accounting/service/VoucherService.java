package com.vasantham.finance.accounting.service;

import com.vasantham.finance.accounting.dto.VoucherCommand;
import com.vasantham.finance.accounting.dto.VoucherDetail;
import com.vasantham.finance.accounting.dto.VoucherFilter;
import com.vasantham.finance.accounting.dto.VoucherRequest;
import com.vasantham.finance.accounting.dto.VoucherResult;
import com.vasantham.finance.accounting.dto.VoucherSummary;
import com.vasantham.finance.accounting.entity.Voucher;
import com.vasantham.finance.accounting.entity.VoucherLine;
import com.vasantham.finance.accounting.enums.VoucherSource;
import com.vasantham.finance.accounting.enums.VoucherStatus;
import com.vasantham.finance.accounting.enums.VoucherType;
import com.vasantham.finance.accounting.repository.BalanceRepository;
import com.vasantham.finance.accounting.repository.BranchRepository;
import com.vasantham.finance.accounting.repository.VoucherLineRepository;
import com.vasantham.finance.accounting.repository.VoucherRepository;
import com.vasantham.finance.accounting.repository.VoucherSequenceRepository;
import com.vasantham.finance.accounting.repository.VoucherViewRepository;
import com.vasantham.finance.accounting.validator.VoucherValidator;
import com.vasantham.finance.common.BranchResolver;
import com.vasantham.finance.common.audit.AuditLog;
import com.vasantham.finance.common.dto.PageResponse;
import com.vasantham.finance.common.error.Exception.BusinessException;
import com.vasantham.finance.common.error.Exception.NotFoundException;
import com.vasantham.finance.common.security.CurrentUser;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

/** Posts and cancels vouchers. Nothing else writes the voucher and balance tables. */
@Service
@Transactional(readOnly = true)
public class VoucherService {

    private final VoucherRepository vouchers;
    private final VoucherLineRepository lines;
    private final VoucherViewRepository views;
    private final VoucherSequenceRepository sequences;
    private final BalanceRepository balances;
    private final BranchRepository branches;
    private final BranchResolver branchResolver;
    private final FinancialYearService years;
    private final VoucherValidator validator;
    private final CurrentUser currentUser;
    private final AuditLog auditLog;
    private final Clock clock;

    public VoucherService(VoucherRepository vouchers, VoucherLineRepository lines, VoucherViewRepository views,
                          VoucherSequenceRepository sequences, BalanceRepository balances, BranchRepository branches,
                          BranchResolver branchResolver, FinancialYearService years, VoucherValidator validator,
                          CurrentUser currentUser, AuditLog auditLog, Clock clock) {
        this.vouchers = vouchers;
        this.lines = lines;
        this.views = views;
        this.sequences = sequences;
        this.balances = balances;
        this.branches = branches;
        this.branchResolver = branchResolver;
        this.years = years;
        this.validator = validator;
        this.currentUser = currentUser;
        this.auditLog = auditLog;
        this.clock = clock;
    }

    /** A voucher typed in by staff. Sending the same request again returns the voucher already saved. */
    @Transactional
    public VoucherDetail create(VoucherRequest request) {
        if (request.type() == VoucherType.CLOSING) {
            throw BusinessException.invalid("Closing vouchers are made by closing the financial year");
        }
        VoucherCommand command = command(request);
        lockBranch(command.branchId());
        Optional<Voucher> saved = findByRequestId(command.requestId());
        if (saved.isPresent()) {
            requireSame(saved.get(), command);
            return get(saved.get().getId());
        }
        Voucher voucher = save(command);
        auditLog.record("voucher", voucher.getId(), "POSTED", null, Map.of("type", voucher.getType(),
                "voucherNo", voucher.getVoucherNo(), "date", voucher.getVoucherDate()));
        return get(voucher.getId());
    }

    /**
     * For the loan screens and the year-end closing. It joins the caller's transaction, so both are saved or neither.
     * A request id that was already used is refused: returning the old voucher would tie it to the wrong loan.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public VoucherResult post(VoucherCommand command) {
        lockBranch(command.branchId());
        requireNewRequest(command.requestId());
        Voucher voucher = save(command);
        return new VoucherResult(voucher.getId(), voucher.getType(), voucher.getVoucherNo());
    }

    /** Refuses a request id that was already used. Null is always fine. */
    public void requireNewRequest(String requestId) {
        if (findByRequestId(requestId).isPresent()) {
            throw BusinessException.conflict("This entry was already saved. Refresh to see it");
        }
    }

    @Transactional
    public VoucherDetail cancel(Long id, String reason) {
        Voucher voucher = vouchers.findById(id).orElseThrow(() -> notFound(id));
        if (voucher.getSource() == VoucherSource.LOAN_SCREEN) {
            throw BusinessException.conflict("This voucher was made by a loan screen and can be changed only from the loan");
        }
        if (voucher.getType() == VoucherType.CLOSING) {
            throw BusinessException.conflict("To cancel a closing voucher, reopen the financial year");
        }
        reverse(voucher, reason);
        return get(id);
    }

    /** For reopening a financial year. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void cancelClosing(Voucher voucher, String reason) {
        reverse(voucher, reason);
    }

    public PageResponse<VoucherSummary> search(VoucherFilter filter, Pageable page) {
        return views.search(branchResolver.resolve(filter.branchId()), filter, page);
    }

    public VoucherDetail get(Long id) {
        VoucherSummary voucher = views.find(id).orElseThrow(() -> notFound(id));
        return new VoucherDetail(voucher, views.lines(List.of(id)).getOrDefault(id, List.of()));
    }

    /** Only to show on the form. Someone else may save first and take this number. */
    public int nextNumber(VoucherType type, LocalDate date, Long branchId) {
        LocalDate day = date == null ? LocalDate.now(clock) : date;
        return sequences.last(branchResolver.resolve(branchId), day, type) + 1;
    }

    /** Current balance, debit positive. */
    public BigDecimal balance(Long ledgerId) {
        return balances.find(ledgerId).orElseThrow(() -> new NotFoundException("Ledger " + ledgerId + " was not found"));
    }

    /** The branch must be locked before this. */
    private Voucher save(VoucherCommand command) {
        validator.validate(command, LocalDate.now(clock));
        Long userId = currentUser.requireId();
        years.requireOpen(command.date());
        validator.validateLedgers(command, balances.lock(command.netByLedger().keySet()));

        Long fyId = years.findOrCreate(command.date()).getId();
        int number = sequences.next(command.branchId(), fyId, command.type());
        Voucher voucher = vouchers.saveAndFlush(new Voucher(command, fyId, number, userId));
        List<VoucherLine> rows = new ArrayList<>();
        for (VoucherCommand.Line line : command.lines()) {
            rows.add(new VoucherLine(voucher.getId(), rows.size() + 1, line.ledgerId(), line.debit(), line.credit()));
        }
        lines.saveAllAndFlush(rows);
        balances.add(voucher.getId());
        return voucher;
    }

    private void reverse(Voucher voucher, String reason) {
        lockBranch(voucher.getBranchId());
        if (voucher.getStatus() != VoucherStatus.POSTED) {
            throw BusinessException.conflict("This voucher is already cancelled");
        }
        years.requireOpen(voucher.getVoucherDate());
        Map<Long, BigDecimal> change = lines.findByVoucherIdOrderByLineNo(voucher.getId()).stream()
                .collect(Collectors.toMap(VoucherLine::getLedgerId, l -> l.getCredit().subtract(l.getDebit()),
                        BigDecimal::add));
        validator.validateChange(balances.lock(change.keySet()), change);

        voucher.cancel(reason.trim(), currentUser.requireId());
        vouchers.saveAndFlush(voucher);
        balances.subtract(voucher.getId());
        auditLog.record("voucher", voucher.getId(), "CANCELLED", null, Map.of("reason", reason.trim()));
    }

    private void lockBranch(Long branchId) {
        if (!branches.lock(branchId)) {
            throw BusinessException.invalid("Branch " + branchId + " was not found or is inactive");
        }
    }

    private Optional<Voucher> findByRequestId(String requestId) {
        return requestId == null ? Optional.empty() : vouchers.findByRequestId(requestId);
    }

    private VoucherCommand command(VoucherRequest r) {
        return new VoucherCommand(branchResolver.resolve(r.branchId()), r.type(), r.voucherDate(),
                blankToNull(r.narration()), VoucherSource.MANUAL, null, blankToNull(r.requestId()),
                r.lines().stream()
                        .map(l -> new VoucherCommand.Line(l.ledgerId(), orZero(l.debit()), orZero(l.credit())))
                        .toList());
    }

    /** A repeated request must be the same entry. Otherwise the new one would be lost without anyone noticing. */
    private void requireSame(Voucher saved, VoucherCommand command) {
        List<VoucherLine> old = lines.findByVoucherIdOrderByLineNo(saved.getId());
        boolean same = saved.getSource() == VoucherSource.MANUAL && saved.getStatus() == VoucherStatus.POSTED
                && saved.getBranchId().equals(command.branchId()) && saved.getType() == command.type()
                && saved.getVoucherDate().equals(command.date())
                && Objects.equals(saved.getNarration(), command.narration())
                && old.size() == command.lines().size();
        for (int i = 0; same && i < old.size(); i++) {
            VoucherCommand.Line line = command.lines().get(i);
            same = old.get(i).getLedgerId().equals(line.ledgerId())
                    && old.get(i).getDebit().compareTo(line.debit()) == 0
                    && old.get(i).getCredit().compareTo(line.credit()) == 0;
        }
        if (!same) {
            throw BusinessException.conflict("This request id was already used for another voucher");
        }
    }

    private static NotFoundException notFound(Long id) {
        return new NotFoundException("Voucher " + id + " was not found");
    }

    private static BigDecimal orZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
