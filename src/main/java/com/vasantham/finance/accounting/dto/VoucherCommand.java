package com.vasantham.finance.accounting.dto;

import com.vasantham.finance.accounting.enums.VoucherSource;
import com.vasantham.finance.accounting.enums.VoucherType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** A voucher to post, from the voucher screen, a loan screen or the year-end closing. */
public record VoucherCommand(Long branchId, VoucherType type, LocalDate date, String narration, VoucherSource source,
                             Long loanId, String requestId, List<Line> lines) {

    public record Line(Long ledgerId, BigDecimal debit, BigDecimal credit) {

        public static Line debit(Long ledgerId, BigDecimal amount) {
            return new Line(ledgerId, amount, BigDecimal.ZERO);
        }

        public static Line credit(Long ledgerId, BigDecimal amount) {
            return new Line(ledgerId, BigDecimal.ZERO, amount);
        }

        /** Debit positive. */
        public BigDecimal net() {
            return debit.subtract(credit);
        }
    }

    /** Debit minus credit per ledger, since a ledger can be on more than one line. */
    public Map<Long, BigDecimal> netByLedger() {
        return lines.stream().collect(Collectors.toMap(Line::ledgerId, Line::net, BigDecimal::add));
    }
}
