package com.vasantham.finance.customer.service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

import com.vasantham.finance.common.config.FinanceProperties;
import com.vasantham.finance.common.error.Exception.NotFoundException;
import com.vasantham.finance.customer.enums.FileKind;

/** Keeps card files in the storage folder. File names on disk are generated, never taken from the user. */
@Component
public class DocumentStorage {

    private final Path root;

    public DocumentStorage(FinanceProperties properties) {
        this.root = Path.of(properties.documents().storagePath()).toAbsolutePath().normalize();
    }

    /** Saves the file and returns its storage key. */
    public String save(Long customerId, FileKind kind, byte[] content) {
        String key = "customers/" + customerId + "/" + UUID.randomUUID() + kind.extension();
        Path target = resolve(key);
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, content);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not save the file", e);
        }
        return key;
    }

    public Resource load(String key) {
        Path file = resolve(key);
        if (!Files.isRegularFile(file)) {
            throw new NotFoundException("The file is missing from the storage folder");
        }
        return new FileSystemResource(file);
    }

    public void delete(String key) {
        try {
            Files.deleteIfExists(resolve(key));
        } catch (IOException e) {
            throw new UncheckedIOException("Could not delete the file", e);
        }
    }

    private Path resolve(String key) {
        Path path = root.resolve(key).normalize();
        if (!path.startsWith(root)) {
            throw new IllegalStateException("Storage key points outside the storage folder");
        }
        return path;
    }
}
