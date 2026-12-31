package com.vasantham.finance.accounting.repository;

import com.vasantham.finance.accounting.dto.BankDatesRequest;
import com.vasantham.finance.accounting.dto.BankEntry;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Cash and bank matching. Only bank_date may change on a posted line, and only here. */
@Repository
public class BankMatchRepository {

    private final JdbcClient jdbc;

    public BankMatchRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Balance in the books at the end of a day. */
    public BigDecimal bookBalance(Long ledgerId, LocalDate date) {
        return jdbc.sql("""
                        SELECT COALESCE(SUM(debit - credit), 0) FROM ledger_daily_balance
                         WHERE ledger_id = :ledger AND txn_date <= :date""")
                .param("ledger", ledgerId)
                .param("date", date)
                .query(BigDecimal.class)
                .single();
    }

    /** Net of the entries the statement of this date does not show yet. */
    public BigDecimal notOnStatement(Long ledgerId, LocalDate date) {
        return jdbc.sql("""
                        SELECT COALESCE(SUM(vl.debit - vl.credit), 0)
                          FROM voucher_line vl JOIN voucher v ON v.id = vl.voucher_id
                         WHERE vl.ledger_id = :ledger AND v.status = 'POSTED' AND v.voucher_date <= :date
                           AND (vl.bank_date IS NULL OR vl.bank_date > :date)""")
                .param("ledger", ledgerId)
                .param("date", date)
                .query(BigDecimal.class)
                .single();
    }

    /** Entries without a bank date, and those ticked since a date. Older ticked ones are finished. */
    public List<BankEntry> entries(Long ledgerId, LocalDate tickedSince, LocalDate date) {
        return jdbc.sql("""
                        SELECT vl.id AS line_id, v.id AS voucher_id, v.voucher_date, v.type, v.voucher_no, v.narration,
                               vl.debit, vl.credit, vl.bank_date
                          FROM voucher_line vl JOIN voucher v ON v.id = vl.voucher_id
                         WHERE vl.ledger_id = :ledger AND v.status = 'POSTED' AND v.voucher_date <= :date
                           AND (vl.bank_date IS NULL OR vl.bank_date >= :since)
                         ORDER BY v.voucher_date, v.id, vl.line_no""")
                .param("ledger", ledgerId)
                .param("since", tickedSince)
                .param("date", date)
                .query(BankEntry.class)
                .list();
    }

    /** Voucher dates of posted lines of this ledger, by line id. */
    public Map<Long, LocalDate> voucherDates(Long ledgerId, Collection<Long> lineIds) {
        return jdbc.sql("""
                        SELECT vl.id AS line_id, v.voucher_date
                          FROM voucher_line vl JOIN voucher v ON v.id = vl.voucher_id
                         WHERE vl.id IN (:lines) AND vl.ledger_id = :ledger AND v.status = 'POSTED'""")
                .param("lines", lineIds)
                .param("ledger", ledgerId)
                .query((rs, row) -> Map.entry(rs.getLong("line_id"), rs.getObject("voucher_date", LocalDate.class)))
                .stream().collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    /** All dates in one statement. */
    public void setBankDates(List<BankDatesRequest.Entry> entries) {
        jdbc.sql("""
                        UPDATE voucher_line vl SET bank_date = x.bank_date
                          FROM unnest(CAST(:lines AS bigint[]), CAST(:dates AS date[])) AS x (line_id, bank_date)
                         WHERE vl.id = x.line_id AND vl.bank_date IS DISTINCT FROM x.bank_date""")
                .param("lines", entries.stream().map(BankDatesRequest.Entry::lineId).toArray(Long[]::new))
                .param("dates", entries.stream()
                        .map(e -> e.bankDate() == null ? null : e.bankDate().toString()).toArray(String[]::new))
                .update();
    }
}
