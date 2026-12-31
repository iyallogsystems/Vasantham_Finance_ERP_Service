package com.vasantham.finance.accounting.repository;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Locks branches, so vouchers of one branch are posted one after another. A loan action posts two or three
 * vouchers; without this, two of them could wait for each other's ledgers and numbers for ever.
 */
@Repository
public class BranchRepository {

    private final JdbcClient jdbc;

    public BranchRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** False if there is no such active branch. The lock lasts until the transaction ends. */
    public boolean lock(Long branchId) {
        return jdbc.sql("SELECT id FROM branch WHERE id = :id AND is_active FOR NO KEY UPDATE")
                .param("id", branchId)
                .query(Long.class)
                .optional().isPresent();
    }

    public void lockAll() {
        jdbc.sql("SELECT id FROM branch ORDER BY id FOR NO KEY UPDATE").query(Long.class).list();
    }
}
