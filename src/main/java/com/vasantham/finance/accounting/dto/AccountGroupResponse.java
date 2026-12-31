package com.vasantham.finance.accounting.dto;

import com.vasantham.finance.accounting.entity.AccountGroup;
import com.vasantham.finance.accounting.enums.AccountSide;
import com.vasantham.finance.accounting.enums.NormalBalance;

public record AccountGroupResponse(Long id, String name, AccountSide side, NormalBalance normalBalance,
                                   boolean cashBank) {

    public static AccountGroupResponse from(AccountGroup g) {
        return new AccountGroupResponse(g.getId(), g.getName(), g.getSide(), g.getNormalBalance(), g.isCashBank());
    }
}
