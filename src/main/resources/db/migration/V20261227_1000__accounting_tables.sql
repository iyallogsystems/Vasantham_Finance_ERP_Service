-- Accounting module: tables.
-- loan_id, created_by, cancelled_by and closed_by get their foreign keys
-- in the loan and users migrations, once those tables exist.

CREATE TABLE branch (
    id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    code       varchar(20)  NOT NULL UNIQUE,
    name       varchar(100) NOT NULL,
    is_active  boolean      NOT NULL DEFAULT true
);

CREATE TABLE financial_year (
    id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    code       varchar(10) NOT NULL UNIQUE,
    start_date date        NOT NULL,
    end_date   date        NOT NULL,
    is_closed  boolean     NOT NULL DEFAULT false,
    CHECK (end_date > start_date),
    EXCLUDE USING gist (daterange(start_date, end_date, '[]') WITH &&)
);

CREATE TABLE account_group (
    id             bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name           varchar(100) NOT NULL UNIQUE,
    side           varchar(10)  NOT NULL CHECK (side IN ('LIABILITY', 'ASSET', 'INCOME', 'EXPENSE')),
    normal_balance varchar(2)   NOT NULL CHECK (normal_balance IN ('DR', 'CR')),
    is_cash_bank   boolean      NOT NULL DEFAULT false
);

CREATE TABLE ledger (
    id        bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    group_id  bigint       NOT NULL REFERENCES account_group (id),
    branch_id bigint       REFERENCES branch (id),          -- null = company wide
    code      varchar(30)  NOT NULL UNIQUE,
    name      varchar(150) NOT NULL,
    is_system boolean      NOT NULL DEFAULT false,
    is_active boolean      NOT NULL DEFAULT true
);
CREATE UNIQUE INDEX ux_ledger_name ON ledger (lower(name));
CREATE INDEX ix_ledger_group ON ledger (group_id);

CREATE TABLE voucher (
    id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    branch_id     bigint       NOT NULL REFERENCES branch (id),
    fy_id         bigint       NOT NULL REFERENCES financial_year (id),
    loan_id       bigint,
    type          varchar(10)  NOT NULL CHECK (type IN ('PAYMENT', 'RECEIPT', 'CONTRA', 'JOURNAL', 'OPENING', 'CLOSING')),
    voucher_no    integer      NOT NULL CHECK (voucher_no > 0),
    voucher_date  date         NOT NULL,
    narration     varchar(500),
    status        varchar(10)  NOT NULL DEFAULT 'POSTED' CHECK (status IN ('DRAFT', 'POSTED', 'CANCELLED')),
    source        varchar(15)  NOT NULL DEFAULT 'MANUAL' CHECK (source IN ('MANUAL', 'LOAN_SCREEN', 'SYSTEM')),
    request_id    varchar(64)  UNIQUE,                      -- stops double posting
    cancel_reason varchar(300),
    created_by    bigint,
    cancelled_by  bigint,
    created_at    timestamptz  NOT NULL DEFAULT now(),
    version       integer      NOT NULL DEFAULT 0,
    UNIQUE (branch_id, fy_id, type, voucher_no),
    CHECK (status <> 'CANCELLED' OR length(trim(coalesce(cancel_reason, ''))) > 0)
);
CREATE INDEX ix_voucher_date ON voucher (voucher_date);
CREATE INDEX ix_voucher_loan ON voucher (loan_id) WHERE loan_id IS NOT NULL;

CREATE TABLE voucher_line (
    id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    voucher_id bigint        NOT NULL REFERENCES voucher (id),
    line_no    integer       NOT NULL,
    ledger_id  bigint        NOT NULL REFERENCES ledger (id),
    debit      numeric(15,2) NOT NULL DEFAULT 0,
    credit     numeric(15,2) NOT NULL DEFAULT 0,
    bank_date  date,                                        -- bank matching; null = not on statement
    UNIQUE (voucher_id, line_no),
    CHECK (debit >= 0 AND credit >= 0 AND (debit = 0) <> (credit = 0))
);
CREATE INDEX ix_voucher_line_ledger ON voucher_line (ledger_id);

CREATE TABLE voucher_sequence (
    branch_id bigint      NOT NULL REFERENCES branch (id),
    fy_id     bigint      NOT NULL REFERENCES financial_year (id),
    type      varchar(10) NOT NULL CHECK (type IN ('PAYMENT', 'RECEIPT', 'CONTRA', 'JOURNAL', 'OPENING', 'CLOSING')),
    last_no   integer     NOT NULL DEFAULT 0,
    PRIMARY KEY (branch_id, fy_id, type)
);

CREATE TABLE ledger_balance (
    ledger_id      bigint        PRIMARY KEY REFERENCES ledger (id),
    balance        numeric(15,2) NOT NULL DEFAULT 0,        -- debit positive
    allow_negative boolean       NOT NULL,
    updated_at     timestamptz   NOT NULL DEFAULT now(),
    CONSTRAINT ck_cash_bank_not_negative CHECK (allow_negative OR balance >= 0)
);

-- Daily totals per ledger and branch. The service updates this with ledger_balance
-- when it posts a voucher (upsert) or cancels one (plain UPDATE, subtracting).
CREATE TABLE ledger_daily_balance (
    ledger_id bigint        NOT NULL REFERENCES ledger (id),
    branch_id bigint        NOT NULL REFERENCES branch (id),
    txn_date  date          NOT NULL,
    debit     numeric(15,2) NOT NULL DEFAULT 0,
    credit    numeric(15,2) NOT NULL DEFAULT 0,
    PRIMARY KEY (ledger_id, branch_id, txn_date),
    CHECK (debit >= 0 AND credit >= 0)
);

CREATE TABLE day_close (
    id             bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    branch_id      bigint        NOT NULL REFERENCES branch (id),
    ledger_id      bigint        NOT NULL REFERENCES ledger (id),
    close_date     date          NOT NULL,
    system_amount  numeric(15,2) NOT NULL,
    counted_amount numeric(15,2) NOT NULL,
    remarks        varchar(300),
    closed_by      bigint,
    UNIQUE (ledger_id, close_date),
    CHECK (counted_amount = system_amount OR length(trim(coalesce(remarks, ''))) > 0)
);
