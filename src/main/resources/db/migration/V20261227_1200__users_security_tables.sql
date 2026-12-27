-- Users and security module: tables, constraints and indexes.

CREATE TABLE app_user (
    id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    branch_id     bigint       NOT NULL REFERENCES branch (id),
    username      varchar(50)  NOT NULL CHECK (length(trim(username)) > 0),
    password_hash varchar(255) NOT NULL CHECK (length(password_hash) > 0),   -- never a plain password
    is_active     boolean      NOT NULL DEFAULT true
);
CREATE UNIQUE INDEX ux_app_user_username ON app_user (lower(username));     -- "Ravi" = "ravi"
CREATE INDEX ix_app_user_branch ON app_user (branch_id);

CREATE TABLE role (
    id   bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name varchar(20) NOT NULL UNIQUE CHECK (name IN ('ADMIN', 'MANAGER', 'EMPLOYEE'))
);

CREATE TABLE permission (
    id   bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    code varchar(50) NOT NULL UNIQUE CHECK (code ~ '^[A-Z][A-Z0-9_]*$')     -- e.g. DUE_ENTRY
);

CREATE TABLE user_role (
    user_id bigint NOT NULL REFERENCES app_user (id),
    role_id bigint NOT NULL REFERENCES role (id),
    PRIMARY KEY (user_id, role_id)
);
CREATE INDEX ix_user_role_role ON user_role (role_id);

CREATE TABLE role_permission (
    role_id       bigint NOT NULL REFERENCES role (id),
    permission_id bigint NOT NULL REFERENCES permission (id),
    PRIMARY KEY (role_id, permission_id)
);
CREATE INDEX ix_role_permission_permission ON role_permission (permission_id);

CREATE TABLE login_activity (
    id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id    bigint      NOT NULL REFERENCES app_user (id),
    login_at   timestamptz NOT NULL DEFAULT now(),
    ip_address varchar(45),                                                  -- fits IPv6
    success    boolean     NOT NULL
);
CREATE INDEX ix_login_activity_user ON login_activity (user_id, login_at DESC);
CREATE INDEX ix_login_activity_date ON login_activity (login_at);

CREATE TABLE audit_log (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id     bigint      REFERENCES app_user (id),                        -- null = system job
    entity_name varchar(50) NOT NULL CHECK (length(trim(entity_name)) > 0),
    entity_id   bigint      NOT NULL,
    action      varchar(30) NOT NULL CHECK (length(trim(action)) > 0),
    old_value   jsonb,
    new_value   jsonb,
    created_at  timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ix_audit_log_entity ON audit_log (entity_name, entity_id, created_at);
CREATE INDEX ix_audit_log_user ON audit_log (user_id, created_at);
CREATE INDEX ix_audit_log_date ON audit_log (created_at);

-- Links from the accounting tables, possible now that app_user exists.
ALTER TABLE voucher
    ADD CONSTRAINT fk_voucher_created_by   FOREIGN KEY (created_by)   REFERENCES app_user (id),
    ADD CONSTRAINT fk_voucher_cancelled_by FOREIGN KEY (cancelled_by) REFERENCES app_user (id);
ALTER TABLE day_close
    ADD CONSTRAINT fk_day_close_closed_by  FOREIGN KEY (closed_by)    REFERENCES app_user (id);
