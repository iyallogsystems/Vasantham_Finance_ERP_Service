package com.vasantham.finance.accounting.dto;

import com.vasantham.finance.accounting.entity.FinancialYear;

import java.time.LocalDate;

public record FinancialYearResponse(Long id, String code, LocalDate startDate, LocalDate endDate, boolean closed) {

    public static FinancialYearResponse from(FinancialYear y) {
        return new FinancialYearResponse(y.getId(), y.getCode(), y.getStartDate(), y.getEndDate(), y.isClosed());
    }
}
