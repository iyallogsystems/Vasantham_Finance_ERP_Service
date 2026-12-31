package com.vasantham.finance.accounting.dto;

import java.math.BigDecimal;
import java.util.List;

/** One account group on a report, with its ledgers. */
public record GroupTotal(Long groupId, String groupName, BigDecimal amount, List<Line> ledgers) {

    public record Line(Long ledgerId, String ledgerName, BigDecimal amount) {
    }
}
