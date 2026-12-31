package com.vasantham.finance.accounting.dto;

/** Filters of the ledger list, taken from the URL. Leave one out to ignore it. */
public record LedgerFilter(String search, Long groupId, Boolean cashBank, Boolean active) {
}
