package com.vasantham.finance.loan.strategy;

import com.vasantham.finance.loan.enums.PaymentPart;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.util.Set;

/** Loan rules kept in application.yml until the client confirms them. The order of each set matters. */
@Validated
@ConfigurationProperties("finance.loan")
public record LoanRuleProperties(
        @NotBlank String branchCode,
        @Min(1) @Max(12) int financialYearStartMonth,
        @Size(min = 2, max = 2, message = "must list DEFAULT and INTEREST") Set<PaymentPart> dueOrder,
        @Size(min = 3, max = 3, message = "must list DEFAULT, INTEREST and PRINCIPAL") Set<PaymentPart> settlementOrder
) {

    public LoanRuleProperties {
        if (dueOrder != null && dueOrder.contains(PaymentPart.PRINCIPAL)) {
            throw new IllegalArgumentException("due-order cannot contain PRINCIPAL: a due never reduces the principal");
        }
    }
}
