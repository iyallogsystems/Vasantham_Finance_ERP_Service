package com.vasantham.finance.common;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;
import java.time.ZoneId;

import jakarta.validation.Configuration;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import jakarta.validation.constraints.PastOrPresent;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class BusinessClockConfigTest {

    record Dated(@PastOrPresent LocalDate date) {}

    // Far ahead of and far behind UTC, so the result cannot come from the machine's own zone.
    @ParameterizedTest
    @ValueSource(strings = {"Asia/Kolkata", "Pacific/Kiritimati", "Pacific/Pago_Pago"})
    void acceptsTodayAndRejectsTomorrowInTheConfiguredZone(String zoneId) {
        ZoneId zone = ZoneId.of(zoneId);
        Configuration<?> configuration = Validation.byDefaultProvider().configure();
        new BusinessClockConfig().businessClockForValidation(zone).customize(configuration);
        LocalDate today = LocalDate.now(zone);

        try (ValidatorFactory factory = configuration.buildValidatorFactory()) {
            assertEquals(0, factory.getValidator().validate(new Dated(today)).size());
            assertEquals(1, factory.getValidator().validate(new Dated(today.plusDays(1))).size());
        }
    }
}
