package com.vasantham.finance.loan.strategy;

import com.vasantham.finance.loan.enums.CollectionType;
import org.springframework.stereotype.Component;

/** The confirmed rule, unchanged. */
@Component
public class MonthlyInterestStrategy implements InterestStrategy {

    @Override
    public CollectionType type() {
        return CollectionType.MONTHLY;
    }
}
