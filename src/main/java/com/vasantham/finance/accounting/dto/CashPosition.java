package com.vasantham.finance.accounting.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Money in hand and in each bank account. Operated is money in minus money out. */
public record CashPosition(LocalDate from, LocalDate to, BigDecimal opening, BigDecimal operated, BigDecimal closing,
                           BigDecimal closingCash, BigDecimal closingBank, List<Account> accounts, List<Day> days) {

    public record Account(Long ledgerId, String ledgerName, boolean bank, BigDecimal opening, BigDecimal operated,
                          BigDecimal closing) {
    }

    /** Closing amounts of one day. */
    public record Day(LocalDate date, BigDecimal cash, BigDecimal bank, BigDecimal total) {
    }
}
