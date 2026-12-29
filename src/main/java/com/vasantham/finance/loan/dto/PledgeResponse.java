package com.vasantham.finance.loan.dto;

import com.vasantham.finance.loan.entity.LoanPledge;
import com.vasantham.finance.loan.enums.PledgeItemType;
import com.vasantham.finance.loan.enums.PledgeStatus;

import java.math.BigDecimal;
import java.time.LocalDate;

public record PledgeResponse(Long id, PledgeItemType itemType, String description, String referenceNo,
                             BigDecimal estimatedValue, LocalDate receivedDate, PledgeStatus status,
                             LocalDate returnedDate, String returnedTo) {

    public static PledgeResponse from(LoanPledge p) {
        return new PledgeResponse(p.getId(), p.getItemType(), p.getDescription(), p.getReferenceNo(),
                p.getEstimatedValue(), p.getReceivedDate(), p.getStatus(), p.getReturnedDate(), p.getReturnedTo());
    }
}
