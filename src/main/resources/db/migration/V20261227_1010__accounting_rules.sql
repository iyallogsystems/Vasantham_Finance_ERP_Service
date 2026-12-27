-- Accounting module: rules the database enforces.
-- The service still updates the balance tables when it posts or cancels a voucher.
--
-- Rules in this file:
--   1. Each ledger gets a balance row; cash and bank cannot go below zero.
--   2. A posted voucher can only be cancelled.
--   3. Lines of a posted voucher are locked, except bank_date.
--   4. A posted voucher must balance and follow the rules of its type.
--
-- A "function" holds the logic. A "trigger" says when the database runs it.

-- RULE 1: every ledger gets a balance row; cash and bank may not go negative.
-- When:    a ledger is added, or moved to another account group.
-- How:     allow_negative is false for cash and bank groups. The CHECK constraint
--          on ledger_balance then rejects any update that takes them below zero.
-- Example: paying 500 from a cash ledger that holds 300 fails.
CREATE FUNCTION fn_ledger_balance_row() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO ledger_balance (ledger_id, allow_negative)
    SELECT NEW.id, NOT g.is_cash_bank FROM account_group g WHERE g.id = NEW.group_id
    ON CONFLICT (ledger_id) DO UPDATE SET allow_negative = EXCLUDED.allow_negative;
    RETURN NULL;
END $$;

CREATE TRIGGER trg_ledger_balance_row
    AFTER INSERT OR UPDATE OF group_id ON ledger
    FOR EACH ROW EXECUTE FUNCTION fn_ledger_balance_row();

-- RULE 2: a posted voucher can only be cancelled, never edited or deleted.
-- When:    before any update or delete on voucher.
-- Allowed: any change to a DRAFT; POSTED to CANCELLED, keeping branch, year,
--          type, number, date and loan the same (the reason is required by a CHECK).
-- Blocked: everything else, including changes to a CANCELLED voucher.
CREATE FUNCTION fn_voucher_guard() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF OLD.status = 'DRAFT' THEN
        RETURN CASE WHEN TG_OP = 'DELETE' THEN OLD ELSE NEW END;
    END IF;
    IF TG_OP = 'UPDATE' AND OLD.status = 'POSTED' AND NEW.status = 'CANCELLED'
       AND (NEW.branch_id, NEW.fy_id, NEW.type, NEW.voucher_no, NEW.voucher_date, NEW.loan_id)
           IS NOT DISTINCT FROM
           (OLD.branch_id, OLD.fy_id, OLD.type, OLD.voucher_no, OLD.voucher_date, OLD.loan_id) THEN
        RETURN NEW;
    END IF;
    RAISE EXCEPTION 'Voucher % is %, it cannot be changed', OLD.id, OLD.status;
END $$;

CREATE TRIGGER trg_voucher_guard
    BEFORE UPDATE OR DELETE ON voucher
    FOR EACH ROW EXECUTE FUNCTION fn_voucher_guard();

-- RULE 3: lines of a posted voucher stay locked, except that bank_date may be set or cleared.
--   DRAFT voucher:     any change is allowed.
--   POSTED voucher:    only bank_date may change, and not to before the voucher date.
--   CANCELLED voucher: nothing may change.
-- When: before any update or delete on voucher_line.
CREATE FUNCTION fn_voucher_line_guard() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    v_status text;
    v_date   date;
BEGIN
    SELECT status, voucher_date INTO v_status, v_date FROM voucher WHERE id = OLD.voucher_id;
    IF v_status = 'DRAFT' THEN
        RETURN CASE WHEN TG_OP = 'DELETE' THEN OLD ELSE NEW END;
    END IF;
    IF TG_OP = 'UPDATE' AND v_status = 'POSTED'
       AND (NEW.id, NEW.voucher_id, NEW.line_no, NEW.ledger_id, NEW.debit, NEW.credit)
           IS NOT DISTINCT FROM
           (OLD.id, OLD.voucher_id, OLD.line_no, OLD.ledger_id, OLD.debit, OLD.credit) THEN
        IF NEW.bank_date < v_date THEN
            RAISE EXCEPTION 'Bank date % is before the voucher date %', NEW.bank_date, v_date;
        END IF;
        RETURN NEW;
    END IF;
    RAISE EXCEPTION 'Lines of posted voucher % cannot be changed', OLD.voucher_id;
