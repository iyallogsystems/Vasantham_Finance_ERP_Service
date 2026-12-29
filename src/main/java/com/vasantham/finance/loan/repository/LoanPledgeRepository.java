package com.vasantham.finance.loan.repository;

import com.vasantham.finance.loan.entity.LoanPledge;
import com.vasantham.finance.loan.enums.PledgeStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface LoanPledgeRepository extends JpaRepository<LoanPledge, Long> {

    List<LoanPledge> findByLoanIdOrderById(Long loanId);

    Optional<LoanPledge> findByIdAndLoanId(Long id, Long loanId);

    boolean existsByLoanIdAndStatus(Long loanId, PledgeStatus status);
}
