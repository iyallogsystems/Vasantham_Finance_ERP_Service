package com.vasantham.finance.common;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.validation.autoconfigure.ValidationConfigurationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Makes date rules such as {@code @PastOrPresent} use the business time zone ({@code app.time-zone}), not the server's. */
@Configuration(proxyBeanMethods = false)
public class BusinessClockConfig {

    @Bean
    ValidationConfigurationCustomizer businessClockForValidation(@Value("${app.time-zone}") ZoneId zone) {
        return configuration -> configuration.clockProvider(() -> Clock.system(zone));
    }
}
