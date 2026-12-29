package com.vasantham.finance.loan.repository;

import com.vasantham.finance.loan.entity.LoanGuarantor;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LoanGuarantorRepository extends JpaRepository<LoanGuarantor, Long> {

    List<LoanGuarantor> findByLoanIdOrderById(Long loanId);
}
