-- Test data for the customer and loan modules.
--
-- USE A THROWAWAY DATABASE ONLY. Receipts and posted vouchers cannot be deleted (the database blocks it),
-- so the only way to undo this script is to drop and recreate the database.
--
-- How to use
--   1. Create an empty database and start the service once, so Flyway creates the tables.
--   2. Run this whole file (pgAdmin, DBeaver or psql). It is one transaction: all of it is saved, or nothing.
--      If it stops with an error, run ROLLBACK; before trying again.
--   3. The last result lists every loan with its id and the figures to expect, and the ids of the users and
--      money accounts. Set FINANCE_DEFAULT_USER_ID to the id of test_admin and restart the service.
--
-- Good to know
--   * Dates are counted back from today (India time). The expected figures are right on the day it is loaded.
--   * Aadhaar and PAN: only the last 4 digits are stored, so /identity returns null. The full numbers are
--     encrypted with your own key. To test /identity, add them with PUT /api/customers/{id}.
--   * No document rows: each needs a real file. Upload one through the API.
--   * The schedule of loan 10 is only a sample. The service does not create schedules yet.
--   * No audit_log rows are written.

BEGIN;

-- ---------------------------------------------------------------------------------------------------------
-- Checks before anything is written
-- ---------------------------------------------------------------------------------------------------------
DO $$
DECLARE
    v_first  date := ((now() AT TIME ZONE 'Asia/Kolkata')::date - interval '15 months')::date;
    v_closed date;
BEGIN
    IF to_regclass('loan_interest_date_change') IS NULL THEN
        RAISE EXCEPTION 'The tables are missing or old. Start the service once so Flyway runs every migration';
    END IF;
    IF EXISTS (SELECT 1 FROM app_user WHERE lower(username) = 'test_admin') THEN
        RAISE EXCEPTION 'The test data is already loaded. To load it again, recreate the database';
    END IF;
    SELECT max(end_date) INTO v_closed FROM financial_year WHERE is_closed;
    IF v_closed >= v_first THEN
        RAISE EXCEPTION 'The accounts are closed up to %, but the test data starts on %', v_closed, v_first;
    END IF;
END $$;

-- ---------------------------------------------------------------------------------------------------------
-- Helpers. They exist only in this session, and do what the services do.
-- ---------------------------------------------------------------------------------------------------------
CREATE TEMP TABLE td_result (
    no       integer,
    item     text,
    id       bigint,
    loan_no  integer,
    customer text,
    expected text
);

CREATE FUNCTION pg_temp.td_today() RETURNS date LANGUAGE sql STABLE AS
$$ SELECT (now() AT TIME ZONE 'Asia/Kolkata')::date $$;

CREATE FUNCTION pg_temp.td_ledger(p_code text) RETURNS bigint LANGUAGE plpgsql AS $$
DECLARE v_id bigint;
BEGIN
    SELECT id INTO STRICT v_id FROM ledger WHERE code = p_code;
    RETURN v_id;
END $$;

CREATE FUNCTION pg_temp.td_admin() RETURNS bigint LANGUAGE sql STABLE AS
$$ SELECT id FROM app_user WHERE username = 'test_admin' $$;

-- FinancialYearService.findOrCreate (years start in April)
CREATE FUNCTION pg_temp.td_year(p_date date) RETURNS bigint LANGUAGE plpgsql AS $$
DECLARE
    v_id    bigint;
    v_start date;
BEGIN
    SELECT id INTO v_id FROM financial_year WHERE p_date BETWEEN start_date AND end_date;
    IF v_id IS NULL THEN
        v_start := make_date(extract(year FROM p_date - interval '3 months')::int, 4, 1);
        INSERT INTO financial_year (code, start_date, end_date)
        VALUES (to_char(v_start, 'YYYY') || '-' || to_char(v_start + interval '1 year', 'YY'),
                v_start, (v_start + interval '1 year')::date - 1)
        RETURNING id INTO v_id;
    END IF;
    RETURN v_id;
END $$;

-- VoucherService.save and BalanceRepository.add. Amounts: debit positive, credit negative; zero lines are dropped.
CREATE FUNCTION pg_temp.td_voucher(p_loan bigint, p_type text, p_date date, p_narration text, p_request text,
                                   p_ledgers bigint[], p_amounts numeric[]) RETURNS bigint LANGUAGE plpgsql AS $$
