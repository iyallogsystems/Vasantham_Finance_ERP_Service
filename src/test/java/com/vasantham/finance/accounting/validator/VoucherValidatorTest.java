package com.vasantham.finance.accounting.validator;

import com.vasantham.finance.accounting.dto.LedgerFacts;
import com.vasantham.finance.accounting.dto.VoucherCommand;
import com.vasantham.finance.accounting.dto.VoucherCommand.Line;
import com.vasantham.finance.accounting.enums.VoucherSource;
import com.vasantham.finance.accounting.enums.VoucherType;
import com.vasantham.finance.common.error.Exception.BusinessException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class VoucherValidatorTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 31);
    private static final long CASH = 1, BANK = 2, RENT = 3, CAPITAL = 4, OLD = 5, OTHER_BRANCH = 6, LOAN = 7;

    private final VoucherValidator validator = new VoucherValidator();
    private final Map<Long, LedgerFacts> ledgers = Map.of(
            CASH, ledger(CASH, "Cash", null, true, true, "100"),
            BANK, ledger(BANK, "Bank", null, true, true, "500"),
            RENT, ledger(RENT, "Rent", null, true, false, "0"),
            CAPITAL, ledger(CAPITAL, "Capital", null, true, false, "-600"),
            OLD, ledger(OLD, "Old", null, false, false, "0"),
            OTHER_BRANCH, ledger(OTHER_BRANCH, "Far cash", 9L, true, true, "50"),
            LOAN, new LedgerFacts(LOAN, "Ravi, loan 101", null, true, false, true, new BigDecimal("1000")));

    @Test
    void acceptsEachTypeWithTheRightLedgers() {
        assertDoesNotThrow(() -> check(VoucherType.PAYMENT, dr(RENT, "100"), cr(CASH, "100")));
        assertDoesNotThrow(() -> check(VoucherType.RECEIPT, dr(CASH, "10"), cr(CAPITAL, "10")));
        assertDoesNotThrow(() -> check(VoucherType.CONTRA, dr(CASH, "10"), cr(BANK, "10")));
        assertDoesNotThrow(() -> check(VoucherType.JOURNAL, dr(RENT, "10"), cr(CAPITAL, "10")));
        assertDoesNotThrow(() -> check(VoucherType.OPENING, dr(CASH, "10"), cr(CAPITAL, "10")));
    }

    @Test
    void refusesTheWrongLedgersForAType() {
        refused("A payment must credit cash or bank", VoucherType.PAYMENT, dr(CASH, "10"), cr(CAPITAL, "10"));
        refused("A receipt must debit cash or bank", VoucherType.RECEIPT, dr(RENT, "10"), cr(CASH, "10"));
        refused("A contra uses only cash and bank ledgers", VoucherType.CONTRA, dr(RENT, "10"), cr(CASH, "10"));
        refused("A journal cannot use cash or bank", VoucherType.JOURNAL, dr(RENT, "10"), cr(CASH, "10"));
    }

    @Test
    void refusesLinesThatDoNotBalance() {
        refused("Debit and credit differ by 1", VoucherType.PAYMENT, dr(RENT, "11"), cr(CASH, "10"));
        refused("A voucher needs at least two lines", VoucherType.PAYMENT, cr(CASH, "10"));
        refused("Enter a debit or a credit on every line, not both", VoucherType.PAYMENT,
                new Line(RENT, new BigDecimal("10"), new BigDecimal("10")), cr(CASH, "10"));
        refused("Enter a debit or a credit on every line, not both", VoucherType.PAYMENT,
                dr(RENT, "0"), cr(CASH, "0"));
    }

    @Test
    void refusesUnusableLedgers() {
        refused("Cash has only 100, so it would go below zero", VoucherType.PAYMENT, dr(RENT, "101"), cr(CASH, "101"));
        // Two lines on the same account count together.
        refused("Cash has only 100, so it would go below zero", VoucherType.PAYMENT,
                dr(RENT, "120"), cr(CASH, "60"), cr(CASH, "60"));
        refused("Old is inactive. Make it active first", VoucherType.PAYMENT, dr(OLD, "10"), cr(CASH, "10"));
        refused("Far cash belongs to another branch", VoucherType.PAYMENT, dr(RENT, "10"), cr(OTHER_BRANCH, "10"));
        refused("Ledger 99 was not found", VoucherType.PAYMENT, dr(99, "10"), cr(CASH, "10"));
    }

    @Test
    void onlyTheLoanScreensAndOpeningVouchersUseALoanLedger() {
        String message = "Ravi, loan 101 is a customer loan. Use the loan screens for it";
        refused(message, VoucherType.PAYMENT, dr(LOAN, "10"), cr(CASH, "10"));
        refused(message, VoucherType.RECEIPT, dr(CASH, "10"), cr(LOAN, "10"));
        refused(message, VoucherType.JOURNAL, dr(RENT, "10"), cr(LOAN, "10"));
        assertDoesNotThrow(() -> check(VoucherType.OPENING, dr(LOAN, "10"), cr(CAPITAL, "10")));
        VoucherCommand fromLoanScreen = new VoucherCommand(1L, VoucherType.RECEIPT, TODAY, null,
                VoucherSource.LOAN_SCREEN, 1L, null, List.of(dr(CASH, "10"), cr(LOAN, "10")));
        assertDoesNotThrow(() -> validator.validateLedgers(fromLoanScreen, ledgers));
    }

    @Test
    void refusesFutureDates() {
        VoucherCommand tomorrow = command(TODAY.plusDays(1), VoucherType.PAYMENT, dr(RENT, "10"), cr(CASH, "10"));
        assertThrows(BusinessException.class, () -> validator.validate(tomorrow, TODAY));
    }

    private void refused(String message, VoucherType type, Line... lines) {
        assertEquals(message, assertThrows(BusinessException.class, () -> check(type, lines)).getMessage());
    }

    private void check(VoucherType type, Line... lines) {
        VoucherCommand command = command(TODAY, type, lines);
        validator.validate(command, TODAY);
        validator.validateLedgers(command, ledgers);
    }

    private static VoucherCommand command(LocalDate date, VoucherType type, Line... lines) {
        return new VoucherCommand(1L, type, date, null, VoucherSource.MANUAL, null, null, List.of(lines));
    }

    private static Line dr(long ledger, String amount) {
        return Line.debit(ledger, new BigDecimal(amount));
    }

    private static Line cr(long ledger, String amount) {
        return Line.credit(ledger, new BigDecimal(amount));
    }

    private static LedgerFacts ledger(Long id, String name, Long branch, boolean active, boolean cashBank,
                                      String balance) {
        return new LedgerFacts(id, name, branch, active, cashBank, false, new BigDecimal(balance));
    }
}
