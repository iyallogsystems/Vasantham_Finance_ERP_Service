package com.vasantham.finance.customer.repository;

import com.vasantham.finance.customer.entity.Document;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DocumentRepository extends JpaRepository<Document, Long> {

    List<Document> findByCustomerIdOrderByIdDesc(Long customerId);

    Optional<Document> findByIdAndCustomerId(Long id, Long customerId);
}