END $$;

CREATE TRIGGER trg_voucher_line_guard
    BEFORE UPDATE OR DELETE ON voucher_line
    FOR EACH ROW EXECUTE FUNCTION fn_voucher_line_guard();

-- RULE 4: checks one voucher. Only POSTED vouchers are checked.
--   a. At least two lines, and total debit = total credit.
--   b. PAYMENT: at least one cash or bank line is a credit (money goes out).
--   c. RECEIPT: at least one cash or bank line is a debit (money comes in).
--   d. CONTRA:  every line is cash or bank (moving your own money).
--   e. JOURNAL: no line is cash or bank (adjustments only).
--   OPENING and CLOSING vouchers need only (a).
-- In the counts below: dr/cr = totals, cash_lines = lines on cash or bank,
-- cash_dr/cash_cr = how many of those are debits or credits.
CREATE FUNCTION fn_check_voucher(p_voucher_id bigint) RETURNS void LANGUAGE plpgsql AS $$
DECLARE
    v_type   text;
    v_status text;
    r        record;
BEGIN
    SELECT type, status INTO v_type, v_status FROM voucher WHERE id = p_voucher_id;
    IF v_status IS DISTINCT FROM 'POSTED' THEN
        RETURN;
    END IF;

    SELECT count(*)                                                   AS lines,
           coalesce(sum(l.debit), 0)                                  AS dr,
           coalesce(sum(l.credit), 0)                                 AS cr,
           count(*) FILTER (WHERE g.is_cash_bank)                     AS cash_lines,
           count(*) FILTER (WHERE g.is_cash_bank AND l.debit > 0)     AS cash_dr,
           count(*) FILTER (WHERE g.is_cash_bank AND l.credit > 0)    AS cash_cr
      INTO r
      FROM voucher_line l
      JOIN ledger d        ON d.id = l.ledger_id
      JOIN account_group g ON g.id = d.group_id
     WHERE l.voucher_id = p_voucher_id;

    IF r.lines < 2 OR r.dr <> r.cr THEN
        RAISE EXCEPTION 'Voucher % is not balanced: debit %, credit %', p_voucher_id, r.dr, r.cr;
    END IF;
    IF v_type = 'PAYMENT' AND r.cash_cr = 0 THEN
        RAISE EXCEPTION 'A payment must credit cash or bank';
    ELSIF v_type = 'RECEIPT' AND r.cash_dr = 0 THEN
        RAISE EXCEPTION 'A receipt must debit cash or bank';
    ELSIF v_type = 'CONTRA' AND r.cash_lines <> r.lines THEN
        RAISE EXCEPTION 'A contra uses only cash and bank ledgers';
    ELSIF v_type = 'JOURNAL' AND r.cash_lines > 0 THEN
        RAISE EXCEPTION 'A journal cannot use cash or bank';
    END IF;
END $$;

-- Runs RULE 4 for the voucher that was touched, whether the change was to the
-- voucher itself or to one of its lines.
CREATE FUNCTION fn_voucher_check_trigger() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_TABLE_NAME = 'voucher' THEN
        PERFORM fn_check_voucher(NEW.id);
    ELSE
        PERFORM fn_check_voucher(NEW.voucher_id);
    END IF;
    RETURN NULL;
END $$;

-- DEFERRED: the check waits until COMMIT. Otherwise the first line inserted would
-- fail, because its other side is not there yet. If it fails, nothing is saved.
CREATE CONSTRAINT TRIGGER trg_voucher_balanced
    AFTER INSERT OR UPDATE ON voucher
    DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION fn_voucher_check_trigger();

CREATE CONSTRAINT TRIGGER trg_voucher_line_balanced
    AFTER INSERT OR UPDATE ON voucher_line
    DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION fn_voucher_check_trigger();
