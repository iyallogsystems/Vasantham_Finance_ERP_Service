package com.vasantham.finance.loan.repository;

import com.vasantham.finance.loan.entity.LoanInterestAccrual;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LoanInterestAccrualRepository extends JpaRepository<LoanInterestAccrual, LoanInterestAccrual.Key> {
}
