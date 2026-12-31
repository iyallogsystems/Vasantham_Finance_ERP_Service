package com.vasantham.finance.loan.controller;

import com.vasantham.finance.loan.dto.InterestDateChangeResponse;
import com.vasantham.finance.loan.dto.InterestDatePreview;
import com.vasantham.finance.loan.dto.InterestDatePreviewRequest;
import com.vasantham.finance.loan.dto.InterestDateRequest;
import com.vasantham.finance.loan.service.LoanInterestDateService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/loans/{id}/interest-date-changes")
public class LoanInterestDateController {

    private final LoanInterestDateService service;

    public LoanInterestDateController(LoanInterestDateService service) {
        this.service = service;
    }

    @PostMapping("/preview")
    public InterestDatePreview preview(@PathVariable Long id, @Valid @RequestBody InterestDatePreviewRequest request) {
        return service.preview(id, request.newDate());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public InterestDateChangeResponse change(@PathVariable Long id, @Valid @RequestBody InterestDateRequest request) {
        return service.change(id, request);
    }

    @GetMapping
    public List<InterestDateChangeResponse> history(@PathVariable Long id) {
        return service.history(id);
    }
}
