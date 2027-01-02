package com.vasantham.finance.loan.repository;

import com.vasantham.finance.loan.entity.LoanDefaultCharge;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface LoanDefaultChargeRepository extends JpaRepository<LoanDefaultCharge, Long> {

    List<LoanDefaultCharge> findByLoanIdIn(Collection<Long> loanIds);

    List<LoanDefaultCharge> findByLoanIdOrderById(Long loanId);
}