DECLARE
    v_branch bigint;
    v_year   bigint := pg_temp.td_year(p_date);
    v_no     integer;
    v_id     bigint;
BEGIN
    SELECT id INTO STRICT v_branch FROM branch WHERE code = 'MAIN';
    INSERT INTO voucher_sequence AS s (branch_id, fy_id, type, last_no) VALUES (v_branch, v_year, p_type, 1)
    ON CONFLICT (branch_id, fy_id, type) DO UPDATE SET last_no = s.last_no + 1
    RETURNING last_no INTO v_no;

    INSERT INTO voucher (branch_id, fy_id, loan_id, type, voucher_no, voucher_date, narration, source, request_id,
                         created_by)
    VALUES (v_branch, v_year, p_loan, p_type, v_no, p_date, p_narration,
            CASE WHEN p_loan IS NULL THEN 'MANUAL' ELSE 'LOAN_SCREEN' END, p_request, pg_temp.td_admin())
    RETURNING id INTO v_id;

    INSERT INTO voucher_line (voucher_id, line_no, ledger_id, debit, credit)
    SELECT v_id, row_number() OVER (ORDER BY x.n), x.ledger_id, greatest(x.amount, 0), greatest(-x.amount, 0)
      FROM unnest(p_ledgers, p_amounts) WITH ORDINALITY AS x (ledger_id, amount, n)
     WHERE x.amount <> 0;

    UPDATE ledger_balance b SET balance = b.balance + x.net, updated_at = now()
      FROM (SELECT ledger_id, sum(debit - credit) AS net FROM voucher_line WHERE voucher_id = v_id GROUP BY 1) x
     WHERE b.ledger_id = x.ledger_id;

    INSERT INTO ledger_daily_balance AS d (ledger_id, branch_id, txn_date, debit, credit)
    SELECT ledger_id, v_branch, p_date, sum(debit), sum(credit) FROM voucher_line WHERE voucher_id = v_id GROUP BY 1
    ON CONFLICT (ledger_id, branch_id, txn_date)
    DO UPDATE SET debit = d.debit + EXCLUDED.debit, credit = d.credit + EXCLUDED.credit;
    RETURN v_id;
END $$;

-- LoanService.create: ledger, loan, payment voucher, document charge voucher. Returns the loan id.
CREATE FUNCTION pg_temp.td_loan(p_no integer, p_phone text, p_customer text, p_type text, p_amount numeric,
                                p_rate numeric, p_date date, p_charge numeric, p_money text, p_scenario text,
                                p_expected text) RETURNS bigint LANGUAGE plpgsql AS $$
DECLARE
    v_customer bigint;
    v_branch   bigint;
    v_loan_no  integer := nextval('loan_no_seq');
    v_name     text;
    v_base     text;
    v_code     text;
    v_n        integer := 2;
    v_ledger   bigint;
    v_loan     bigint;
    v_interest numeric := round(p_amount * p_rate / 100, 2);
    v_money    bigint := pg_temp.td_ledger(p_money);
BEGIN
    -- Two customers share this name and phone on purpose; the first one is used.
    SELECT min(id) INTO STRICT v_customer FROM customer WHERE phone = p_phone AND name = p_customer;
    SELECT id INTO STRICT v_branch FROM branch WHERE code = 'MAIN';

    v_name := p_customer || ', loan ' || v_loan_no;
    v_base := regexp_replace(left(regexp_replace(upper(v_name), '[^A-Z0-9]+', '_', 'g'), 24), '^_|_$', '', 'g');
    v_code := v_base;
    WHILE EXISTS (SELECT 1 FROM ledger WHERE code = v_code) LOOP
        v_code := v_base || '_' || v_n;
        v_n := v_n + 1;
    END LOOP;
    INSERT INTO ledger (group_id, branch_id, code, name)
    SELECT id, v_branch, v_code, v_name FROM account_group WHERE name = 'Loans & Advances (Asset)'
    RETURNING id INTO v_ledger;

    INSERT INTO loan (loan_no, customer_id, branch_id, ledger_id, collection_type, principal_amount, monthly_rate,
                      document_charge, loan_date, created_by)
    VALUES (v_loan_no, v_customer, v_branch, v_ledger, p_type, p_amount, p_rate, p_charge, p_date,
            pg_temp.td_admin())
    RETURNING id INTO v_loan;

    PERFORM pg_temp.td_voucher(v_loan, 'PAYMENT', p_date, 'Loan ' || v_loan_no || ': loan given',
            'TEST-' || p_no, ARRAY[v_ledger, v_money, pg_temp.td_ledger('INTEREST')],
            ARRAY[p_amount, v_interest - p_amount, -v_interest]);
    IF p_charge > 0 THEN
        PERFORM pg_temp.td_voucher(v_loan, 'RECEIPT', p_date, 'Loan ' || v_loan_no || ': document charge',
                'TEST-' || p_no || '-doc', ARRAY[v_money, pg_temp.td_ledger('DOCCHARGE')],
                ARRAY[p_charge, -p_charge]);
    END IF;

    INSERT INTO td_result VALUES (p_no, p_scenario, v_loan, v_loan_no, p_customer, p_expected);
    RETURN v_loan;
