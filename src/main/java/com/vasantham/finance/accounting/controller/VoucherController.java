package com.vasantham.finance.accounting.controller;

import com.vasantham.finance.accounting.dto.CancelRequest;
import com.vasantham.finance.accounting.dto.VoucherDetail;
import com.vasantham.finance.accounting.dto.VoucherFilter;
import com.vasantham.finance.accounting.dto.VoucherRequest;
import com.vasantham.finance.accounting.dto.VoucherSummary;
import com.vasantham.finance.accounting.enums.VoucherType;
import com.vasantham.finance.accounting.service.VoucherService;
import com.vasantham.finance.common.dto.PageResponse;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/accounting/vouchers")
public class VoucherController {

    private final VoucherService service;

    public VoucherController(VoucherService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public VoucherDetail create(@Valid @RequestBody VoucherRequest request) {
        return service.create(request);
    }

    @GetMapping
    public PageResponse<VoucherSummary> search(VoucherFilter filter, Pageable page) {
        return service.search(filter, page);
    }

    @GetMapping("/next-number")
    public int nextNumber(@RequestParam VoucherType type, @RequestParam(required = false) LocalDate date,
                          @RequestParam(required = false) Long branchId) {
        return service.nextNumber(type, date, branchId);
    }

    @GetMapping("/{id}")
    public VoucherDetail get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping("/{id}/cancel")
    public VoucherDetail cancel(@PathVariable Long id, @Valid @RequestBody CancelRequest request) {
        return service.cancel(id, request.reason());
    }
}
