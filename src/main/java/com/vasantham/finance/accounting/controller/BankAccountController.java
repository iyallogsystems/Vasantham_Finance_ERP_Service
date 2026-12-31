package com.vasantham.finance.accounting.controller;

import com.vasantham.finance.accounting.dto.BankAccountRequest;
import com.vasantham.finance.accounting.dto.LedgerResponse;
import com.vasantham.finance.accounting.dto.LedgerUpdateRequest;
import com.vasantham.finance.accounting.service.LedgerService;
import jakarta.validation.Valid;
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

/** Adding and changing a bank account needs an admin. */
@RestController
@RequestMapping("/api/accounting/bank-accounts")
public class BankAccountController {

    private final LedgerService service;

    public BankAccountController(LedgerService service) {
        this.service = service;
    }

    @GetMapping
    public List<LedgerResponse> list() {
        return service.bankAccounts();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public LedgerResponse create(@Valid @RequestBody BankAccountRequest request) {
        return service.createBankAccount(request);
    }

    @PutMapping("/{id}")
    public LedgerResponse update(@PathVariable Long id, @Valid @RequestBody LedgerUpdateRequest request) {
        return service.updateBankAccount(id, request);
    }
}
