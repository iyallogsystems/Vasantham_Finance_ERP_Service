-- Loan management module: rules the database enforces.
--
--   1. A loan uses a ledger from "Loans & Advances (Asset)".
--   2. The basic facts of a loan never change.
--   3. Loan status and LOAN_CLOSURE always agree; held pledges need an admin to close.
--   4. A loan receipt points to a receipt voucher of the same loan.
--   5. Loan receipts are history: no update or delete.
--   6. Monthly loans have no instalments.

-- RULE 1
CREATE FUNCTION fn_loan_ledger_group() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM ledger l JOIN account_group g ON g.id = l.group_id
                    WHERE l.id = NEW.ledger_id AND g.name = 'Loans & Advances (Asset)') THEN
        RAISE EXCEPTION 'Ledger % is not a loan ledger', NEW.ledger_id;
    END IF;
    RETURN NEW;
END $$;

CREATE TRIGGER trg_loan_ledger_group
    BEFORE INSERT ON loan
    FOR EACH ROW EXECUTE FUNCTION fn_loan_ledger_group();

-- RULE 2: status, collection type and rate may change; these may not.
CREATE FUNCTION fn_loan_facts_locked() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF (NEW.loan_no, NEW.customer_id, NEW.branch_id, NEW.ledger_id, NEW.principal_amount, NEW.loan_date)
       IS DISTINCT FROM
       (OLD.loan_no, OLD.customer_id, OLD.branch_id, OLD.ledger_id, OLD.principal_amount, OLD.loan_date) THEN
        RAISE EXCEPTION 'Number, customer, branch, ledger, amount and date of loan % cannot be changed', OLD.loan_no;
    END IF;
    RETURN NEW;
END $$;

CREATE TRIGGER trg_loan_facts_locked
    BEFORE UPDATE ON loan
    FOR EACH ROW EXECUTE FUNCTION fn_loan_facts_locked();

-- RULE 3: checked at COMMIT, so the closure row and the status can be saved in any order.
CREATE FUNCTION fn_check_loan_closure() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    v_loan_id  bigint;
    v_status   text;
    v_type     text;
    v_approver bigint;
BEGIN
    IF TG_TABLE_NAME = 'loan' THEN
        v_loan_id := NEW.id;
    ELSIF TG_OP = 'DELETE' THEN
        v_loan_id := OLD.loan_id;
    ELSE
        v_loan_id := NEW.loan_id;
    END IF;

    SELECT status INTO v_status FROM loan WHERE id = v_loan_id;
    SELECT closure_type, approved_by INTO v_type, v_approver FROM loan_closure WHERE loan_id = v_loan_id;

    IF v_status IS DISTINCT FROM coalesce(v_type, 'ACTIVE') THEN
        RAISE EXCEPTION 'Loan % status % does not match its closure record', v_loan_id, v_status;
    END IF;

    IF v_status <> 'ACTIVE'
       AND EXISTS (SELECT 1 FROM loan_pledge WHERE loan_id = v_loan_id AND status = 'HELD')
       AND NOT EXISTS (SELECT 1 FROM user_role ur JOIN role r ON r.id = ur.role_id
                        WHERE ur.user_id = v_approver AND r.name = 'ADMIN') THEN
        RAISE EXCEPTION 'Loan % still holds a pledged item; return it or get admin approval', v_loan_id;
    END IF;
    RETURN NULL;
END $$;

CREATE CONSTRAINT TRIGGER trg_loan_status_matches
    AFTER INSERT OR UPDATE OF status ON loan
    DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION fn_check_loan_closure();

CREATE CONSTRAINT TRIGGER trg_loan_closure_matches
    AFTER INSERT OR UPDATE OR DELETE ON loan_closure
    DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION fn_check_loan_closure();

-- RULE 4
CREATE FUNCTION fn_loan_receipt_voucher() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM voucher
                    WHERE id = NEW.voucher_id AND loan_id = NEW.loan_id AND type = 'RECEIPT') THEN
        RAISE EXCEPTION 'Voucher % is not a receipt of loan %', NEW.voucher_id, NEW.loan_id;
    END IF;
    RETURN NEW;
END $$;

CREATE TRIGGER trg_loan_receipt_voucher
    BEFORE INSERT ON loan_receipt
    FOR EACH ROW EXECUTE FUNCTION fn_loan_receipt_voucher();

-- RULE 5: to undo a receipt, cancel its voucher. Reports skip cancelled vouchers.
CREATE TRIGGER trg_loan_receipt_read_only
    BEFORE UPDATE OR DELETE ON loan_receipt
    FOR EACH ROW EXECUTE FUNCTION fn_history_is_read_only();

-- RULE 6: weekly loans are left open until the client confirms how they work.
CREATE FUNCTION fn_instalment_loan_type() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF EXISTS (SELECT 1 FROM loan WHERE id = NEW.loan_id AND collection_type = 'MONTHLY') THEN
        RAISE EXCEPTION 'Monthly loan % cannot have instalments', NEW.loan_id;
    END IF;
    RETURN NEW;
END $$;

CREATE TRIGGER trg_instalment_loan_type
    BEFORE INSERT OR UPDATE OF loan_id ON loan_instalment
    FOR EACH ROW EXECUTE FUNCTION fn_instalment_loan_type();
