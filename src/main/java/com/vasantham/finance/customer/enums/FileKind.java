package com.vasantham.finance.customer.enums;

import java.util.Arrays;
import java.util.Optional;

/** Allowed upload types, recognised by their first bytes and not by what the browser claims. */
public enum FileKind {
    JPEG("image/jpeg", ".jpg", new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF}),
    PNG("image/png", ".png", new byte[]{(byte) 0x89, 'P', 'N', 'G'}),
    PDF("application/pdf", ".pdf", new byte[]{'%', 'P', 'D', 'F'});

    private final String contentType;
    private final String extension;
    private final byte[] signature;

    FileKind(String contentType, String extension, byte[] signature) {
        this.contentType = contentType;
        this.extension = extension;
        this.signature = signature;
    }

    public static Optional<FileKind> of(byte[] content) {
        return Arrays.stream(values())
                .filter(k -> content.length >= k.signature.length
                        && Arrays.equals(content, 0, k.signature.length, k.signature, 0, k.signature.length))
                .findFirst();
    }

    public String contentType() { return contentType; }
    public String extension() { return extension; }
}