END $$;

-- LoanVoucherService.postInterestRefund
CREATE FUNCTION pg_temp.td_refund(p_loan bigint, p_date date, p_money text, p_refund numeric, p_request text)
RETURNS bigint LANGUAGE sql AS $$
    SELECT pg_temp.td_voucher(p_loan, 'PAYMENT', p_date, 'Loan ' || loan_no || ': interest refund',
                              p_request || '-refund',
                              ARRAY[pg_temp.td_ledger('INTEREST'), pg_temp.td_ledger(p_money)],
                              ARRAY[p_refund, -p_refund])
      FROM loan WHERE id = p_loan
$$;

-- Money received: the voucher and its loan_receipt row. Returns the receipt voucher id.
-- p_refund is only for a part repayment; a refund on closing belongs to loan_closure.
CREATE FUNCTION pg_temp.td_receipt(p_loan bigint, p_date date, p_money text, p_default numeric, p_interest numeric,
                                   p_principal numeric, p_what text, p_request text, p_refund numeric DEFAULT 0)
RETURNS bigint LANGUAGE plpgsql AS $$
DECLARE
    v_loan    loan%ROWTYPE;
    v_total   numeric := p_default + p_interest + p_principal;
    v_voucher bigint;
    v_refund  bigint;
BEGIN
    SELECT * INTO STRICT v_loan FROM loan WHERE id = p_loan;
    v_voucher := pg_temp.td_voucher(p_loan, 'RECEIPT', p_date, 'Loan ' || v_loan.loan_no || ': ' || p_what, p_request,
            ARRAY[pg_temp.td_ledger(p_money), pg_temp.td_ledger('DEFAULT'), pg_temp.td_ledger('INTEREST'),
                  v_loan.ledger_id],
            ARRAY[v_total, -p_default, -p_interest, -p_principal]);
    IF p_refund > 0 THEN
        v_refund := pg_temp.td_refund(p_loan, p_date, p_money, p_refund, p_request);
    END IF;
    INSERT INTO loan_receipt (loan_id, voucher_id, receipt_date, amount_received, default_paid, interest_paid,
                              principal_paid, interest_refund, refund_voucher_id)
    VALUES (p_loan, v_voucher, p_date, v_total, p_default, p_interest, p_principal, p_refund, v_refund);
    RETURN v_voucher;
END $$;

-- ---------------------------------------------------------------------------------------------------------
-- Users, bank account and opening money
-- ---------------------------------------------------------------------------------------------------------
INSERT INTO role (name) VALUES ('ADMIN'), ('MANAGER'), ('EMPLOYEE') ON CONFLICT DO NOTHING;

-- The hash matches no password, so nobody can log in with these users.
INSERT INTO app_user (branch_id, username, password_hash)
SELECT b.id, u.username, '!no-login'
  FROM branch b, (VALUES ('test_admin'), ('test_manager'), ('test_employee')) AS u (username)
 WHERE b.code = 'MAIN';

INSERT INTO user_role (user_id, role_id)
SELECT u.id, r.id FROM app_user u JOIN role r ON lower(r.name) = replace(u.username, 'test_', '')
 WHERE u.username IN ('test_admin', 'test_manager', 'test_employee');

