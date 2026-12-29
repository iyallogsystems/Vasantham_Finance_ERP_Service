package com.vasantham.finance.loan.repository;

import com.vasantham.finance.loan.entity.LoanInstalment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LoanInstalmentRepository extends JpaRepository<LoanInstalment, Long> {

    List<LoanInstalment> findByLoanIdOrderByInstalmentNo(Long loanId);
}
