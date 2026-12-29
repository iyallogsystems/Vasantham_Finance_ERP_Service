package com.vasantham.finance.loan.strategy;

import com.vasantham.finance.loan.enums.CollectionType;
import org.springframework.stereotype.Component;

/** To be confirmed with the client: daily loans use the monthly rule for now. */
@Component
public class DailyInterestStrategy implements InterestStrategy {

    @Override
    public CollectionType type() {
        return CollectionType.DAILY;
    }
}
