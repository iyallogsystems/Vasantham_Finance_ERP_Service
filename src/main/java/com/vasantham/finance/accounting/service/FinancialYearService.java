package com.vasantham.finance.accounting.service;

import com.vasantham.finance.accounting.dto.FinancialYearResponse;
import com.vasantham.finance.accounting.entity.FinancialYear;
import com.vasantham.finance.accounting.repository.FinancialYearRepository;
import com.vasantham.finance.common.error.Exception.BusinessException;
import com.vasantham.finance.common.error.Exception.NotFoundException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/** Financial years, added when first needed. */
@Service
@Transactional(readOnly = true)
public class FinancialYearService {

    private final FinancialYearRepository years;
    private final int startMonth;

    public FinancialYearService(FinancialYearRepository years,
                                @Value("${finance.loan.financial-year-start-month}") int startMonth) {
        this.years = years;
        this.startMonth = startMonth;
    }

    public List<FinancialYearResponse> list() {
        return years.findAllByOrderByStartDateDesc().stream().map(FinancialYearResponse::from).toList();
    }

    public FinancialYear find(Long id) {
        return years.findById(id).orElseThrow(() -> new NotFoundException("Financial year " + id + " was not found"));
    }

    /** First day of the financial year this date falls in. */
    public LocalDate startOf(LocalDate date) {
        return startOf(date, startMonth);
    }

    /** Nothing can change up to the end of the last closed year. Call it while the branch is locked. */
    public void requireOpen(LocalDate date) {
        years.findLastClosedDate().filter(closed -> !date.isAfter(closed)).ifPresent(closed -> {
            throw BusinessException.conflict("The accounts are closed up to " + closed
                    + ". Reopen the financial year first");
        });
    }

    @Transactional
    public FinancialYear findOrCreate(LocalDate date) {
        return years.findCovering(date).orElseGet(() -> {
            LocalDate start = startOf(date);
            LocalDate end = start.plusYears(1).minusDays(1);
            years.createIfMissing(code(start, end), start, end);
            return years.findCovering(date).orElseThrow(() -> BusinessException.unavailable(
                    "The financial year for " + date + " could not be added. Check the financial years"));
        });
    }

    static LocalDate startOf(LocalDate date, int startMonth) {
        LocalDate start = LocalDate.of(date.getYear(), startMonth, 1);
        return start.isAfter(date) ? start.minusYears(1) : start;
    }

    /** 2026-27, or 2026 when the year runs from January to December. */
    static String code(LocalDate start, LocalDate end) {
        return start.getYear() == end.getYear() ? String.valueOf(start.getYear())
                : "%d-%02d".formatted(start.getYear(), end.getYear() % 100);
    }
}
