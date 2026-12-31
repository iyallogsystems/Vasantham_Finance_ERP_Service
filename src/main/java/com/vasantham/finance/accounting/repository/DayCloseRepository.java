package com.vasantham.finance.accounting.repository;

import com.vasantham.finance.accounting.entity.DayClose;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Optional;

public interface DayCloseRepository extends JpaRepository<DayClose, Long> {

    Optional<DayClose> findByLedgerIdAndCloseDate(Long ledgerId, LocalDate closeDate);

    @Query("SELECT d FROM DayClose d WHERE d.ledgerId = :ledgerId ORDER BY d.closeDate DESC")
    Page<DayClose> findHistory(@Param("ledgerId") Long ledgerId, Pageable page);
}
