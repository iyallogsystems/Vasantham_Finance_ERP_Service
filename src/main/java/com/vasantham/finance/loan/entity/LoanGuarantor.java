package com.vasantham.finance.loan.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "loan_guarantor")
public class LoanGuarantor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "loan_id", nullable = false, updatable = false)
    private Long loanId;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "phone", length = 10)
    private String phone;

    @Column(name = "relationship", length = 50)
    private String relationship;

    protected LoanGuarantor() {
    }

    public LoanGuarantor(Long loanId, String name, String phone, String relationship) {
        this.loanId = loanId;
        this.name = name;
        this.phone = phone;
        this.relationship = relationship;
    }

    public Long getId() { return id; }
    public Long getLoanId() { return loanId; }
    public String getName() { return name; }
    public String getPhone() { return phone; }
    public String getRelationship() { return relationship; }
}
