package com.vasantham.finance.loan.repository;

import com.vasantham.finance.loan.entity.LoanReceipt;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface LoanReceiptRepository extends JpaRepository<LoanReceipt, Long> {

    /** Receipts whose voucher is not cancelled, oldest first. The voucher table is only read. */
    @Query(nativeQuery = true, value = """
            SELECT r.* FROM loan_receipt r
              JOIN voucher v ON v.id = r.voucher_id
             WHERE v.status <> 'CANCELLED' AND r.loan_id IN (:loanIds)
             ORDER BY r.receipt_date, r.id""")
    List<LoanReceipt> findLive(@Param("loanIds") Collection<Long> loanIds);
}
