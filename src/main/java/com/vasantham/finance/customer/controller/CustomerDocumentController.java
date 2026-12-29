package com.vasantham.finance.customer.controller;

import com.vasantham.finance.customer.enums.DocumentType;
import com.vasantham.finance.customer.dto.DocumentFile;
import com.vasantham.finance.customer.dto.DocumentResponse;
import com.vasantham.finance.customer.service.CustomerDocumentService;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api/customers/{customerId}/documents")
public class CustomerDocumentController {

    private final CustomerDocumentService service;

    public CustomerDocumentController(CustomerDocumentService service) {
        this.service = service;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public DocumentResponse upload(@PathVariable Long customerId,
                                   @RequestParam DocumentType docType,
                                   @RequestPart MultipartFile file) {
        return service.upload(customerId, docType, file);
    }

    @GetMapping
    public List<DocumentResponse> list(@PathVariable Long customerId) {
        return service.list(customerId);
    }

    @GetMapping("/{documentId}")
    public ResponseEntity<Resource> open(@PathVariable Long customerId, @PathVariable Long documentId) {
        DocumentFile file = service.open(customerId, documentId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.contentType()))
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline()
                        .filename(file.fileName(), StandardCharsets.UTF_8).build().toString())
                .body(file.content());
    }
}
