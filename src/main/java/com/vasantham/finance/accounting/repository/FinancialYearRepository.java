package com.vasantham.finance.accounting.repository;

import com.vasantham.finance.accounting.entity.FinancialYear;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface FinancialYearRepository extends JpaRepository<FinancialYear, Long> {

    List<FinancialYear> findAllByOrderByStartDateDesc();

    @Query("SELECT y FROM FinancialYear y WHERE :date BETWEEN y.startDate AND y.endDate")
    Optional<FinancialYear> findCovering(@Param("date") LocalDate date);

    /** Does nothing when the year is already there. */
    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO financial_year (code, start_date, end_date) VALUES (:code, :start, :end)
            ON CONFLICT DO NOTHING""")
    void createIfMissing(@Param("code") String code, @Param("start") LocalDate start, @Param("end") LocalDate end);

    @Query("SELECT max(y.endDate) FROM FinancialYear y WHERE y.closed = true")
    Optional<LocalDate> findLastClosedDate();

    @Query("SELECT y.code FROM FinancialYear y WHERE y.closed = false AND y.startDate < :start ORDER BY y.startDate")
    List<String> findOpenYearsBefore(@Param("start") LocalDate start);
}
