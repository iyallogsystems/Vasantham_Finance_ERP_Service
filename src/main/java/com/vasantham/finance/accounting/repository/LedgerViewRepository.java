package com.vasantham.finance.accounting.repository;

import com.vasantham.finance.accounting.dto.LedgerFilter;
import com.vasantham.finance.accounting.dto.LedgerResponse;
import com.vasantham.finance.common.dto.PageResponse;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/** Ledgers with their group and current balance, for the screens. */
@Repository
public class LedgerViewRepository {

    private static final String FROM = """
             FROM ledger l
             JOIN account_group g  ON g.id = l.group_id
             JOIN ledger_balance b ON b.ledger_id = l.id
            """;

    private static final String SELECT = """
            SELECT l.id, l.code, l.name, l.group_id, g.name AS group_name, g.side, g.is_cash_bank AS cash_bank,
                   l.branch_id, l.is_system AS system, l.is_active AS active, b.balance
            """ + FROM;

    private static final String WHERE = """
             WHERE (CAST(:search AS text) IS NULL
                    OR position(lower(:search) IN lower(l.name || ' ' || l.code || ' ' || g.name)) > 0)
               AND (CAST(:group AS bigint) IS NULL OR l.group_id = :group)
               AND (CAST(:cashBank AS boolean) IS NULL OR g.is_cash_bank = :cashBank)
               AND (CAST(:active AS boolean) IS NULL OR l.is_active = :active)
               AND (CAST(:loan AS boolean) IS NULL
                    OR EXISTS (SELECT 1 FROM loan n WHERE n.ledger_id = l.id) = :loan)
            """;

    private final JdbcClient jdbc;

    public LedgerViewRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public PageResponse<LedgerResponse> search(LedgerFilter filter, Pageable page) {
        List<LedgerResponse> rows = filtered(SELECT + WHERE + " ORDER BY l.group_id, l.name LIMIT :size OFFSET :offset",
                filter)
                .param("size", page.getPageSize())
                .param("offset", page.getOffset())
                .query(LedgerResponse.class)
                .list();
        long total = filtered("SELECT count(*)" + FROM + WHERE, filter).query(Long.class).single();
        return new PageResponse<>(rows, page.getPageNumber(), page.getPageSize(), total);
    }

    public Optional<LedgerResponse> find(Long id) {
        return jdbc.sql(SELECT + " WHERE l.id = :id").param("id", id).query(LedgerResponse.class).optional();
    }

    public List<LedgerResponse> findInGroup(String groupName) {
        return jdbc.sql(SELECT + " WHERE g.name = :group ORDER BY l.name")
                .param("group", groupName)
                .query(LedgerResponse.class)
                .list();
    }

    private JdbcClient.StatementSpec filtered(String sql, LedgerFilter filter) {
        String search = filter.search() == null || filter.search().isBlank() ? null : filter.search().trim();
        return jdbc.sql(sql)
                .param("search", search)
                .param("group", filter.groupId())
                .param("cashBank", filter.cashBank())
                .param("active", filter.active())
                .param("loan", filter.loan());
    }
}
