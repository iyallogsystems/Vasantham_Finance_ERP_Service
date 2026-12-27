-- Loan management module: sequences, tables, constraints and indexes.

-- Numbers shown to users. A rolled back save can leave a gap.
CREATE SEQUENCE customer_code_seq START 1;
CREATE SEQUENCE loan_no_seq START 101;

CREATE TABLE customer (
    id             bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    customer_code  varchar(20)  NOT NULL UNIQUE DEFAULT 'C' || lpad(nextval('customer_code_seq')::text, 5, '0'),
    name           varchar(100) NOT NULL CHECK (length(trim(name)) > 0),
    phone          varchar(10)  NOT NULL CHECK (phone ~ '^[0-9]{10}$'),
    address        varchar(300),
    aadhaar_no_enc varchar(255),                                  -- encrypted by the service
    aadhaar_last4  varchar(4)   CHECK (aadhaar_last4 ~ '^[0-9]{4}$'),
    pan_no_enc     varchar(255),
    pan_last4      varchar(4)   CHECK (pan_last4 ~ '^[A-Z0-9]{4}$'),
    created_at     timestamptz  NOT NULL DEFAULT now(),
    CHECK (aadhaar_no_enc IS NULL OR aadhaar_last4 IS NOT NULL),
    CHECK (pan_no_enc IS NULL OR pan_last4 IS NOT NULL)
);
ALTER SEQUENCE customer_code_seq OWNED BY customer.customer_code;
CREATE INDEX ix_customer_phone ON customer (phone);               -- not unique: families share phones
CREATE INDEX ix_customer_name ON customer (lower(name));

CREATE TABLE loan (
    id               bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    loan_no          integer       NOT NULL UNIQUE DEFAULT nextval('loan_no_seq'),
    customer_id      bigint        NOT NULL REFERENCES customer (id),
    branch_id        bigint        NOT NULL REFERENCES branch (id),
    ledger_id        bigint        NOT NULL UNIQUE REFERENCES ledger (id),   -- one ledger per loan
    collection_type  varchar(10)   NOT NULL CHECK (collection_type IN ('DAILY', 'WEEKLY', 'MONTHLY')),
    principal_amount numeric(15,2) NOT NULL CHECK (principal_amount > 0),
    monthly_rate     numeric(5,2)  NOT NULL CHECK (monthly_rate > 0),
    document_charge  numeric(15,2) NOT NULL DEFAULT 0 CHECK (document_charge >= 0),
    loan_date        date          NOT NULL,
    status           varchar(10)   NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'CLOSED', 'SETTLED')),
    created_by       bigint        NOT NULL REFERENCES app_user (id),
    version          integer       NOT NULL DEFAULT 0,
    UNIQUE (id, customer_id)                                      -- used by document
);
ALTER SEQUENCE loan_no_seq OWNED BY loan.loan_no;
CREATE INDEX ix_loan_customer ON loan (customer_id);
CREATE INDEX ix_loan_branch ON loan (branch_id);
CREATE INDEX ix_loan_status_type ON loan (status, collection_type);
CREATE INDEX ix_loan_date ON loan (loan_date);

CREATE TABLE loan_guarantor (
    id           bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    loan_id      bigint       NOT NULL REFERENCES loan (id),
    name         varchar(100) NOT NULL CHECK (length(trim(name)) > 0),
    phone        varchar(10)  CHECK (phone ~ '^[0-9]{10}$'),
    relationship varchar(50)
);
CREATE INDEX ix_loan_guarantor_loan ON loan_guarantor (loan_id);

CREATE TABLE loan_interest_accrual (
    loan_id        bigint        NOT NULL REFERENCES loan (id),
    accrual_date   date          NOT NULL,
    principal_base numeric(15,2) NOT NULL CHECK (principal_base >= 0),
    rate           numeric(5,2)  NOT NULL CHECK (rate > 0),
    day_count      integer       NOT NULL CHECK (day_count BETWEEN 0 AND 3),  -- 30 day month
    amount         numeric(15,4) NOT NULL CHECK (amount >= 0),
    PRIMARY KEY (loan_id, accrual_date)                           -- one accrual per day
);

CREATE TABLE loan_instalment (
    id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    loan_id       bigint        NOT NULL REFERENCES loan (id),
    instalment_no integer       NOT NULL CHECK (instalment_no > 0),
    due_date      date          NOT NULL,
    due_amount    numeric(15,2) NOT NULL CHECK (due_amount > 0),
    paid_amount   numeric(15,2) NOT NULL DEFAULT 0,
    UNIQUE (loan_id, instalment_no),
    CHECK (paid_amount >= 0 AND paid_amount <= due_amount)
);
CREATE INDEX ix_loan_instalment_pending ON loan_instalment (due_date) WHERE paid_amount < due_amount;

CREATE TABLE loan_default_charge (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    loan_id     bigint        NOT NULL REFERENCES loan (id),
    charge_date date          NOT NULL,
    amount      numeric(15,2) NOT NULL CHECK (amount > 0),
    reason      varchar(300)
);
CREATE INDEX ix_loan_default_charge_loan ON loan_default_charge (loan_id);

