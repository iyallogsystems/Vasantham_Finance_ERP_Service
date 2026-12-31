package com.vasantham.finance.loan.repository;

import com.vasantham.finance.loan.entity.LoanInterestDateChange;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface LoanInterestDateChangeRepository extends JpaRepository<LoanInterestDateChange, Long> {

    List<LoanInterestDateChange> findByLoanIdInOrderByOldDate(Collection<Long> loanIds);
}
