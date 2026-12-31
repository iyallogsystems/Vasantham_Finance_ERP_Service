package com.vasantham.finance.accounting.repository;

import com.vasantham.finance.accounting.dto.BookEntry;
import com.vasantham.finance.accounting.dto.BookTotals;
import com.vasantham.finance.accounting.dto.CashMovement;
import com.vasantham.finance.accounting.dto.CashPosition;
import com.vasantham.finance.accounting.dto.LedgerNet;
import com.vasantham.finance.accounting.dto.MonthMovement;
import com.vasantham.finance.accounting.entity.AccountGroup;
import com.vasantham.finance.common.dto.PageResponse;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

/** Report totals. Balances come from the daily totals; reports that leave out closing vouchers read the lines. */
@Repository
public class AccountingReportRepository {

    private final JdbcClient jdbc;

    public AccountingReportRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Every ledger with a balance. Without closing, the closing voucher of the year of asOn is left out. */
    public List<LedgerNet> balances(long branchId, LocalDate yearStart, LocalDate asOn, boolean includeClosing) {
        return jdbc.sql("""
                        SELECT g.id AS group_id, g.name AS group_name, g.side, l.id AS ledger_id,
                               l.name AS ledger_name, x.net, x.year_net
                          FROM (SELECT ledger_id, SUM(net) AS net,
                                       COALESCE(SUM(net) FILTER (WHERE txn_date >= :yearStart), 0) AS year_net
                                  FROM (SELECT ledger_id, txn_date, debit - credit AS net
                                          FROM ledger_daily_balance
                                         WHERE branch_id = :branch AND txn_date <= :asOn
                                        UNION ALL
                                        SELECT vl.ledger_id, v.voucher_date, vl.credit - vl.debit
                                          FROM voucher v JOIN voucher_line vl ON vl.voucher_id = v.id
                                         WHERE NOT :includeClosing AND v.type = 'CLOSING' AND v.status = 'POSTED'
                                           AND v.branch_id = :branch
                                           AND v.voucher_date BETWEEN :yearStart AND :asOn) movement
                                 GROUP BY ledger_id) x
                          JOIN ledger l        ON l.id = x.ledger_id
                          JOIN account_group g ON g.id = l.group_id
                         WHERE x.net <> 0 OR x.year_net <> 0
                         ORDER BY g.id, l.name""")
                .param("branch", branchId)
                .param("yearStart", yearStart)
                .param("asOn", asOn)
                .param("includeClosing", includeClosing)
                .query(LedgerNet.class)
                .list();
    }

    /** Income and expense between two dates, without closing vouchers. */
    public List<LedgerNet> incomeAndExpense(long branchId, LocalDate from, LocalDate to) {
        return jdbc.sql("""
                        SELECT g.id AS group_id, g.name AS group_name, g.side, l.id AS ledger_id,
                               l.name AS ledger_name, x.net, x.net AS year_net
                          FROM (SELECT vl.ledger_id, SUM(vl.debit - vl.credit) AS net
                                  FROM voucher v JOIN voucher_line vl ON vl.voucher_id = v.id
                                 WHERE v.branch_id = :branch AND v.status = 'POSTED' AND v.type <> 'CLOSING'
                                   AND v.voucher_date BETWEEN :from AND :to
                                 GROUP BY vl.ledger_id) x
                          JOIN ledger l        ON l.id = x.ledger_id
                          JOIN account_group g ON g.id = l.group_id
                         WHERE g.side IN ('INCOME', 'EXPENSE') AND x.net <> 0
                         ORDER BY g.id, l.name""")
                .param("branch", branchId)
                .param("from", from)
                .param("to", to)
                .query(LedgerNet.class)
                .list();
    }

