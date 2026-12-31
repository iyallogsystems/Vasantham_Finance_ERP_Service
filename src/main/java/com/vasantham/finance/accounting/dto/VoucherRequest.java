package com.vasantham.finance.accounting.dto;

import com.vasantham.finance.accounting.enums.VoucherType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** A voucher typed in by staff. Send a new requestId per form, so a double click cannot post twice. */
public record VoucherRequest(
        @NotNull VoucherType type,
        @NotNull @PastOrPresent LocalDate voucherDate,
        @Size(max = 500) String narration,
        Long branchId,
        @Size(max = 64) String requestId,
        @NotNull @Size(min = 2, max = 200) List<@Valid @NotNull Line> lines
) {

    /** Fill in debit or credit, and leave the other one out. */
    public record Line(
            @NotNull Long ledgerId,
            @PositiveOrZero @Digits(integer = 13, fraction = 2) BigDecimal debit,
            @PositiveOrZero @Digits(integer = 13, fraction = 2) BigDecimal credit
    ) {
    }
}