INSERT INTO ledger (group_id, code, name)
SELECT id, 'TEST_BANK', 'Test bank account' FROM account_group WHERE name = 'Bank Accounts';

SELECT pg_temp.td_voucher(NULL, 'OPENING', (pg_temp.td_today() - interval '15 months')::date,
        'Test opening balance', 'TEST-opening',
        ARRAY[pg_temp.td_ledger('CASH'), pg_temp.td_ledger('TEST_BANK'), pg_temp.td_ledger('CAPITAL')],
        ARRAY[5000000, 2000000, -7000000]);

-- ---------------------------------------------------------------------------------------------------------
-- Customers (made-up names and numbers)
-- ---------------------------------------------------------------------------------------------------------
INSERT INTO customer (name, phone, address, aadhaar_last4, pan_last4) VALUES
    ('Test Ravi Kumar',   '9000000001', '12 Gandhi Street, Salem',      '9012', '234F'),   -- everything filled
    ('Test Meena Devi',   '9000000002', '4 Temple Road, Erode',         '4455', NULL),     -- Aadhaar only
    ('Test Selvi',        '9000000003', NULL,                           NULL,   NULL),     -- only required fields
    ('Test Arun',         '9000000004', '7 Lake View, Namakkal',        NULL,   '781K'),   -- PAN only
    ('Test Arun Wife',    '9000000004', '7 Lake View, Namakkal',        '3321', NULL),     -- shares the phone above
    ('Test Kumar',        '9000000005', '1 Market Road, Salem',         '1111', '111A'),   -- same name and phone
    ('Test Kumar',        '9000000005', '88 Hill Street, Karur',        '2222', '222B'),   --   as this one
    ('Test 100% Traders', '9000000006', 'Shop 3, Main Bazaar, Salem',   NULL,   '909T'),   -- % in the name
    ('Test Gopal',        '9000000007', '23 Station Road, Erode',       '7788', '345G'),
    ('Test No Loans',     '9000000008', '5 New Colony, Salem',          '6060', NULL);     -- has no loans

INSERT INTO customer (name, phone, address)                                                -- to fill several pages
SELECT 'Test Page ' || lpad(n::text, 2, '0'), '91000000' || lpad(n::text, 2, '0'), n || ' Page Street, Salem'
  FROM generate_series(1, 25) AS n;

-- ---------------------------------------------------------------------------------------------------------
-- Loans
-- ---------------------------------------------------------------------------------------------------------
DO $$
DECLARE
    t date := pg_temp.td_today();
    d date;                         -- loan date
    v_loan    bigint;
    v_voucher bigint;
    v_other   bigint;
    n         integer;
