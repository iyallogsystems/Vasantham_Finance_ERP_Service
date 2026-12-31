package com.vasantham.finance.accounting.controller;

import com.vasantham.finance.accounting.dto.BalanceSheet;
import com.vasantham.finance.accounting.dto.Book;
import com.vasantham.finance.accounting.dto.CashPosition;
import com.vasantham.finance.accounting.dto.MonthlyReport;
import com.vasantham.finance.accounting.dto.ProfitLoss;
import com.vasantham.finance.accounting.dto.TrialBalance;
import com.vasantham.finance.accounting.dto.VoucherDetail;
import com.vasantham.finance.accounting.enums.BookType;
import com.vasantham.finance.accounting.service.AccountingReportService;
import com.vasantham.finance.common.dto.PageResponse;
import org.springframework.data.domain.Pageable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.YearMonth;

@RestController
@RequestMapping("/api/accounting/reports")
public class AccountingReportController {

    private final AccountingReportService service;

    public AccountingReportController(AccountingReportService service) {
        this.service = service;
    }

    @GetMapping("/trial-balance")
    public TrialBalance trialBalance(@RequestParam(required = false) LocalDate asOn,
                                     @RequestParam(defaultValue = "true") boolean includeClosing,
                                     @RequestParam(required = false) Long branchId) {
        return service.trialBalance(asOn, includeClosing, branchId);
    }

    @GetMapping("/balance-sheet")
    public BalanceSheet balanceSheet(@RequestParam(required = false) LocalDate asOn,
                                     @RequestParam(required = false) Long branchId) {
        return service.balanceSheet(asOn, branchId);
    }

    @GetMapping("/profit-loss")
    public ProfitLoss profitLoss(@RequestParam(required = false) LocalDate from,
                                 @RequestParam(required = false) LocalDate to,
                                 @RequestParam(required = false) Long branchId) {
        return service.profitLoss(from, to, branchId);
    }

    @GetMapping("/day-book")
    public PageResponse<VoucherDetail> dayBook(@RequestParam(required = false) LocalDate from,
                                               @RequestParam(required = false) LocalDate to,
                                               @RequestParam(required = false) Long branchId, Pageable page) {
        return service.dayBook(from, to, branchId, page);
    }

    @GetMapping("/books/{type}")
    public Book book(@PathVariable BookType type, @RequestParam(required = false) Long ledgerId,
                     @RequestParam(required = false) LocalDate from, @RequestParam(required = false) LocalDate to,
                     @RequestParam(required = false) Long branchId, Pageable page) {
        return service.book(type, ledgerId, from, to, branchId, page);
    }

    @GetMapping("/cash-position")
    public CashPosition cashPosition(@RequestParam(required = false) LocalDate from,
                                     @RequestParam(required = false) LocalDate to,
                                     @RequestParam(required = false) Long branchId) {
        return service.cashPosition(from, to, branchId);
    }

    /** Months as yyyy-MM. */
    @GetMapping("/monthly")
    public MonthlyReport monthly(@RequestParam(required = false) YearMonth from,
                                 @RequestParam(required = false) YearMonth to,
                                 @RequestParam(required = false) Long branchId) {
        return service.monthly(from, to, branchId);
    }
}
