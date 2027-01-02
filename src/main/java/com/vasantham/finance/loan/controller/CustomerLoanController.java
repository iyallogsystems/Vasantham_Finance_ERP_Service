package com.vasantham.finance.loan.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.vasantham.finance.loan.dto.CustomerStatement;
import com.vasantham.finance.loan.dto.CustomerLoan;
import com.vasantham.finance.loan.service.LoanReportService;
import com.vasantham.finance.loan.service.LoanService;

/** Customer URLs that return loan data. They live here so that customer/ never depends on loan/. */
@RestController
@RequestMapping("/api/customers/{customerId}")
public class CustomerLoanController {

    private final LoanService loans;
    private final LoanReportService reports;

    public CustomerLoanController(LoanService loans, LoanReportService reports) {
        this.loans = loans;
        this.reports = reports;
    }

    @GetMapping("/loans")
    public List<CustomerLoan> loans(@PathVariable Long customerId) {
        return loans.ofCustomer(customerId);
    }

    @GetMapping("/ledger")
    public CustomerStatement ledger(@PathVariable Long customerId) {
        return reports.statement(customerId);
    }

}