BEGIN
    -- 1. New loan
    v_loan := pg_temp.td_loan(1, '9000000001', 'Test Ravi Kumar', 'MONTHLY', 100000, 2, t - 5, 100, 'CASH',
            'New monthly loan', 'principal 100000, pending 0, 2 guarantors, refund limit on close 2000');
    INSERT INTO loan_guarantor (loan_id, name, phone, relationship) VALUES
        (v_loan, 'Test Guarantor One', '9200000001', 'Brother'),
        (v_loan, 'Test Guarantor Two', NULL, NULL);

    -- 2. Nothing paid for three months
    d := (t - interval '3 months')::date - 5;
    PERFORM pg_temp.td_loan(2, '9000000005', 'Test Kumar', 'MONTHLY', 50000, 2, d, 0, 'CASH',
            'Three months unpaid', 'principal 50000, pending 3000');

    -- 3. Every due paid on its date, through the bank
    d := (t - interval '2 months')::date - 10;
    v_loan := pg_temp.td_loan(3, '9000000001', 'Test Ravi Kumar', 'MONTHLY', 200000, 1.5, d, 500, 'TEST_BANK',
            'All dues paid, through bank', 'principal 200000, pending 0, 2 receipts of 3000');
    FOR n IN 1..2 LOOP
        PERFORM pg_temp.td_receipt(v_loan, (d + make_interval(months => n))::date, 'TEST_BANK', 0, 3000, 0,
                'due received', 'TEST-3-due' || n);
    END LOOP;

    -- 4. Part of the next month paid early
    d := (t - interval '1 month')::date - 8;
    v_loan := pg_temp.td_loan(4, '9000000002', 'Test Meena Devi', 'MONTHLY', 100000, 2, d, 100, 'CASH',
            'Interest paid in advance',
            'principal 100000, pending 0, a due can be at most 500, refund limit on close 3500');
    PERFORM pg_temp.td_receipt(v_loan, (d + interval '1 month')::date, 'CASH', 0, 2000, 0, 'due received', 'TEST-4-due1');
    PERFORM pg_temp.td_receipt(v_loan, t - 2, 'CASH', 0, 1500, 0, 'due received', 'TEST-4-due2');

    -- 5. Default charges and a due that did not cover everything
    d := (t - interval '2 months')::date - 10;
    v_loan := pg_temp.td_loan(5, '9000000003', 'Test Selvi', 'MONTHLY', 75000, 2, d, 0, 'CASH',
            'Default charge and part paid due', 'principal 75000, pending 2700, default 250');
    INSERT INTO loan_default_charge (loan_id, charge_date, amount, reason) VALUES
        (v_loan, (d + interval '1 month')::date + 4, 500, 'Late payment'),
        (v_loan, t - 1, 250, NULL);
    PERFORM pg_temp.td_receipt(v_loan, (d + interval '1 month')::date + 6, 'CASH', 500, 300, 0, 'due received',
            'TEST-5-due1');

    -- 6. Part of the principal repaid, with an interest refund
    d := (t - interval '1 month')::date - 15;
    v_loan := pg_temp.td_loan(6, '9000000004', 'Test Arun', 'MONTHLY', 100000, 2, d, 0, 'CASH',
            'Part repayment with refund', 'principal 60000, pending 0, refund limit 1700');
    PERFORM pg_temp.td_receipt(v_loan, (d + interval '1 month')::date, 'CASH', 0, 2000, 0, 'due received', 'TEST-6-due1');
    PERFORM pg_temp.td_receipt(v_loan, t - 5, 'CASH', 0, 0, 40000, 'part repayment', 'TEST-6-repay', 300);

    -- 7. The interest date moves by five days from the next month
    d := (t - interval '1 month')::date - 5;
    v_loan := pg_temp.td_loan(7, '9000000004', 'Test Arun Wife', 'MONTHLY', 100000, 2, d, 0, 'CASH',
            'Interest date change to come',
            'principal 100000, pending 0, next interest date ' || (d + interval '2 months')::date
            || ', then ' || (d + interval '2 months')::date + 5);
    PERFORM pg_temp.td_receipt(v_loan, (d + interval '1 month')::date, 'CASH', 0, 2000, 0, 'due received', 'TEST-7-due1');
    INSERT INTO loan_interest_date_change (loan_id, old_date, new_date, extra_interest, reason, changed_by)
    VALUES (v_loan, (d + interval '2 months')::date, (d + interval '2 months')::date + 5, 333.33,
            'Salary comes later', pg_temp.td_admin());

    -- 8. The same change, already passed: 2000 + 333.33 + 2000 + 2000
    d := (t - interval '3 months')::date - 12;
    v_loan := pg_temp.td_loan(8, '9000000006', 'Test 100% Traders', 'MONTHLY', 100000, 2, d, 0, 'CASH',
            'Interest date change already passed', 'principal 100000, pending 6333.33');
    INSERT INTO loan_interest_date_change (loan_id, old_date, new_date, extra_interest, reason, changed_by, changed_at)
    VALUES (v_loan, (d + interval '2 months')::date, (d + interval '2 months')::date + 5, 333.33,
            'Salary comes later', pg_temp.td_admin(), d + interval '2 months' - interval '3 days');

    -- 9. Pledged items held
    v_loan := pg_temp.td_loan(9, '9000000007', 'Test Gopal', 'MONTHLY', 150000, 2, t - 12, 200, 'CASH',
            'Two pledged items held', 'principal 150000, pending 0, close needs both items returned or an admin');
    INSERT INTO loan_pledge (loan_id, item_type, description, reference_no, estimated_value, received_date) VALUES
        (v_loan, 'GOLD', 'Gold chain, 24 grams', 'G-01', 160000, t - 12),
        (v_loan, 'VEHICLE', 'Two wheeler with RC book', 'TN00AB1234', 45000, t - 12);

    -- 10. Daily loan with a sample schedule: 100 days of 300
    v_loan := pg_temp.td_loan(10, '9000000002', 'Test Meena Devi', 'DAILY', 30000, 3, t - 20, 50, 'CASH',
            'Daily loan with sample schedule', 'principal 30000, pending 0, 100 instalments');
    INSERT INTO loan_instalment (loan_id, instalment_no, due_date, due_amount)
    SELECT v_loan, i, t - 20 + i, 300 FROM generate_series(1, 100) AS i;

    -- 11. Weekly loan
    PERFORM pg_temp.td_loan(11, '9000000007', 'Test Gopal', 'WEEKLY', 40000, 2.5,
            (t - interval '1 month')::date - 6, 0, 'CASH', 'Weekly loan, one month unpaid',
            'principal 40000, pending 1000');

    -- 12. Closed with a refund, item handed back
    d := (t - interval '2 months')::date - 12;
    v_loan := pg_temp.td_loan(12, '9000000001', 'Test Ravi Kumar', 'MONTHLY', 60000, 2, d, 0, 'CASH',
            'Closed with refund', 'CLOSED, due 60000, refund 600, item returned');
    INSERT INTO loan_pledge (loan_id, item_type, description, estimated_value, received_date, status, returned_date,
                             returned_to)
    VALUES (v_loan, 'GOLD', 'Gold ring, 8 grams', 55000, d, 'RETURNED', t - 4, 'Test Ravi Kumar');
    FOR n IN 1..2 LOOP
        PERFORM pg_temp.td_receipt(v_loan, (d + make_interval(months => n))::date, 'CASH', 0, 1200, 0,
                'due received', 'TEST-12-due' || n);
    END LOOP;
    v_voucher := pg_temp.td_receipt(v_loan, t - 4, 'CASH', 0, 0, 60000, 'loan closed', 'TEST-12-close');
    v_other := pg_temp.td_refund(v_loan, t - 4, 'CASH', 600, 'TEST-12-close');
    UPDATE loan SET status = 'CLOSED' WHERE id = v_loan;
    INSERT INTO loan_closure (loan_id, closure_type, closed_date, total_due, amount_received, amount_waived,
                              receipt_voucher_id, interest_refund, refund_voucher_id)
    VALUES (v_loan, 'CLOSED', t - 4, 60000, 60000, 0, v_voucher, 600, v_other);

    -- 13. Closed while an item is still held, approved by the admin
    d := (t - interval '1 month')::date - 20;
    v_loan := pg_temp.td_loan(13, '9000000003', 'Test Selvi', 'MONTHLY', 80000, 2, d, 0, 'CASH',
            'Closed, item still held', 'CLOSED, 1 item held: return it without approval');
    INSERT INTO loan_pledge (loan_id, item_type, description, reference_no, received_date)
    VALUES (v_loan, 'CHEQUE', 'Signed blank cheque', 'CHQ-000123', d);
    PERFORM pg_temp.td_receipt(v_loan, (d + interval '1 month')::date, 'CASH', 0, 1600, 0, 'due received', 'TEST-13-due1');
    v_voucher := pg_temp.td_receipt(v_loan, t - 10, 'CASH', 0, 0, 80000, 'loan closed', 'TEST-13-close');
    UPDATE loan SET status = 'CLOSED' WHERE id = v_loan;
    INSERT INTO loan_closure (loan_id, closure_type, closed_date, total_due, amount_received, amount_waived,
                              receipt_voucher_id, approved_by)
    VALUES (v_loan, 'CLOSED', t - 10, 80000, 80000, 0, v_voucher, pg_temp.td_admin());

    -- 14. Settled below the principal: 100000 + 6000 interest due, 90000 received
    d := (t - interval '4 months')::date - 8;
    v_loan := pg_temp.td_loan(14, '9000000006', 'Test 100% Traders', 'MONTHLY', 100000, 2, d, 0, 'CASH',
            'Settled, principal waived', 'SETTLED, due 106000, received 90000, waived 16000 (10000 is principal)');
    PERFORM pg_temp.td_receipt(v_loan, (d + interval '1 month')::date, 'CASH', 0, 2000, 0, 'due received', 'TEST-14-due1');
    v_voucher := pg_temp.td_receipt(v_loan, t - 1, 'CASH', 0, 0, 90000, 'loan settled', 'TEST-14-settle');
    SELECT pg_temp.td_voucher(v_loan, 'JOURNAL', t - 1, 'Loan ' || loan_no || ': principal waived',
                              'TEST-14-settle-waiver', ARRAY[pg_temp.td_ledger('WAIVER'), ledger_id],
                              ARRAY[10000, -10000])
      INTO v_other FROM loan WHERE id = v_loan;
    UPDATE loan SET status = 'SETTLED' WHERE id = v_loan;
    INSERT INTO loan_closure (loan_id, closure_type, closed_date, total_due, amount_received, amount_waived, reason,
                              receipt_voucher_id, waiver_voucher_id, approved_by)
    VALUES (v_loan, 'SETTLED', t - 1, 106000, 90000, 16000, 'Business loss', v_voucher, v_other, pg_temp.td_admin());

    -- 15. Settled above the principal: only interest is waived, so there is no waiver voucher
    d := (t - interval '2 months')::date - 8;
    v_loan := pg_temp.td_loan(15, '9000000004', 'Test Arun', 'DAILY', 50000, 2, d, 0, 'CASH',
            'Settled, only interest waived', 'SETTLED, due 52000, received 50500, waived 1500, no waiver voucher');
    v_voucher := pg_temp.td_receipt(v_loan, t - 1, 'CASH', 0, 500, 50000, 'loan settled', 'TEST-15-settle');
    UPDATE loan SET status = 'SETTLED' WHERE id = v_loan;
    INSERT INTO loan_closure (loan_id, closure_type, closed_date, total_due, amount_received, amount_waived, reason,
                              receipt_voucher_id, approved_by)
    VALUES (v_loan, 'SETTLED', t - 1, 52000, 50500, 1500, 'Medical emergency', v_voucher, pg_temp.td_admin());

    -- 16. Old loan: twelve dues paid over two financial years, the last two unpaid
    d := (t - interval '14 months')::date - 5;
    v_loan := pg_temp.td_loan(16, '9000000007', 'Test Gopal', 'MONTHLY', 120000, 2, d, 0, 'CASH',
            'Fourteen months old',
            'principal 120000, pending 4800, 12 receipts; the customer ledger shows only this financial year');
    FOR n IN 1..12 LOOP
        PERFORM pg_temp.td_receipt(v_loan, (d + make_interval(months => n))::date, 'CASH', 0, 2400, 0,
                'due received', 'TEST-16-due' || n);
    END LOOP;