    public BookTotals totals(long branchId, Collection<Long> ledgerIds, LocalDate from, LocalDate to) {
        return jdbc.sql("""
                        SELECT COALESCE(SUM(debit - credit) FILTER (WHERE txn_date < :from), 0) AS opening,
                               COALESCE(SUM(debit) FILTER (WHERE txn_date >= :from), 0)         AS debit,
                               COALESCE(SUM(credit) FILTER (WHERE txn_date >= :from), 0)        AS credit
                          FROM ledger_daily_balance
                         WHERE ledger_id IN (:ledgers) AND branch_id = :branch AND txn_date <= :to""")
                .param("ledgers", ledgerIds)
                .param("branch", branchId)
                .param("from", from)
                .param("to", to)
                .query(BookTotals.class)
                .single();
    }

    /**
     * One page of a book, one row per voucher, with the running balance. The balance is worked out over the whole
     * period first, so it is right on every page.
     *
     * @param everyVoucher also list vouchers that do not touch these ledgers
     */
    public PageResponse<BookEntry> entries(long branchId, Collection<Long> ledgerIds, boolean everyVoucher,
                                           LocalDate from, LocalDate to, BigDecimal opening, Pageable page) {
        List<BookEntry> rows = jdbc.sql("""
                        WITH entry AS (
                            SELECT v.id, v.voucher_date, v.type, v.voucher_no, v.narration,
                                   COALESCE(SUM(vl.debit) FILTER (WHERE vl.ledger_id IN (:ledgers)), 0)  AS debit,
                                   COALESCE(SUM(vl.credit) FILTER (WHERE vl.ledger_id IN (:ledgers)), 0) AS credit
                              FROM voucher v JOIN voucher_line vl ON vl.voucher_id = v.id
                             WHERE v.branch_id = :branch AND v.status = 'POSTED'
                               AND v.voucher_date BETWEEN :from AND :to
                               AND (:everyVoucher OR vl.ledger_id IN (:ledgers))
                             GROUP BY v.id
                        ), one_page AS (
                            SELECT entry.*, :opening + SUM(debit - credit) OVER (ORDER BY voucher_date, id) AS balance
                              FROM entry ORDER BY voucher_date, id LIMIT :size OFFSET :offset
                        )
                        SELECT p.id AS voucher_id, p.voucher_date, p.type, p.voucher_no, p.narration,
                               (SELECT string_agg(l.name, ', ' ORDER BY vl.line_no)
                                  FROM voucher_line vl JOIN ledger l ON l.id = vl.ledger_id
                                 WHERE vl.voucher_id = p.id AND vl.ledger_id NOT IN (:ledgers)) AS particulars,
                               p.debit, p.credit, p.balance
                          FROM one_page p ORDER BY p.voucher_date, p.id""")
                .param("ledgers", ledgerIds)
                .param("branch", branchId)
                .param("from", from)
                .param("to", to)
                .param("everyVoucher", everyVoucher)
                .param("opening", opening)
                .param("size", page.getPageSize())
                .param("offset", page.getOffset())
                .query(BookEntry.class)
                .list();
        long total = jdbc.sql("""
                        SELECT count(*) FROM voucher v
                         WHERE v.branch_id = :branch AND v.status = 'POSTED' AND v.voucher_date BETWEEN :from AND :to
                           AND (:everyVoucher OR EXISTS (SELECT 1 FROM voucher_line vl
                                WHERE vl.voucher_id = v.id AND vl.ledger_id IN (:ledgers)))""")
                .param("ledgers", ledgerIds)
                .param("branch", branchId)
                .param("from", from)
                .param("to", to)
                .param("everyVoucher", everyVoucher)
                .query(Long.class)
                .single();
        return new PageResponse<>(rows, page.getPageNumber(), page.getPageSize(), total);
    }

