package com.vasantham.finance.accounting.repository;

import com.vasantham.finance.accounting.dto.LedgerFacts;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The two stored balance tables. The database does not keep them up to date: they change only here, in the same
 * transaction as the voucher, and always from the saved voucher lines.
 */
@Repository
public class BalanceRepository {

    private final JdbcClient jdbc;

    public BalanceRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Locks the balances (always in id order) and then reads the ledgers. Two statements on purpose: the second one
     * sees changes made by whoever held the lock before, such as a ledger that was just made inactive.
     */
    public Map<Long, LedgerFacts> lock(Collection<Long> ledgerIds) {
        jdbc.sql("SELECT ledger_id FROM ledger_balance WHERE ledger_id IN (:ids) ORDER BY ledger_id FOR UPDATE")
                .param("ids", ledgerIds)
                .query(Long.class)
                .list();
        return jdbc.sql("""
                        SELECT l.id, l.name, l.branch_id, l.is_active AS active, g.is_cash_bank AS cash_bank, b.balance,
                               EXISTS (SELECT 1 FROM loan n WHERE n.ledger_id = l.id) AS loan
                          FROM ledger l
                          JOIN account_group g  ON g.id = l.group_id
                          JOIN ledger_balance b ON b.ledger_id = l.id
                         WHERE l.id IN (:ids)""")
                .param("ids", ledgerIds)
                .query(LedgerFacts.class)
                .stream().collect(Collectors.toMap(LedgerFacts::id, Function.identity()));
    }

    public Optional<BigDecimal> find(Long ledgerId) {
        return jdbc.sql("SELECT balance FROM ledger_balance WHERE ledger_id = :id")
                .param("id", ledgerId)
                .query(BigDecimal.class)
                .optional();
    }

    /** Adds a new voucher to both tables. */
    public void add(Long voucherId) {
        updateCurrent(voucherId, 1);
        jdbc.sql("""
                        INSERT INTO ledger_daily_balance AS d (ledger_id, branch_id, txn_date, debit, credit)
                        SELECT vl.ledger_id, v.branch_id, v.voucher_date, SUM(vl.debit), SUM(vl.credit)
                          FROM voucher_line vl JOIN voucher v ON v.id = vl.voucher_id
                         WHERE v.id = :voucher
                         GROUP BY vl.ledger_id, v.branch_id, v.voucher_date
                        ON CONFLICT (ledger_id, branch_id, txn_date)
                        DO UPDATE SET debit = d.debit + EXCLUDED.debit, credit = d.credit + EXCLUDED.credit""")
                .param("voucher", voucherId)
                .update();
    }

    /** Takes a cancelled voucher out. A plain UPDATE: an upsert with negative values would fail the table's check. */
    public void subtract(Long voucherId) {
        updateCurrent(voucherId, -1);
        jdbc.sql("""
                        UPDATE ledger_daily_balance d
                           SET debit = d.debit - x.debit, credit = d.credit - x.credit
                          FROM (SELECT vl.ledger_id, v.branch_id, v.voucher_date,
                                       SUM(vl.debit) AS debit, SUM(vl.credit) AS credit
                                  FROM voucher_line vl JOIN voucher v ON v.id = vl.voucher_id
                                 WHERE v.id = :voucher
                                 GROUP BY vl.ledger_id, v.branch_id, v.voucher_date) x
                         WHERE d.ledger_id = x.ledger_id AND d.branch_id = x.branch_id
                           AND d.txn_date = x.voucher_date""")
                .param("voucher", voucherId)
                .update();
    }

    private void updateCurrent(Long voucherId, int sign) {
        jdbc.sql("""
                        UPDATE ledger_balance b
                           SET balance = b.balance + :sign * x.net, updated_at = now()
                          FROM (SELECT ledger_id, SUM(debit - credit) AS net
                                  FROM voucher_line WHERE voucher_id = :voucher GROUP BY ledger_id) x
                         WHERE b.ledger_id = x.ledger_id""")
                .param("voucher", voucherId)
                .param("sign", sign)
                .update();
    }
}
