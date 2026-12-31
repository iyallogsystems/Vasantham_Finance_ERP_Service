package com.vasantham.finance.accounting.repository;

import com.vasantham.finance.accounting.enums.VoucherType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;

/** Voucher numbers per branch, financial year and type. */
@Repository
public class VoucherSequenceRepository {

    private final JdbcClient jdbc;

    public VoucherSequenceRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public int next(Long branchId, Long fyId, VoucherType type) {
        return jdbc.sql("""
                        INSERT INTO voucher_sequence AS s (branch_id, fy_id, type, last_no)
                        VALUES (:branch, :fy, :type, 1)
                        ON CONFLICT (branch_id, fy_id, type) DO UPDATE SET last_no = s.last_no + 1
                        RETURNING last_no""")
                .param("branch", branchId)
                .param("fy", fyId)
                .param("type", type.name())
                .query(Integer.class)
                .single();
    }

    /** The last number given out in the year of this date, 0 if none. */
    public int last(Long branchId, LocalDate date, VoucherType type) {
        return jdbc.sql("""
                        SELECT s.last_no FROM voucher_sequence s JOIN financial_year y ON y.id = s.fy_id
                         WHERE s.branch_id = :branch AND s.type = :type
                           AND :date BETWEEN y.start_date AND y.end_date""")
                .param("branch", branchId)
                .param("type", type.name())
                .param("date", date)
                .query(Integer.class)
                .optional().orElse(0);
    }
}
