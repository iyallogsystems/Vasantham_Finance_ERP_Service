package com.vasantham.finance.accounting.repository;

import com.vasantham.finance.accounting.dto.ClosingRow;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
public class YearClosingRepository {

    private final JdbcClient jdbc;

    public YearClosingRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Income, expense and drawings of a year that are not zero, per branch. */
    public List<ClosingRow> toClose(LocalDate start, LocalDate end) {
        return jdbc.sql("""
                        SELECT x.branch_id, l.id AS ledger_id, l.name AS ledger_name, g.side, l.is_active AS active, x.net
                          FROM (SELECT branch_id, ledger_id, SUM(debit - credit) AS net
                                  FROM ledger_daily_balance WHERE txn_date BETWEEN :start AND :end
                                 GROUP BY branch_id, ledger_id) x
                          JOIN ledger l        ON l.id = x.ledger_id
                          JOIN account_group g ON g.id = l.group_id
                         WHERE x.net <> 0 AND (g.side IN ('INCOME', 'EXPENSE') OR (l.code = 'DRAWINGS' AND l.is_system))
                         ORDER BY x.branch_id, g.id, l.name""")
                .param("start", start)
                .param("end", end)
                .query(ClosingRow.class)
                .list();
    }
}
