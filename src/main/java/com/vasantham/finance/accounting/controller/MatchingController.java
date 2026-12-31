package com.vasantham.finance.accounting.controller;

import com.vasantham.finance.accounting.dto.BankDatesRequest;
import com.vasantham.finance.accounting.dto.MatchRequest;
import com.vasantham.finance.accounting.dto.Matching;
import com.vasantham.finance.accounting.dto.SavedMatch;
import com.vasantham.finance.accounting.service.MatchingService;
import com.vasantham.finance.common.dto.PageResponse;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/accounting/matching")
public class MatchingController {

    private final MatchingService service;

    public MatchingController(MatchingService service) {
        this.service = service;
    }

    @GetMapping
    public Matching get(@RequestParam Long ledgerId, @RequestParam(required = false) LocalDate date) {
        return service.get(ledgerId, date);
    }

    @PostMapping
    public SavedMatch save(@Valid @RequestBody MatchRequest request) {
        return service.save(request);
    }

    @PutMapping("/bank-dates")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void setBankDates(@Valid @RequestBody BankDatesRequest request) {
        service.setBankDates(request);
    }

    @GetMapping("/history")
    public PageResponse<SavedMatch> history(@RequestParam Long ledgerId, Pageable page) {
        return service.history(ledgerId, page);
    }
}
