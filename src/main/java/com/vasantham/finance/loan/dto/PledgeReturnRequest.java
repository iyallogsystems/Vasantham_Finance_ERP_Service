package com.vasantham.finance.loan.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/** approvedByUserId is needed only while the loan is active. */
public record PledgeReturnRequest(@NotNull LocalDate returnedDate, @NotBlank @Size(max = 100) String returnedTo,
                                  Long approvedByUserId) {
}
