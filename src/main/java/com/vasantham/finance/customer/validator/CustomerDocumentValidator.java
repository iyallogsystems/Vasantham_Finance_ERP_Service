package com.vasantham.finance.customer.validator;

import com.vasantham.finance.common.error.BusinessException;
import com.vasantham.finance.customer.enums.DocumentType;
import com.vasantham.finance.customer.enums.FileKind;
import org.springframework.stereotype.Component;

/** Checks an upload before anything is written to disk or to the database. */
@Component
public class CustomerDocumentValidator {

    /** Returns the real file type. */
    public FileKind validate(DocumentType type, byte[] content) {
        if (type == DocumentType.PLEDGE) {
            throw BusinessException.invalid("Pledge documents belong to a loan, not to the customer");
        }
        if (content.length == 0) {
            throw BusinessException.invalid("The file is empty");
        }
        return FileKind.of(content)
                .orElseThrow(() -> BusinessException.invalid("Only JPEG, PNG or PDF files are accepted"));
    }
}
