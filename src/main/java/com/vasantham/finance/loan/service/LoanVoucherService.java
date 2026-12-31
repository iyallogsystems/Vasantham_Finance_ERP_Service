package com.vasantham.finance.loan.service;

import com.vasantham.finance.accounting.dto.VoucherCommand;
import com.vasantham.finance.accounting.dto.VoucherCommand.Line;
import com.vasantham.finance.accounting.enums.VoucherSource;
import com.vasantham.finance.accounting.enums.VoucherType;
import com.vasantham.finance.accounting.service.LedgerService;
import com.vasantham.finance.accounting.service.VoucherService;
import com.vasantham.finance.loan.dto.LoanPreview;
import com.vasantham.finance.loan.dto.PaymentSplit;
import com.vasantham.finance.loan.entity.Loan;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * The only place where the loan module calls accounting: which ledgers each loan action debits and credits.
 * Every method runs inside the caller's transaction, so a loan action and its vouchers are saved together or not
 * at all. Accounting checks that the money account is cash or bank and holds enough, that the year is open, and
 * that the request id is new.
 */
@Service
public class LoanVoucherService {

    private static final String INTEREST = "INTEREST";
    private static final String DEFAULT = "DEFAULT";
    private static final String DOCUMENT_CHARGE = "DOCCHARGE";
    private static final String WAIVER = "WAIVER";

    private final VoucherService vouchers;
    private final LedgerService ledgers;

    public LoanVoucherService(VoucherService vouchers, LedgerService ledgers) {
        this.vouchers = vouchers;
        this.ledgers = ledgers;
    }

    /** Call it before checking amounts, so a repeated click is told "already saved" and not that the amount is wrong. */
    public void requireNewRequest(String requestId) {
        vouchers.requireNewRequest(blankToNull(requestId));
    }

    /** Each loan has its own ledger. Its balance is the outstanding principal. */
    public Long createLedger(String customerName, int loanNo, Long branchId) {
        return ledgers.createLoanLedger(customerName + ", loan " + loanNo, branchId);
    }

    /** The loan is given: the customer owes all of it, and receives it less the interest cut upfront. */
    public Long postLoanGiven(Loan loan, Long payFromLedgerId, LoanPreview figures, String requestId) {
        return post(loan, VoucherType.PAYMENT, loan.getLoanDate(), "loan given", requestId, "",
                Line.debit(loan.getLedgerId(), figures.loanAmount()),
                Line.credit(payFromLedgerId, figures.customerReceives()),
                Line.credit(ledgers.systemLedgerId(INTEREST), figures.interestCutUpfront()));
    }

    public Long postDocumentCharge(Loan loan, Long receivedInLedgerId, BigDecimal amount, String requestId) {
        return post(loan, VoucherType.RECEIPT, loan.getLoanDate(), "document charge", requestId, "-doc",
                Line.debit(receivedInLedgerId, amount),
                Line.credit(ledgers.systemLedgerId(DOCUMENT_CHARGE), amount));
    }

    /** Money from the customer. Interest paid in advance is also interest income. */
    public Long postReceipt(Loan loan, LocalDate date, Long receivedInLedgerId, PaymentSplit split, String what,
                            String requestId) {
        return post(loan, VoucherType.RECEIPT, date, what, requestId, "",
                Line.debit(receivedInLedgerId, split.total()),
                Line.credit(ledgers.systemLedgerId(DEFAULT), split.defaultAmount()),
                Line.credit(ledgers.systemLedgerId(INTEREST), split.interest()),
                Line.credit(loan.getLedgerId(), split.principal()));
    }

    /** Interest given back on a close or a part repayment. */
    public Long postInterestRefund(Loan loan, LocalDate date, Long payFromLedgerId, BigDecimal refund,
                                   String requestId) {
        return post(loan, VoucherType.PAYMENT, date, "interest refund", requestId, "-refund",
                Line.debit(ledgers.systemLedgerId(INTEREST), refund),
                Line.credit(payFromLedgerId, refund));
    }

    /** Principal given up in a settlement. Waived interest was never recorded as income, so it needs no entry. */
    public Long postWaiver(Loan loan, LocalDate date, BigDecimal principalWaived, String requestId) {
        return post(loan, VoucherType.JOURNAL, date, "principal waived", requestId, "-waiver",
                Line.debit(ledgers.systemLedgerId(WAIVER), principalWaived),
                Line.credit(loan.getLedgerId(), principalWaived));
    }

    /** One action can post several vouchers and request ids are unique, so each kind adds its own suffix. */
    private Long post(Loan loan, VoucherType type, LocalDate date, String what, String requestId, String suffix,
                      Line... lines) {
        String id = blankToNull(requestId);
        List<Line> used = List.of(lines).stream().filter(l -> l.net().signum() != 0).toList();
        return vouchers.post(new VoucherCommand(loan.getBranchId(), type, date,
                "Loan " + loan.getLoanNo() + ": " + what, VoucherSource.LOAN_SCREEN, loan.getId(),
                id == null ? null : id + suffix, used)).id();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