CREATE TABLE loan_receipt (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    loan_id         bigint        NOT NULL REFERENCES loan (id),
    voucher_id      bigint        NOT NULL UNIQUE REFERENCES voucher (id),
    receipt_date    date          NOT NULL,
    amount_received numeric(15,2) NOT NULL CHECK (amount_received > 0),
    default_paid    numeric(15,2) NOT NULL DEFAULT 0 CHECK (default_paid >= 0),
    interest_paid   numeric(15,2) NOT NULL DEFAULT 0 CHECK (interest_paid >= 0),
    principal_paid  numeric(15,2) NOT NULL DEFAULT 0 CHECK (principal_paid >= 0),
    CHECK (amount_received = default_paid + interest_paid + principal_paid)
);
CREATE INDEX ix_loan_receipt_loan ON loan_receipt (loan_id, receipt_date);
CREATE INDEX ix_loan_receipt_date ON loan_receipt (receipt_date);

CREATE TABLE loan_closure (
    loan_id            bigint        PRIMARY KEY REFERENCES loan (id),
    closure_type       varchar(10)   NOT NULL CHECK (closure_type IN ('CLOSED', 'SETTLED')),
    closed_date        date          NOT NULL,
    total_due          numeric(15,2) NOT NULL CHECK (total_due >= 0),
    amount_received    numeric(15,2) NOT NULL CHECK (amount_received >= 0),
    amount_waived      numeric(15,2) NOT NULL CHECK (amount_waived >= 0),
    reason             varchar(300),
    receipt_voucher_id bigint        UNIQUE REFERENCES voucher (id),
    waiver_voucher_id  bigint        UNIQUE REFERENCES voucher (id),
    approved_by        bigint        REFERENCES app_user (id),
    CHECK (amount_waived = total_due - amount_received),
    CHECK (closure_type <> 'CLOSED' OR amount_waived = 0),
    CHECK (closure_type <> 'SETTLED' OR (amount_waived > 0 AND approved_by IS NOT NULL
                                         AND length(trim(coalesce(reason, ''))) > 0))
);
CREATE INDEX ix_loan_closure_date ON loan_closure (closed_date);

CREATE TABLE loan_pledge (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    loan_id         bigint       NOT NULL REFERENCES loan (id),
    item_type       varchar(20)  NOT NULL CHECK (item_type IN
                        ('GOLD', 'LAND', 'PROPERTY', 'VEHICLE', 'CHEQUE', 'PROMISSORY_NOTE', 'OTHER')),
    description     varchar(300) NOT NULL CHECK (length(trim(description)) > 0),
    reference_no    varchar(100),
    estimated_value numeric(15,2) CHECK (estimated_value >= 0),
    received_date   date         NOT NULL,
    status          varchar(10)  NOT NULL DEFAULT 'HELD' CHECK (status IN ('HELD', 'RETURNED')),
    returned_date   date,
    returned_to     varchar(100),
    UNIQUE (id, loan_id),                                         -- used by document
    CHECK ((status = 'HELD' AND returned_date IS NULL AND returned_to IS NULL)
        OR (status = 'RETURNED' AND returned_date IS NOT NULL AND returned_to IS NOT NULL
            AND returned_date >= received_date))
);
CREATE INDEX ix_loan_pledge_loan ON loan_pledge (loan_id);
CREATE INDEX ix_loan_pledge_held ON loan_pledge (received_date) WHERE status = 'HELD';

CREATE TABLE document (
    id           bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    customer_id  bigint       NOT NULL REFERENCES customer (id),
    loan_id      bigint,
    pledge_id    bigint,
    doc_type     varchar(10)  NOT NULL CHECK (doc_type IN ('AADHAAR', 'PAN', 'PHOTO', 'PLEDGE', 'OTHER')),
    file_name    varchar(255) NOT NULL,
    storage_key  varchar(500) NOT NULL UNIQUE,
    content_type varchar(100) NOT NULL,
    file_size    bigint       NOT NULL CHECK (file_size > 0),
    uploaded_by  bigint       NOT NULL REFERENCES app_user (id),
    uploaded_at  timestamptz  NOT NULL DEFAULT now(),
    -- the loan must be this customer's, and the pledge must be that loan's
    FOREIGN KEY (loan_id, customer_id) REFERENCES loan (id, customer_id),
    FOREIGN KEY (pledge_id, loan_id)   REFERENCES loan_pledge (id, loan_id),
    CHECK (pledge_id IS NULL OR loan_id IS NOT NULL)
);
CREATE INDEX ix_document_customer ON document (customer_id);
CREATE INDEX ix_document_loan ON document (loan_id) WHERE loan_id IS NOT NULL;
CREATE INDEX ix_document_pledge ON document (pledge_id) WHERE pledge_id IS NOT NULL;

-- Link from the accounting tables, possible now that loan exists.
ALTER TABLE voucher
    ADD CONSTRAINT fk_voucher_loan FOREIGN KEY (loan_id) REFERENCES loan (id);
