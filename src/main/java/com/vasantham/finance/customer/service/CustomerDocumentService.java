package com.vasantham.finance.customer.service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.vasantham.finance.common.error.Exception.NotFoundException;
import com.vasantham.finance.common.security.CurrentUser;
import com.vasantham.finance.customer.dto.DocumentFile;
import com.vasantham.finance.customer.dto.DocumentResponse;
import com.vasantham.finance.customer.entity.Document;
import com.vasantham.finance.customer.enums.DocumentType;
import com.vasantham.finance.customer.enums.FileKind;
import com.vasantham.finance.customer.repository.DocumentRepository;
import com.vasantham.finance.customer.validator.CustomerDocumentValidator;

@Service
public class CustomerDocumentService {

    private final CustomerService customers;
    private final DocumentRepository documents;
    private final DocumentStorage storage;
    private final CustomerDocumentValidator validator;
    private final CurrentUser currentUser;

    public CustomerDocumentService(CustomerService customers, DocumentRepository documents,
                                   DocumentStorage storage, CustomerDocumentValidator validator,
                                   CurrentUser currentUser) {
        this.customers = customers;
        this.documents = documents;
        this.storage = storage;
        this.validator = validator;
        this.currentUser = currentUser;
    }

    public DocumentResponse upload(Long customerId, DocumentType type, MultipartFile file) {
        byte[] content = read(file);
        FileKind kind = validator.validate(type, content);
        Long userId = currentUser.requireId();
        customers.requireExists(customerId);

        String storageKey = storage.save(customerId, kind, content);
        try {
            // The repository runs its own transaction, so a failure here lets us remove the file.
            return DocumentResponse.from(documents.saveAndFlush(new Document(customerId, type,
                    safeName(file.getOriginalFilename()), storageKey, kind.contentType(), content.length, userId)));
        } catch (RuntimeException e) {
            storage.delete(storageKey);
            throw e;
        }
    }

    @Transactional(readOnly = true)
    public List<DocumentResponse> list(Long customerId) {
        customers.requireExists(customerId);
        return documents.findByCustomerIdOrderByIdDesc(customerId).stream().map(DocumentResponse::from).toList();
    }

    public DocumentFile open(Long customerId, Long documentId) {
        Document d = documents.findByIdAndCustomerId(documentId, customerId)
                .orElseThrow(() -> new NotFoundException("Document " + documentId + " not found"));
        return new DocumentFile(d.getFileName(), d.getContentType(), storage.load(d.getStorageKey()));
    }

    private static byte[] read(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read the upload", e);
        }
    }

    /** The original name is kept for display only: no folders, no control characters, at most 255 long. */
    private static String safeName(String original) {
        String name = original == null ? "" : original.replaceAll(".*[/\\\\]", "").replaceAll("\\p{Cntrl}", "").trim();
        if (name.isEmpty()) {
            return "file";
        }
        return name.length() > 255 ? name.substring(name.length() - 255) : name;
    }
}
