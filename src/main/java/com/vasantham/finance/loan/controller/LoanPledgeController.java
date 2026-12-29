package com.vasantham.finance.loan.controller;

import com.vasantham.finance.loan.dto.PledgeRequest;
import com.vasantham.finance.loan.dto.PledgeResponse;
import com.vasantham.finance.loan.dto.PledgeReturnRequest;
import com.vasantham.finance.loan.service.LoanPledgeService;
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
@RequestMapping("/api/loans/{id}/pledges")
public class LoanPledgeController {

    private final LoanPledgeService service;

    public LoanPledgeController(LoanPledgeService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PledgeResponse add(@PathVariable Long id, @Valid @RequestBody PledgeRequest request) {
        return service.add(id, request);
    }

    @GetMapping
    public List<PledgeResponse> list(@PathVariable Long id) {
        return service.list(id);
    }

    @PostMapping("/{pledgeId}/return")
    public PledgeResponse markReturned(@PathVariable Long id, @PathVariable Long pledgeId,
                                       @Valid @RequestBody PledgeReturnRequest request) {
        return service.markReturned(id, pledgeId, request);
    }
}
