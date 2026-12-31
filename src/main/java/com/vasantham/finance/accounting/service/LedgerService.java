package com.vasantham.finance.accounting.service;

import com.vasantham.finance.accounting.dto.AccountGroupResponse;
import com.vasantham.finance.accounting.dto.BankAccountRequest;
import com.vasantham.finance.accounting.dto.LedgerFilter;
import com.vasantham.finance.accounting.dto.LedgerRequest;
import com.vasantham.finance.accounting.dto.LedgerResponse;
import com.vasantham.finance.accounting.dto.LedgerUpdateRequest;
import com.vasantham.finance.accounting.entity.AccountGroup;
import com.vasantham.finance.accounting.entity.Ledger;
import com.vasantham.finance.accounting.repository.AccountGroupRepository;
import com.vasantham.finance.accounting.repository.BalanceRepository;
import com.vasantham.finance.accounting.repository.LedgerRepository;
import com.vasantham.finance.accounting.repository.LedgerViewRepository;
import com.vasantham.finance.accounting.validator.LedgerValidator;
import com.vasantham.finance.common.audit.AuditLog;
import com.vasantham.finance.common.dto.PageResponse;
import com.vasantham.finance.common.error.Exception.BusinessException;
import com.vasantham.finance.common.error.Exception.NotFoundException;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** The chart of accounts. Ledgers are never deleted. */
@Service
@Transactional(readOnly = true)
public class LedgerService {

    private static final int GENERATED_CODE_LENGTH = 24;   // leaves room for _2, _3 and so on in 30 characters

    private final LedgerRepository ledgers;
    private final AccountGroupRepository groups;
    private final LedgerViewRepository views;
    private final BalanceRepository balances;
    private final LedgerValidator validator;
    private final AuditLog auditLog;

    public LedgerService(LedgerRepository ledgers, AccountGroupRepository groups, LedgerViewRepository views,
                         BalanceRepository balances, LedgerValidator validator, AuditLog auditLog) {
        this.ledgers = ledgers;
        this.groups = groups;
        this.views = views;
        this.balances = balances;
        this.validator = validator;
        this.auditLog = auditLog;
    }

    public List<AccountGroupResponse> groups() {
        return groups.findAllByOrderById().stream().map(AccountGroupResponse::from).toList();
    }

    public PageResponse<LedgerResponse> search(LedgerFilter filter, Pageable page) {
        return views.search(filter, page);
    }

    public LedgerResponse get(Long id) {
        return views.find(id).orElseThrow(() -> new NotFoundException("Ledger " + id + " was not found"));
    }

    public List<LedgerResponse> bankAccounts() {
        return views.findInGroup(AccountGroup.BANK);
    }

    @Transactional
    public LedgerResponse create(LedgerRequest request) {
        AccountGroup group = groups.findById(request.groupId())
                .orElseThrow(() -> BusinessException.invalid("Choose an account group from the list"));
        if (group.getName().equals(AccountGroup.BANK)) {
            throw BusinessException.invalid("Add bank accounts from the bank accounts screen");
        }
        return get(add(group, request.branchId(), request.name(), request.code()));
    }

    @Transactional
    public LedgerResponse update(Long id, LedgerUpdateRequest request) {
        if (isBankAccount(get(id))) {
            throw BusinessException.invalid("Change bank accounts from the bank accounts screen");
        }
        return change(id, request);
    }

    @Transactional
    public LedgerResponse createBankAccount(BankAccountRequest request) {
        validator.requireAdmin();
        return get(add(group(AccountGroup.BANK), null, request.name(), request.code()));
    }

    @Transactional
    public LedgerResponse updateBankAccount(Long id, LedgerUpdateRequest request) {
        validator.requireAdmin();
        if (!isBankAccount(get(id))) {
            throw new NotFoundException("Bank account " + id + " was not found");
        }
        return change(id, request);
    }

    /** For the loan module: each loan has its own ledger. Runs inside the loan's transaction. */
    @Transactional(propagation = Propagation.MANDATORY)
    public Long createLoanLedger(String name, Long branchId) {
        return add(group(AccountGroup.LOANS), branchId, name, null);
    }

    /** For the loan module: the seeded ledgers, such as INTEREST or DOCCHARGE. */
    public Long systemLedgerId(String code) {
        return ledgers.findSystemLedgerId(code).orElseThrow(
                () -> BusinessException.unavailable("The ledger " + code + " is not set up"));
    }

    private Long add(AccountGroup group, Long branchId, String rawName, String rawCode) {
        String name = rawName.trim();
        validator.requireFreeName(name, null);
        String code;
        if (rawCode == null || rawCode.isBlank()) {
            code = newCode(name);
        } else {
            code = rawCode.trim().toUpperCase(Locale.ROOT);
            validator.requireFreeCode(code);
        }
        Ledger ledger = ledgers.saveAndFlush(new Ledger(group.getId(), branchId, code, name));
        auditLog.record("ledger", ledger.getId(), "CREATED", null,
                Map.of("code", code, "name", name, "group", group.getName()));
        return ledger.getId();
    }

    private LedgerResponse change(Long id, LedgerUpdateRequest request) {
        BigDecimal balance = balances.lock(List.of(id)).get(id).balance();
        Ledger ledger = ledgers.findById(id).orElseThrow();
        String name = request.name().trim();
        validator.requireFreeName(name, id);
        if (ledger.isActive() && !request.active()) {
            validator.requireCanDeactivate(ledger, balance);
        }
        Map<String, Object> before = Map.of("name", ledger.getName(), "active", ledger.isActive());
        ledger.change(name, request.active());
        ledgers.saveAndFlush(ledger);
        auditLog.record("ledger", id, "UPDATED", before, Map.of("name", name, "active", request.active()));
        return get(id);
    }

    /** OFFICE_RENT from "Office rent", or OFFICE_RENT_2 if that is taken. */
    private String newCode(String name) {
        String base = codeFrom(name);
        Set<String> taken = ledgers.findCodesStartingWith(base);
        String code = base;
        for (int n = 2; taken.contains(code); n++) {
            code = base + "_" + n;
        }
        return code;
    }

    static String codeFrom(String name) {
        String code = name.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", "_");
        code = code.substring(0, Math.min(code.length(), GENERATED_CODE_LENGTH)).replaceAll("^_|_$", "");
        return code.isEmpty() ? "LEDGER" : code;
    }

    private AccountGroup group(String name) {
        return groups.findByName(name).orElseThrow(
                () -> BusinessException.unavailable("The account group " + name + " is not set up"));
    }

    private static boolean isBankAccount(LedgerResponse ledger) {
        return ledger.groupName().equals(AccountGroup.BANK);
    }
}
