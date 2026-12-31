package com.vasantham.finance.accounting.repository;

import com.vasantham.finance.accounting.dto.VoucherFilter;
import com.vasantham.finance.accounting.dto.VoucherLineResponse;
import com.vasantham.finance.accounting.dto.VoucherSummary;
import com.vasantham.finance.accounting.enums.VoucherStatus;
import com.vasantham.finance.common.dto.PageResponse;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/** Vouchers with their totals and ledger names, for the screens. */
@Repository
public class VoucherViewRepository {

    private static final String SELECT = """
            SELECT v.id, v.branch_id, v.type, v.voucher_no, v.voucher_date, v.narration, v.status, v.source,
                   v.loan_id, v.cancel_reason,
                   (SELECT COALESCE(SUM(vl.debit), 0) FROM voucher_line vl WHERE vl.voucher_id = v.id) AS amount
              FROM voucher v
            """;

    private static final String WHERE = """
             WHERE v.branch_id = :branch
               AND (CAST(:from AS date) IS NULL OR v.voucher_date >= :from)
               AND (CAST(:to AS date) IS NULL OR v.voucher_date <= :to)
               AND (CAST(:type AS text) IS NULL OR v.type = :type)
               AND (CAST(:status AS text) IS NULL OR v.status = :status)
               AND (CAST(:search AS text) IS NULL
                    OR position(lower(:search) IN lower(concat_ws(' ', v.narration, v.type, v.voucher_no))) > 0
                    OR EXISTS (SELECT 1 FROM voucher_line vl JOIN ledger l ON l.id = vl.ledger_id
                                WHERE vl.voucher_id = v.id AND position(lower(:search) IN lower(l.name)) > 0))
            """;

    private final JdbcClient jdbc;

    public VoucherViewRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Newest first, cancelled ones included. */
    public PageResponse<VoucherSummary> search(long branchId, VoucherFilter filter, Pageable page) {
        return search(branchId, filter, null, " ORDER BY v.voucher_date DESC, v.id DESC", page);
    }

    /** Oldest first, posted ones only. */
    public PageResponse<VoucherSummary> dayBook(long branchId, LocalDate from, LocalDate to, Pageable page) {
        return search(branchId, new VoucherFilter(from, to, null, null, null), VoucherStatus.POSTED,
                " ORDER BY v.voucher_date, v.id", page);
    }

    public Optional<VoucherSummary> find(Long id) {
        return jdbc.sql(SELECT + " WHERE v.id = :id").param("id", id).query(VoucherSummary.class).optional();
    }

    /** Lines of many vouchers in one query. */
    public Map<Long, List<VoucherLineResponse>> lines(Collection<Long> voucherIds) {
        if (voucherIds.isEmpty()) {
            return Map.of();
        }
        return jdbc.sql("""
                        SELECT vl.id, vl.voucher_id, vl.ledger_id, l.name AS ledger_name, vl.debit, vl.credit,
                               vl.bank_date
                          FROM voucher_line vl JOIN ledger l ON l.id = vl.ledger_id
                         WHERE vl.voucher_id IN (:ids)
                         ORDER BY vl.voucher_id, vl.line_no""")
                .param("ids", voucherIds)
                .query(VoucherLineResponse.class)
                .stream().collect(Collectors.groupingBy(VoucherLineResponse::voucherId));
    }

    private PageResponse<VoucherSummary> search(long branchId, VoucherFilter filter, VoucherStatus status,
                                                String order, Pageable page) {
        List<VoucherSummary> rows = filtered(SELECT + WHERE + order + " LIMIT :size OFFSET :offset",
                branchId, filter, status)
                .param("size", page.getPageSize())
                .param("offset", page.getOffset())
                .query(VoucherSummary.class)
                .list();
        long total = filtered("SELECT count(*) FROM voucher v" + WHERE, branchId, filter, status)
                .query(Long.class).single();
        return new PageResponse<>(rows, page.getPageNumber(), page.getPageSize(), total);
    }

    private JdbcClient.StatementSpec filtered(String sql, long branchId, VoucherFilter filter, VoucherStatus status) {
        String search = filter.search() == null || filter.search().isBlank() ? null : filter.search().trim();
        return jdbc.sql(sql)
                .param("branch", branchId)
                .param("from", filter.from())
                .param("to", filter.to())
                .param("type", filter.type() == null ? null : filter.type().name())
                .param("status", status == null ? null : status.name())
                .param("search", search);
    }
}
