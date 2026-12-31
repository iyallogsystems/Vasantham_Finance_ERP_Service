package com.vasantham.finance.accounting.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record TrialBalance(LocalDate asOn, List<Row> rows, BigDecimal totalDebit, BigDecimal totalCredit) {

    public record Row(Long ledgerId, String ledgerName, String groupName, BigDecimal debit, BigDecimal credit) {
    }
}
