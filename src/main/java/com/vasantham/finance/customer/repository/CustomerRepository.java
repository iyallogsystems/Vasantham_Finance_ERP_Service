package com.vasantham.finance.customer.repository;

import com.vasantham.finance.customer.entity.Customer;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CustomerRepository extends JpaRepository<Customer, Long> {

    /** A null filter is ignored. The name matches any part, in capital or small letters. */
    String FILTER = """
            WHERE (CAST(:phone AS varchar) IS NULL OR c.phone = CAST(:phone AS varchar))
              AND (CAST(:name AS varchar) IS NULL
                   OR position(lower(CAST(:name AS varchar)) IN lower(c.name)) > 0)""";

    @Query(nativeQuery = true,
            value = "SELECT c.* FROM customer c " + FILTER + " ORDER BY lower(c.name), c.id",
            countQuery = "SELECT count(*) FROM customer c " + FILTER)
    Page<Customer> search(@Param("name") String name, @Param("phone") String phone, Pageable page);
}
