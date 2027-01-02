package com.vasantham.finance.accounting.validator;

import com.vasantham.finance.accounting.dto.LedgerFacts;
import com.vasantham.finance.accounting.dto.VoucherCommand;
import com.vasantham.finance.accounting.enums.VoucherSource;
import com.vasantham.finance.accounting.enums.VoucherType;
import com.vasantham.finance.common.error.Exception.BusinessException;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

/**
 * The voucher rules, with a message staff can act on. The database checks most of them again when the
 * transaction commits, but by then only a general error can be shown.
 */
@Component
public class VoucherValidator {

    /** Rules that need nothing from the database. */
    public void validate(VoucherCommand command, LocalDate today) {
        if (command.date().isAfter(today)) {
            throw BusinessException.invalid("The voucher date cannot be in the future");
        }
        if (command.lines().size() < 2) {
            throw BusinessException.invalid("A voucher needs at least two lines");
        }
        BigDecimal debit = BigDecimal.ZERO;
        BigDecimal credit = BigDecimal.ZERO;
        for (VoucherCommand.Line line : command.lines()) {
            if (line.debit().signum() < 0 || line.credit().signum() < 0
                    || (line.debit().signum() == 0) == (line.credit().signum() == 0)) {
                throw BusinessException.invalid("Enter a debit or a credit on every line, not both");
            }
            debit = debit.add(line.debit());
            credit = credit.add(line.credit());
        }
        if (debit.compareTo(credit) != 0) {
            throw BusinessException.invalid("Debit and credit differ by " + debit.subtract(credit).abs());
        }
    }

    /** Rules about the ledgers used. The facts must have been read under the balance locks. */
    public void validateLedgers(VoucherCommand command, Map<Long, LedgerFacts> ledgers) {
        // A typed voucher would change the loan's ledger but not the loan itself.
        boolean loansAllowed = command.source() != VoucherSource.MANUAL || command.type() == VoucherType.OPENING;
        int cashLines = 0;
        boolean cashIn = false;
        boolean cashOut = false;
        for (VoucherCommand.Line line : command.lines()) {
            LedgerFacts ledger = ledgers.get(line.ledgerId());
            if (ledger == null) {
                throw BusinessException.invalid("Ledger " + line.ledgerId() + " was not found");
            }
            if (ledger.loan() && !loansAllowed) {
                throw BusinessException.invalid(ledger.name() + " is a customer loan. Use the loan screens for it");
            }
            if (ledger.branchId() != null && !ledger.branchId().equals(command.branchId())) {
                throw BusinessException.invalid(ledger.name() + " belongs to another branch");
            }
            if (ledger.cashBank()) {
                cashLines++;
                cashIn |= line.debit().signum() > 0;
                cashOut |= line.credit().signum() > 0;
            }
        }
        String problem = switch (command.type()) {
            case PAYMENT -> cashOut ? null : "A payment must credit cash or bank";
            case RECEIPT -> cashIn ? null : "A receipt must debit cash or bank";
            case CONTRA -> cashLines == command.lines().size() ? null : "A contra uses only cash and bank ledgers";
            case JOURNAL -> cashLines == 0 ? null : "A journal cannot use cash or bank";
            case OPENING, CLOSING -> null;
        };
        if (problem != null) {
            throw BusinessException.invalid(problem);
        }
        validateChange(ledgers, command.netByLedger());
    }

    /** No change may touch an inactive ledger or take cash or bank below zero. Used for posting and cancelling. */
    public void validateChange(Map<Long, LedgerFacts> ledgers, Map<Long, BigDecimal> netByLedger) {
        netByLedger.forEach((id, net) -> {
            LedgerFacts ledger = ledgers.get(id);
            if (!ledger.active()) {
                throw BusinessException.conflict(ledger.name() + " is inactive. Make it active first");
            }
            if (ledger.cashBank() && net.signum() < 0 && ledger.balance().add(net).signum() < 0) {
                throw BusinessException.conflict(ledger.name() + " has only " + ledger.balance()
                        + ", so it would go below zero");
            }
        });
    }
}