    /** Every cash and bank ledger, also those without entries. */
    public List<CashPosition.Account> cashAccounts(long branchId, LocalDate from, LocalDate to) {
        return jdbc.sql("""
                        SELECT l.id AS ledger_id, l.name AS ledger_name, g.name = :bankGroup AS bank,
                               COALESCE(SUM(d.debit - d.credit) FILTER (WHERE d.txn_date < :from), 0)  AS opening,
                               COALESCE(SUM(d.debit - d.credit) FILTER (WHERE d.txn_date >= :from), 0) AS operated,
                               COALESCE(SUM(d.debit - d.credit), 0)                                    AS closing
                          FROM ledger l
                          JOIN account_group g ON g.id = l.group_id AND g.is_cash_bank
                          LEFT JOIN ledger_daily_balance d
                                 ON d.ledger_id = l.id AND d.branch_id = :branch AND d.txn_date <= :to
                         WHERE l.branch_id IS NULL OR l.branch_id = :branch
                         GROUP BY l.id, l.name, g.name
                         ORDER BY bank, l.name""")
                .param("bankGroup", AccountGroup.BANK)
                .param("branch", branchId)
                .param("from", from)
                .param("to", to)
                .query(CashPosition.Account.class)
                .list();
    }

    /** Only the days with entries. */
    public List<CashMovement> cashMovements(long branchId, LocalDate from, LocalDate to) {
        return jdbc.sql("""
                        SELECT d.txn_date AS date,
                               COALESCE(SUM(d.debit - d.credit) FILTER (WHERE g.name <> :bankGroup), 0) AS cash,
                               COALESCE(SUM(d.debit - d.credit) FILTER (WHERE g.name = :bankGroup), 0)  AS bank
                          FROM ledger_daily_balance d
                          JOIN ledger l        ON l.id = d.ledger_id
                          JOIN account_group g ON g.id = l.group_id AND g.is_cash_bank
                         WHERE d.branch_id = :branch AND d.txn_date BETWEEN :from AND :to
                         GROUP BY d.txn_date""")
                .param("bankGroup", AccountGroup.BANK)
                .param("branch", branchId)
                .param("from", from)
                .param("to", to)
                .query(CashMovement.class)
                .list();
    }

    /** Only the months with entries. */
    public List<MonthMovement> monthMovements(long branchId, LocalDate from, LocalDate to) {
        return jdbc.sql("""
                        SELECT CAST(date_trunc('month', v.voucher_date) AS date) AS month,
                               COALESCE(SUM(vl.debit) FILTER (WHERE g.name = :loans AND v.type = 'PAYMENT'), 0)  AS loans_given,
                               COALESCE(SUM(vl.credit) FILTER (WHERE g.name = :loans AND v.type = 'RECEIPT'), 0) AS principal_collected,
                               COALESCE(SUM(vl.credit - vl.debit) FILTER (WHERE l.code = 'INTEREST'), 0)         AS interest,
                               COALESCE(SUM(vl.credit - vl.debit) FILTER (WHERE l.code = 'DEFAULT'), 0)          AS default_income,
                               COALESCE(SUM(vl.credit - vl.debit) FILTER (WHERE g.side = 'INCOME'
                                                            AND l.code NOT IN ('INTEREST', 'DEFAULT')), 0)       AS other_income,
                               COALESCE(SUM(vl.debit - vl.credit) FILTER (WHERE g.side = 'EXPENSE'), 0)          AS expenses,
                               COALESCE(SUM(vl.debit - vl.credit) FILTER (WHERE g.is_cash_bank), 0)              AS cash_movement
                          FROM voucher v
                          JOIN voucher_line vl ON vl.voucher_id = v.id
                          JOIN ledger l        ON l.id = vl.ledger_id
                          JOIN account_group g ON g.id = l.group_id
                         WHERE v.branch_id = :branch AND v.status = 'POSTED' AND v.type <> 'CLOSING'
                           AND v.voucher_date BETWEEN :from AND :to
                         GROUP BY 1""")
                .param("loans", AccountGroup.LOANS)
                .param("branch", branchId)
                .param("from", from)
                .param("to", to)
                .query(MonthMovement.class)
                .list();
    }
}
