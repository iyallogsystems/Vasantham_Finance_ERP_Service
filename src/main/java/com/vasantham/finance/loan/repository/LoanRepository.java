package com.vasantham.finance.loan.repository;

import com.vasantham.finance.loan.dto.LoanRow;
import com.vasantham.finance.loan.dto.StatusTotal;
import com.vasantham.finance.loan.entity.Loan;
import com.vasantham.finance.loan.enums.CollectionType;
import com.vasantham.finance.loan.enums.LoanStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface LoanRepository extends JpaRepository<Loan, Long> {

    /** Filters shared by the loan list and its count. A null filter is ignored. */
    String SEARCH = """
            FROM Loan l JOIN Customer c ON c.id = l.customerId
                        LEFT JOIN LoanClosure cl ON cl.loanId = l.id
            WHERE (:status IS NULL OR l.status = :status)
              AND (:type IS NULL OR l.collectionType = :type)
              AND (:customerId IS NULL OR l.customerId = :customerId)
              AND (:amount IS NULL OR l.principalAmount = :amount)
              AND (:rate IS NULL OR l.monthlyRate = :rate)
              AND (CAST(:loanDate AS LocalDate) IS NULL OR l.loanDate = :loanDate)
              AND (CAST(:closedDate AS LocalDate) IS NULL OR cl.closedDate = :closedDate)
              AND (CAST(:name AS String) IS NULL OR locate(lower(CAST(:name AS String)), lower(c.name)) > 0)
              AND (CAST(:phone AS String) IS NULL OR locate(CAST(:phone AS String), c.phone) > 0)
            """;

    /**
     * Use this for every change to a loan or its receipts, charges and pledges. It raises the loan's version, so
     * when two PCs save at the same moment the second one fails instead of saving twice.
     */
    @Lock(LockModeType.OPTIMISTIC_FORCE_INCREMENT)
    @Query("SELECT l FROM Loan l WHERE l.id = :id")
    Optional<Loan> findForChange(@Param("id") Long id);

    @Query(value = "SELECT new com.vasantham.finance.loan.dto.LoanRow(l, c.name, c.phone, cl.closedDate) " + SEARCH
            + " ORDER BY l.loanNo DESC",
            countQuery = "SELECT count(l) " + SEARCH)
    Page<LoanRow> search(@Param("status") LoanStatus status, @Param("type") CollectionType type,
                         @Param("customerId") Long customerId, @Param("name") String name,
                         @Param("phone") String phone, @Param("amount") BigDecimal amount,
                         @Param("rate") BigDecimal rate, @Param("loanDate") LocalDate loanDate,
                         @Param("closedDate") LocalDate closedDate, Pageable page);

    default List<LoanRow> findActive(CollectionType type) {
        return search(LoanStatus.ACTIVE, type, null, null, null, null, null, null, null, Pageable.unpaged())
                .getContent();
    }

    default List<LoanRow> findOfCustomer(Long customerId) {
        return search(null, null, customerId, null, null, null, null, null, null, Pageable.unpaged()).getContent();
    }

    @Query("""
            SELECT new com.vasantham.finance.loan.dto.StatusTotal(l.status, count(l), sum(l.principalAmount))
            FROM Loan l WHERE (:type IS NULL OR l.collectionType = :type) GROUP BY l.status""")
    List<StatusTotal> totalsByStatus(@Param("type") CollectionType type);

    @Query(value = "SELECT nextval('loan_no_seq')", nativeQuery = true)
    int nextLoanNo();

    @Query(value = "SELECT id FROM branch WHERE code = :code AND is_active", nativeQuery = true)
    Optional<Long> findBranchId(@Param("code") String code);
}
