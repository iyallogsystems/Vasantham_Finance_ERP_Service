package com.vasantham.finance.accounting.validator;

import com.vasantham.finance.accounting.entity.Ledger;
import com.vasantham.finance.accounting.repository.LedgerRepository;
import com.vasantham.finance.common.error.Exception.BusinessException;
import com.vasantham.finance.common.security.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
public class LedgerValidator {

    private final LedgerRepository ledgers;
    private final CurrentUser currentUser;

    public LedgerValidator(LedgerRepository ledgers, CurrentUser currentUser) {
        this.ledgers = ledgers;
        this.currentUser = currentUser;
    }

    /** Bank accounts are for admins only. */
    public void requireAdmin() {
        if (!currentUser.isActiveAdmin(currentUser.requireId())) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "Only an admin can add or change bank accounts");
        }
    }

    public void requireFreeName(String name, Long exceptId) {
        if (ledgers.isNameTaken(name, exceptId)) {
            throw BusinessException.conflict("A ledger named " + name + " already exists");
        }
    }

    public void requireFreeCode(String code) {
        if (ledgers.existsByCode(code)) {
            throw BusinessException.conflict("The code " + code + " is already used");
        }
    }

    /** The balance must be read under its lock, or a voucher could still be posted in between. */
    public void requireCanDeactivate(Ledger ledger, BigDecimal lockedBalance) {
        if (ledger.isSystem()) {
            throw BusinessException.conflict(ledger.getName() + " is used by the loan screens and cannot be made inactive");
        }
        if (lockedBalance.signum() != 0) {
            throw BusinessException.conflict(ledger.getName() + " still has a balance. Move it to another ledger first");
        }
    }
}
