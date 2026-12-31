package com.vasantham.finance.customer.service;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.vasantham.finance.common.audit.AuditLog;
import com.vasantham.finance.common.crypto.FieldCipher;
import com.vasantham.finance.common.dto.PageResponse;
import com.vasantham.finance.common.error.Exception.NotFoundException;
import com.vasantham.finance.customer.dto.CustomerRequest;
import com.vasantham.finance.customer.dto.CustomerResponse;
import com.vasantham.finance.customer.dto.IdentityResponse;
import com.vasantham.finance.customer.entity.Customer;
import com.vasantham.finance.customer.repository.CustomerRepository;

@Service
@Transactional(readOnly = true)
public class CustomerService {

    private final CustomerRepository customers;
    private final FieldCipher cipher;
    private final AuditLog auditLog;

    public CustomerService(CustomerRepository customers, FieldCipher cipher, AuditLog auditLog) {
        this.customers = customers;
        this.cipher = cipher;
        this.auditLog = auditLog;
    }

    @Transactional
    public CustomerResponse create(CustomerRequest request) {
        Customer customer = new Customer(request.name().trim(), request.phone(), trimToNull(request.address()));
        applyIdentity(customer, request);
        return CustomerResponse.from(customers.saveAndFlush(customer));
    }

    @Transactional
    public CustomerResponse update(Long id, CustomerRequest request) {
        Customer customer = find(id);
        Map<String, Object> before = contactDetails(customer);
        customer.changeDetails(request.name().trim(), request.phone(), trimToNull(request.address()));
        applyIdentity(customer, request);
        Map<String, Object> after = contactDetails(customer);
        if (!Objects.equals(before, after)) {
            auditLog.record("customer", id, "CONTACT_CHANGED", before, after);
        }
        return CustomerResponse.from(customer);
    }

    public CustomerResponse get(Long id) {
        return CustomerResponse.from(find(id));
    }

    public PageResponse<CustomerResponse> search(String name, String phone, Pageable page) {
        // The order is fixed in the query, so any sort sent by the caller is dropped.
        return PageResponse.of(customers.search(trimToNull(name), trimToNull(phone),
                PageRequest.of(page.getPageNumber(), page.getPageSize())), CustomerResponse::from);
    }

    public IdentityResponse identity(Long id) {
        Customer c = find(id);
        return new IdentityResponse(decrypt(c.getAadhaarNoEnc()), decrypt(c.getPanNoEnc()));
    }

    /** For other modules: the customer, or a 404. */
    public Customer find(Long id) {
        return customers.findById(id).orElseThrow(() -> notFound(id));
    }

    /** For other modules: a cheap check that does not load the customer. */
    public void requireExists(Long id) {
        if (!customers.existsById(id)) {
            throw notFound(id);
        }
    }

    private static NotFoundException notFound(Long id) {
        return new NotFoundException("Customer " + id + " not found");
    }

    private void applyIdentity(Customer customer, CustomerRequest request) {
        if (request.aadhaarNo() != null) {
            customer.setAadhaar(cipher.encrypt(request.aadhaarNo()), last4(request.aadhaarNo()));
        }
        if (request.panNo() != null) {
            customer.setPan(cipher.encrypt(request.panNo()), last4(request.panNo()));
        }
    }

    private String decrypt(String encrypted) {
        return encrypted == null ? null : cipher.decrypt(encrypted);
    }

    private static Map<String, Object> contactDetails(Customer c) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("name", c.getName());
        details.put("phone", c.getPhone());
        details.put("address", c.getAddress());
        return details;
    }

    private static String last4(String value) {
        return value.substring(value.length() - 4);
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
