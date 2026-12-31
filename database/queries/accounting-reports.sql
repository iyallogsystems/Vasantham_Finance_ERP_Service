-- Report queries for the accounting module. :name values are parameters.
-- :branch_id comes from the request, or app.default-branch-id when it is not sent.

-- Trial balance as on a date
SELECT g.name AS account_group, l.name AS ledger,
       GREATEST(SUM(vl.debit - vl.credit), 0) AS debit,
       GREATEST(SUM(vl.credit - vl.debit), 0) AS credit
  FROM voucher_line vl
  JOIN voucher v       ON v.id = vl.voucher_id
  JOIN ledger l        ON l.id = vl.ledger_id
  JOIN account_group g ON g.id = l.group_id
 WHERE v.status = 'POSTED' AND v.branch_id = :branch_id AND v.voucher_date <= :as_on_date
 GROUP BY g.id, g.name, l.id, l.name
HAVING SUM(vl.debit - vl.credit) <> 0
 ORDER BY g.id, l.name;

-- Balance sheet as on a date (INCOME and EXPENSE rows together give the profit or loss)
SELECT g.side, g.name AS account_group, l.id AS ledger_id, l.name AS ledger,
       SUM(vl.debit - vl.credit) AS net_debit
  FROM voucher_line vl
  JOIN voucher v       ON v.id = vl.voucher_id
  JOIN ledger l        ON l.id = vl.ledger_id
  JOIN account_group g ON g.id = l.group_id
 WHERE v.status = 'POSTED' AND v.branch_id = :branch_id AND v.voucher_date <= :as_on_date
 GROUP BY g.side, g.id, g.name, l.id, l.name
HAVING SUM(vl.debit - vl.credit) <> 0
 ORDER BY g.id, l.name;

-- Profit and loss between two dates
SELECT g.side, g.name AS account_group, l.name AS ledger,
       CASE WHEN g.side = 'INCOME' THEN SUM(vl.credit - vl.debit)
            ELSE SUM(vl.debit - vl.credit) END AS amount
  FROM voucher_line vl
  JOIN voucher v       ON v.id = vl.voucher_id
  JOIN ledger l        ON l.id = vl.ledger_id
  JOIN account_group g ON g.id = l.group_id
 WHERE v.status = 'POSTED' AND v.branch_id = :branch_id AND v.type <> 'CLOSING'
   AND g.side IN ('INCOME', 'EXPENSE')
   AND v.voucher_date BETWEEN :from_date AND :to_date
 GROUP BY g.side, g.id, g.name, l.id, l.name
 ORDER BY g.id, l.name;

-- Ledger statement, cash book or bank book: opening balance, then entries
SELECT COALESCE(SUM(vl.debit - vl.credit), 0) AS opening_balance
  FROM voucher_line vl JOIN voucher v ON v.id = vl.voucher_id
 WHERE vl.ledger_id = :ledger_id AND v.status = 'POSTED' AND v.branch_id = :branch_id
   AND v.voucher_date < :from_date;

SELECT v.id AS voucher_id, v.voucher_date, v.type, v.voucher_no, v.narration, vl.debit, vl.credit,
       (SELECT string_agg(o.name, ', ' ORDER BY ol.line_no)
          FROM voucher_line ol JOIN ledger o ON o.id = ol.ledger_id
         WHERE ol.voucher_id = v.id AND ol.ledger_id <> vl.ledger_id) AS particulars
  FROM voucher_line vl JOIN voucher v ON v.id = vl.voucher_id
 WHERE vl.ledger_id = :ledger_id AND v.status = 'POSTED' AND v.branch_id = :branch_id
   AND v.voucher_date BETWEEN :from_date AND :to_date
 ORDER BY v.voucher_date, v.id, vl.line_no;

-- Bank matching: entries up to the statement date that the statement does not show yet.
-- Bank should show = balance in books - SUM(debit - credit) of these rows.
SELECT vl.id, v.voucher_date, v.type, v.voucher_no, v.narration, vl.debit, vl.credit, vl.bank_date
  FROM voucher_line vl JOIN voucher v ON v.id = vl.voucher_id
 WHERE vl.ledger_id = :ledger_id AND v.status = 'POSTED'
   AND v.voucher_date <= :statement_date
   AND (vl.bank_date IS NULL OR vl.bank_date > :statement_date)
 ORDER BY v.voucher_date, v.id;
