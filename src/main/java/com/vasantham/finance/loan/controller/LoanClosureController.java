package com.vasantham.finance.loan.controller;

import com.vasantham.finance.loan.dto.CloseRequest;
import com.vasantham.finance.loan.dto.ClosurePreview;
import com.vasantham.finance.loan.dto.ClosurePreviewRequest;
import com.vasantham.finance.loan.dto.ClosureResponse;
import com.vasantham.finance.loan.dto.SettleRequest;
import com.vasantham.finance.loan.service.LoanClosureService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/loans/{id}")
public class LoanClosureController {

    private final LoanClosureService service;

    public LoanClosureController(LoanClosureService service) {
        this.service = service;
    }

    @PostMapping("/closure/preview")
    public ClosurePreview preview(@PathVariable Long id, @Valid @RequestBody ClosurePreviewRequest request) {
        return service.preview(id, request);
    }

    @PostMapping("/close")
    public ClosureResponse close(@PathVariable Long id, @Valid @RequestBody CloseRequest request) {
        return service.close(id, request);
    }

    @PostMapping("/settle")
    public ClosureResponse settle(@PathVariable Long id, @Valid @RequestBody SettleRequest request) {
        return service.settle(id, request);
    }
}
