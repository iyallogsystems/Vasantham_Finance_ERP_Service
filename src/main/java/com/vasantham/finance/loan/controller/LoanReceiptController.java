package com.vasantham.finance.loan.controller;

import com.vasantham.finance.loan.enums.CollectionType;
import com.vasantham.finance.loan.dto.DefaultChargeRequest;
import com.vasantham.finance.loan.dto.DefaultChargeResponse;
import com.vasantham.finance.loan.dto.InstalmentResponse;
import com.vasantham.finance.loan.dto.InterestDue;
import com.vasantham.finance.loan.dto.PendingInterest;
import com.vasantham.finance.loan.dto.ReceiptPreview;
import com.vasantham.finance.loan.dto.ReceiptRequest;
import com.vasantham.finance.loan.dto.ReceiptResponse;
import com.vasantham.finance.loan.dto.RepaymentPreview;
import com.vasantham.finance.loan.dto.RepaymentRequest;
import com.vasantham.finance.loan.service.LoanReceiptService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.YearMonth;
import java.util.List;

@RestController
@RequestMapping("/api/loans")
public class LoanReceiptController {

    private final LoanReceiptService service;

    public LoanReceiptController(LoanReceiptService service) {
        this.service = service;
    }

    /** Month as yyyy-MM. Without it, this month. */
    @GetMapping("/interest-due")
    public List<InterestDue> interestDue(@RequestParam(required = false) YearMonth month,
                                         @RequestParam(required = false) CollectionType collectionType) {
        return service.interestDue(month, collectionType);
    }

    @GetMapping("/pending-interest")
    public List<PendingInterest> pendingInterest(@RequestParam(required = false) CollectionType collectionType) {
        return service.pendingInterest(collectionType);
    }

    @PostMapping("/{id}/receipts/preview")
    public ReceiptPreview preview(@PathVariable Long id, @Valid @RequestBody ReceiptRequest request) {
        return service.preview(id, request);
    }

    @PostMapping("/{id}/receipts")
    @ResponseStatus(HttpStatus.CREATED)
    public ReceiptResponse collect(@PathVariable Long id, @Valid @RequestBody ReceiptRequest request) {
        return service.collect(id, request);
    }

    @PostMapping("/{id}/repayments/preview")
    public RepaymentPreview previewRepayment(@PathVariable Long id, @Valid @RequestBody RepaymentRequest request) {
        return service.previewRepayment(id, request);
    }

    @PostMapping("/{id}/repayments")
    @ResponseStatus(HttpStatus.CREATED)
    public ReceiptResponse repay(@PathVariable Long id, @Valid @RequestBody RepaymentRequest request) {
        return service.repay(id, request);
    }

    @GetMapping("/{id}/receipts")
    public List<ReceiptResponse> receipts(@PathVariable Long id) {
        return service.receipts(id);
    }

    @GetMapping("/{id}/instalments")
    public List<InstalmentResponse> instalments(@PathVariable Long id) {
        return service.instalments(id);
    }

    @PostMapping("/{id}/default-charges")
    @ResponseStatus(HttpStatus.CREATED)
    public DefaultChargeResponse addDefaultCharge(@PathVariable Long id,
                                                  @Valid @RequestBody DefaultChargeRequest request) {
        return service.addDefaultCharge(id, request);
    }

    @GetMapping("/{id}/default-charges")
    public List<DefaultChargeResponse> defaultCharges(@PathVariable Long id) {
        return service.defaultCharges(id);
    }
}
