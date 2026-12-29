package com.vasantham.finance.loan.controller;

import com.vasantham.finance.common.dto.PageResponse;
import com.vasantham.finance.loan.dto.LoanFilter;
import com.vasantham.finance.loan.dto.LoanCreated;
import com.vasantham.finance.loan.dto.LoanDetail;
import com.vasantham.finance.loan.dto.LoanPreview;
import com.vasantham.finance.loan.dto.LoanRequest;
import com.vasantham.finance.loan.dto.LoanSummary;
import com.vasantham.finance.loan.service.LoanService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/loans")
public class LoanController {

    private final LoanService service;

    public LoanController(LoanService service) {
        this.service = service;
    }

    @PostMapping("/preview")
    public LoanPreview preview(@Valid @RequestBody LoanRequest request) {
        return service.preview(request);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public LoanCreated create(@Valid @RequestBody LoanRequest request) {
        return service.create(request);
    }

    @GetMapping
    public PageResponse<LoanSummary> search(LoanFilter filter, Pageable page) {
        return service.search(filter, page);
    }

    @GetMapping("/{id}")
    public LoanDetail get(@PathVariable Long id) {
        return service.get(id);
    }
}
