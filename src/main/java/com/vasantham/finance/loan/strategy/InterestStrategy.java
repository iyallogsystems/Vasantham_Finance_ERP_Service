package com.vasantham.finance.loan.strategy;

import com.vasantham.finance.loan.enums.CollectionType;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

/**
 * How interest works for one type of loan. The default methods are the rule confirmed by the client:
 * interest is paid in advance, from one date to the same date next month, whatever the month's length.
 * A type with a different rule overrides them in its own class.
 */
public interface InterestStrategy {

    CollectionType type();

    /** Interest for one period on the principal left when it starts. */
    default BigDecimal interestFor(BigDecimal principal, BigDecimal monthlyRate) {
        return principal.multiply(monthlyRate).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
    }

    /**
     * Start of a period. Period 0 starts on the loan date and is cut from the loan when it is given.
     * A loan dated the 31st uses the last day of a shorter month.
     */
    default LocalDate periodStart(LocalDate loanDate, int period) {
        return loanDate.plusMonths(period);
    }
}
