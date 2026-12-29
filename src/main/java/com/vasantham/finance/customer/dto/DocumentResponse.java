package com.vasantham.finance.customer.dto;

import com.vasantham.finance.customer.entity.Document;
import com.vasantham.finance.customer.enums.DocumentType;

import java.time.OffsetDateTime;

public record DocumentResponse(Long id, DocumentType docType, String fileName, String contentType,
                               long fileSize, OffsetDateTime uploadedAt) {

    public static DocumentResponse from(Document d) {
        return new DocumentResponse(d.getId(), d.getDocType(), d.getFileName(), d.getContentType(),
                d.getFileSize(), d.getUploadedAt());
    }
}
