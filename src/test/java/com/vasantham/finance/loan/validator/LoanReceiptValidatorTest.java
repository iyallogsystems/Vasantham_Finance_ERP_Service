package com.vasantham.finance.loan.validator;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import com.vasantham.finance.common.error.Exception.BusinessException;
import com.vasantham.finance.loan.dto.LoanPosition;

class LoanReceiptValidatorTest {

    private final LoanReceiptValidator validator = new LoanReceiptValidator();

    @Test
    void unpaidDefaultCanReachTheRemainingPrincipal() {
        assertDoesNotThrow(() -> check("99850.00", "150.00"));
    }

    @Test
    void unpaidDefaultCannotPassTheRemainingPrincipal() {
        BusinessException e = assertThrows(BusinessException.class, () -> check("99850.01", "150.00"));
        assertEquals(HttpStatus.BAD_REQUEST, e.status());
        assertTrue(e.getMessage().contains("at most 99850.00"));
    }

    @Test
    void noDefaultFitsWhenThePendingOneIsAlreadyAboveThePrincipal() {
        assertTrue(assertThrows(BusinessException.class, () -> check("0.01", "100000.01"))
                .getMessage().contains("at most 0"));
    }

    private void check(String amount, String pendingDefault) {
        validator.validateDefaultCharge(new BigDecimal(amount), new LoanPosition(new BigDecimal("100000.00"),
                BigDecimal.ZERO, new BigDecimal(pendingDefault), 0, LocalDate.parse("2027-01-26"), BigDecimal.ZERO,
                BigDecimal.ZERO, new BigDecimal("2000.00"), null));
    }
}
