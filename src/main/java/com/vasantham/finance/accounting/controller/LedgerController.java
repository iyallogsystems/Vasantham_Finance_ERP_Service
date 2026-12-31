package com.vasantham.finance.accounting.controller;

import com.vasantham.finance.accounting.dto.AccountGroupResponse;
import com.vasantham.finance.accounting.dto.LedgerFilter;
import com.vasantham.finance.accounting.dto.LedgerRequest;
import com.vasantham.finance.accounting.dto.LedgerResponse;
import com.vasantham.finance.accounting.dto.LedgerUpdateRequest;
import com.vasantham.finance.accounting.service.LedgerService;
import com.vasantham.finance.common.dto.PageResponse;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/accounting")
public class LedgerController {

    private final LedgerService service;

    public LedgerController(LedgerService service) {
        this.service = service;
    }

    @GetMapping("/account-groups")
    public List<AccountGroupResponse> groups() {
        return service.groups();
    }

    @GetMapping("/ledgers")
    public PageResponse<LedgerResponse> search(LedgerFilter filter, Pageable page) {
        return service.search(filter, page);
    }

    @GetMapping("/ledgers/{id}")
    public LedgerResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping("/ledgers")
    @ResponseStatus(HttpStatus.CREATED)
    public LedgerResponse create(@Valid @RequestBody LedgerRequest request) {
        return service.create(request);
    }

    @PutMapping("/ledgers/{id}")
    public LedgerResponse update(@PathVariable Long id, @Valid @RequestBody LedgerUpdateRequest request) {
        return service.update(id, request);
    }
}