END $$;

-- ---------------------------------------------------------------------------------------------------------
-- The stored balances must equal the voucher lines, as in ApiIntegrationTest
-- ---------------------------------------------------------------------------------------------------------
DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM ledger_balance b
         WHERE b.balance <> (SELECT coalesce(sum(vl.debit - vl.credit), 0)
                               FROM voucher_line vl JOIN voucher v ON v.id = vl.voucher_id
                              WHERE v.status = 'POSTED' AND vl.ledger_id = b.ledger_id)
            OR b.balance <> (SELECT coalesce(sum(d.debit - d.credit), 0)
                               FROM ledger_daily_balance d WHERE d.ledger_id = b.ledger_id)) THEN
        RAISE EXCEPTION 'The stored balances do not match the voucher lines. Nothing was saved';
    END IF;
END $$;

INSERT INTO td_result (no, item, id, expected)
SELECT 100, 'User ' || username, id,
       CASE username WHEN 'test_admin' THEN 'use for FINANCE_DEFAULT_USER_ID and approvedByUserId'
                     ELSE 'not an admin: approval must be refused' END
  FROM app_user WHERE username IN ('test_admin', 'test_manager', 'test_employee')
UNION ALL
SELECT 101, 'Money account ' || code, id, 'use for payFromLedgerId and receivedInLedgerId'
  FROM ledger WHERE code IN ('CASH', 'TEST_BANK')
UNION ALL
SELECT 102, 'Customer without loans', id, 'empty loan list' FROM customer WHERE phone = '9000000008' AND name = 'Test No Loans';

COMMIT;

SELECT no, item, id, loan_no, customer, expected FROM td_result ORDER BY no, id;
