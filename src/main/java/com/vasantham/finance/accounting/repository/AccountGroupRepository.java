package com.vasantham.finance.accounting.repository;

import com.vasantham.finance.accounting.entity.AccountGroup;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AccountGroupRepository extends JpaRepository<AccountGroup, Long> {

    List<AccountGroup> findAllByOrderById();

    Optional<AccountGroup> findByName(String name);
}
