package com.vasantham.finance.accounting.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

/** Entries ticked on the statement. A null bank date removes the tick. */
public record BankDatesRequest(@NotNull Long ledgerId, @NotNull @Size(min = 1, max = 500) List<@Valid @NotNull Entry> entries) {

    public record Entry(@NotNull Long lineId, @PastOrPresent LocalDate bankDate) {
    }
}
