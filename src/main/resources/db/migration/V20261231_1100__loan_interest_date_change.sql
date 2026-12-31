-- A customer may ask to pay interest on another date of the month. The loan date never changes:
-- interest due on old_date moves to new_date, and later months follow new_date.
CREATE TABLE loan_interest_date_change (
    id             bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    loan_id        bigint        NOT NULL REFERENCES loan (id),
    old_date       date          NOT NULL,
    new_date       date          NOT NULL,
    extra_interest numeric(15,2) NOT NULL CHECK (extra_interest >= 0),   -- for old_date to new_date; due on old_date
    reason         varchar(300)  NOT NULL CHECK (length(trim(reason)) > 0),
    changed_by     bigint        REFERENCES app_user (id),
    changed_at     timestamptz   NOT NULL DEFAULT now(),
    UNIQUE (loan_id, old_date),
    CHECK (new_date > old_date)
);

CREATE TRIGGER trg_loan_interest_date_change_read_only
    BEFORE UPDATE OR DELETE ON loan_interest_date_change
    FOR EACH ROW EXECUTE FUNCTION fn_history_is_read_only();
