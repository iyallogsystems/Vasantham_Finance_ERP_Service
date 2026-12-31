package com.vasantham.finance.loan.strategy;

import com.vasantham.finance.loan.dto.LoanPosition;
import com.vasantham.finance.loan.dto.PaymentSplit;
import com.vasantham.finance.loan.enums.PaymentPart;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;

/** Divides money over what is owed, in the order set in application.yml. */
@Component
public class PaymentSplitter {

    private final LoanRuleProperties rules;

    public PaymentSplitter(LoanRuleProperties rules) {
        this.rules = rules;
    }

    /** Never touches the principal: money above what is pending is interest paid in advance. */
    public PaymentSplit forDue(BigDecimal amount, LoanPosition owed) {
        PaymentSplit pending = split(amount, owed, rules.dueOrder());
        return new PaymentSplit(pending.defaultAmount(), pending.interest().add(amount.subtract(pending.total())),
                BigDecimal.ZERO);
    }

    public PaymentSplit forSettlement(BigDecimal amount, LoanPosition owed) {
        return split(amount, owed, rules.settlementOrder());
    }

    private static PaymentSplit split(BigDecimal amount, LoanPosition owed, Set<PaymentPart> order) {
        Map<PaymentPart, BigDecimal> paid = new EnumMap<>(PaymentPart.class);
        BigDecimal left = amount;
        for (PaymentPart part : order) {
            BigDecimal due = switch (part) {
                case DEFAULT -> owed.defaultAmount();
                case INTEREST -> owed.interest();
                case PRINCIPAL -> owed.principal();
            };
            BigDecimal take = left.min(due);
            paid.put(part, take);
            left = left.subtract(take);
        }
        return new PaymentSplit(paid.get(PaymentPart.DEFAULT), paid.get(PaymentPart.INTEREST),
                paid.getOrDefault(PaymentPart.PRINCIPAL, BigDecimal.ZERO));
    }
}
