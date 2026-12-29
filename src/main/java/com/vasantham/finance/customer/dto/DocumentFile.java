package com.vasantham.finance.customer.dto;

import org.springframework.core.io.Resource;

/** A stored file, ready to send to the browser. */
public record DocumentFile(String fileName, String contentType, Resource content) {
}
