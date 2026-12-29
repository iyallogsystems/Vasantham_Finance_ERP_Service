package com.vasantham.finance.common.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.ZoneId;
import java.util.List;

/** Shared settings under "finance" in the yml files. A wrong or missing value stops the start-up. */
@Validated
@ConfigurationProperties("finance")
public record FinanceProperties(
        @NotNull ZoneId timeZone,
        @Valid @NotNull Documents documents,
        @Valid @NotNull Cors cors,
        Security security
) {

    public record Documents(@NotBlank String storagePath) {
    }

    public record Cors(@NotEmpty List<String> allowedOrigins) {
    }

    public record Security(Long defaultUserId) {
    }
}
