-- Users and security module: rules the database enforces.

-- RULE: login_activity and audit_log are history. Rows can be added,
--       but never changed, deleted or truncated.
CREATE FUNCTION fn_history_is_read_only() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION '% is append only, % is not allowed', TG_TABLE_NAME, TG_OP;
END $$;

CREATE TRIGGER trg_login_activity_read_only
    BEFORE UPDATE OR DELETE ON login_activity
    FOR EACH ROW EXECUTE FUNCTION fn_history_is_read_only();

CREATE TRIGGER trg_login_activity_no_truncate
    BEFORE TRUNCATE ON login_activity
    FOR EACH STATEMENT EXECUTE FUNCTION fn_history_is_read_only();

CREATE TRIGGER trg_audit_log_read_only
    BEFORE UPDATE OR DELETE ON audit_log
    FOR EACH ROW EXECUTE FUNCTION fn_history_is_read_only();

CREATE TRIGGER trg_audit_log_no_truncate
    BEFORE TRUNCATE ON audit_log
    FOR EACH STATEMENT EXECUTE FUNCTION fn_history_is_read_only();
