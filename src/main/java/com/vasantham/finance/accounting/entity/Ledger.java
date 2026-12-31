package com.vasantham.finance.accounting.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Never deleted: an unused ledger is made inactive. The database adds its balance row. */
@Entity
@Table(name = "ledger")
public class Ledger {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "group_id", nullable = false, updatable = false)
    private Long groupId;

    /** Null = used by the whole company. */
    @Column(name = "branch_id", updatable = false)
    private Long branchId;

    @Column(name = "code", nullable = false, updatable = false, length = 30)
    private String code;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Column(name = "is_system", nullable = false, updatable = false)
    private boolean system;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    protected Ledger() {
    }

    public Ledger(Long groupId, Long branchId, String code, String name) {
        this.groupId = groupId;
        this.branchId = branchId;
        this.code = code;
        this.name = name;
    }

    public void change(String newName, boolean newActive) {
        this.name = newName;
        this.active = newActive;
    }

    public Long getId() { return id; }
    public Long getGroupId() { return groupId; }
    public Long getBranchId() { return branchId; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public boolean isSystem() { return system; }
    public boolean isActive() { return active; }
}
