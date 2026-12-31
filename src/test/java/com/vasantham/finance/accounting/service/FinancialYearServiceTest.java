package com.vasantham.finance.accounting.service;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FinancialYearServiceTest {

    @Test
    void yearChangesOnTheFirstOfApril() {
        assertEquals(LocalDate.of(2025, 4, 1), FinancialYearService.startOf(LocalDate.of(2026, 3, 31), 4));
        assertEquals(LocalDate.of(2026, 4, 1), FinancialYearService.startOf(LocalDate.of(2026, 4, 1), 4));
    }

    @Test
    void codeNamesBothYears() {
        assertEquals("2026-27", FinancialYearService.code(LocalDate.of(2026, 4, 1), LocalDate.of(2027, 3, 31)));
        assertEquals("1999-00", FinancialYearService.code(LocalDate.of(1999, 4, 1), LocalDate.of(2000, 3, 31)));
        assertEquals("2026", FinancialYearService.code(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31)));
    }

    @Test
    void ledgerCodeIsMadeFromTheName() {
        assertEquals("OFFICE_RENT", LedgerService.codeFrom("Office rent"));
        assertEquals("LEDGER", LedgerService.codeFrom("வாடகை"));
    }
}
