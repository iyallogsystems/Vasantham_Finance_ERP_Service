package com.vasantham.finance.loan.controller;

import com.vasantham.finance.loan.enums.CollectionType;
import com.vasantham.finance.loan.dto.Dashboard;
import com.vasantham.finance.loan.dto.InterestBalance;
import com.vasantham.finance.loan.dto.PrincipalBalance;
import com.vasantham.finance.loan.service.LoanReportService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/loans")
public class LoanReportController {

    private final LoanReportService service;

    public LoanReportController(LoanReportService service) {
        this.service = service;
    }

    @GetMapping("/dashboard")
    public Dashboard dashboard(@RequestParam(required = false) CollectionType collectionType) {
        return service.dashboard(collectionType);
    }

    @GetMapping("/reports/principal-balance")
    public List<PrincipalBalance> principalBalance(@RequestParam(required = false) CollectionType collectionType) {
        return service.principalBalance(collectionType);
    }

    @GetMapping("/reports/balance-sheet")
    public List<InterestBalance> balanceSheet(@RequestParam(required = false) CollectionType collectionType) {
        return service.balanceSheet(collectionType);
    }
}
