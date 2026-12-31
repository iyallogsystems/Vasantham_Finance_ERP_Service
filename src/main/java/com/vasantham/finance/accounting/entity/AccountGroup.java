package com.vasantham.finance.accounting.entity;

import com.vasantham.finance.accounting.enums.AccountSide;
import com.vasantham.finance.accounting.enums.NormalBalance;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Seeded groups. The constants are the names that the database rules and screens rely on. */
@Entity
@Table(name = "account_group")
public class AccountGroup {

    public static final String CASH = "Cash-in-hand";
    public static final String BANK = "Bank Accounts";
    public static final String LOANS = "Loans & Advances (Asset)";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "side", nullable = false, length = 10)
    private AccountSide side;

    @Enumerated(EnumType.STRING)
    @Column(name = "normal_balance", nullable = false, length = 2)
    private NormalBalance normalBalance;

    @Column(name = "is_cash_bank", nullable = false)
    private boolean cashBank;

    protected AccountGroup() {
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public AccountSide getSide() { return side; }
    public NormalBalance getNormalBalance() { return normalBalance; }
    public boolean isCashBank() { return cashBank; }
}
