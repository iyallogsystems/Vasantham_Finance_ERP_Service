package com.vasantham.finance.accounting.controller;

import com.vasantham.finance.accounting.dto.CancelRequest;
import com.vasantham.finance.accounting.dto.FinancialYearResponse;
import com.vasantham.finance.accounting.dto.YearClosing;
import com.vasantham.finance.accounting.service.FinancialYearService;
import com.vasantham.finance.accounting.service.YearClosingService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/accounting/financial-years")
public class FinancialYearController {

    private final FinancialYearService years;
    private final YearClosingService closing;

    public FinancialYearController(FinancialYearService years, YearClosingService closing) {
        this.years = years;
        this.closing = closing;
    }

    @GetMapping
    public List<FinancialYearResponse> list() {
        return years.list();
    }

    @GetMapping("/{id}/closing/preview")
    public YearClosing preview(@PathVariable Long id) {
        return closing.preview(id);
    }

    @PostMapping("/{id}/close")
    public YearClosing close(@PathVariable Long id) {
        return closing.close(id);
    }

    @PostMapping("/{id}/reopen")
    public FinancialYearResponse reopen(@PathVariable Long id, @Valid @RequestBody CancelRequest request) {
        return closing.reopen(id, request.reason());
    }
}
