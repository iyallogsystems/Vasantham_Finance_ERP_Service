package com.vasantham.finance.customer.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import java.time.OffsetDateTime;

@Entity
@Table(name = "customer")
public class Customer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Set by the database default. */
    @Generated(event = EventType.INSERT)
    @Column(name = "customer_code", insertable = false, updatable = false)
    private String customerCode;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "phone", nullable = false, length = 10)
    private String phone;

    @Column(name = "address", length = 300)
    private String address;

    @Column(name = "aadhaar_no_enc")
    private String aadhaarNoEnc;

    @Column(name = "aadhaar_last4", length = 4)
    private String aadhaarLast4;

    @Column(name = "pan_no_enc")
    private String panNoEnc;

    @Column(name = "pan_last4", length = 4)
    private String panLast4;

    @Generated(event = EventType.INSERT)
    @Column(name = "created_at", insertable = false, updatable = false)
    private OffsetDateTime createdAt;

    protected Customer() {
    }

    public Customer(String name, String phone, String address) {
        changeDetails(name, phone, address);
    }

    public void changeDetails(String name, String phone, String address) {
        this.name = name;
        this.phone = phone;
        this.address = address;
    }

    public void setAadhaar(String encrypted, String last4) {
        this.aadhaarNoEnc = encrypted;
        this.aadhaarLast4 = last4;
    }

    public void setPan(String encrypted, String last4) {
        this.panNoEnc = encrypted;
        this.panLast4 = last4;
    }

    public Long getId() { return id; }
    public String getCustomerCode() { return customerCode; }
    public String getName() { return name; }
    public String getPhone() { return phone; }
    public String getAddress() { return address; }
    public String getAadhaarNoEnc() { return aadhaarNoEnc; }
    public String getAadhaarLast4() { return aadhaarLast4; }
    public String getPanNoEnc() { return panNoEnc; }
    public String getPanLast4() { return panLast4; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
}
