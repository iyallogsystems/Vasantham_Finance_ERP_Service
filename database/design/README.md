# Finance ERP database design

Target database: PostgreSQL. This is a design only; no tables have been created.

In the diagrams, `enum` columns can be PostgreSQL enum types or `varchar` with a `CHECK` constraint, and `id` columns are `bigint generated always as identity`.

| Module | File |
|---|---|
| Accounting | [01-accounting.md](01-accounting.md) |
| Loan management | [02-loan-management.md](02-loan-management.md) |
| Users and security | [03-users-security.md](03-users-security.md) |

## Links between accounting and loan management

```mermaid
erDiagram
    LEDGER ||--o| LOAN : "LOAN.ledger_id"
    LOAN ||--o{ VOUCHER : "VOUCHER.loan_id"
    VOUCHER ||--o| LOAN_RECEIPT : "LOAN_RECEIPT.voucher_id"
    LOAN ||--o{ LOAN_RECEIPT : "LOAN_RECEIPT.loan_id"
    LOAN ||--o| LOAN_CLOSURE : "LOAN_CLOSURE.loan_id"
    VOUCHER ||--o| LOAN_CLOSURE : "receipt_voucher_id"
    VOUCHER ||--o| LOAN_CLOSURE : "waiver_voucher_id"
    VOUCHER ||--|{ VOUCHER_LINE : "VOUCHER_LINE.voucher_id"
    LEDGER ||--o{ VOUCHER_LINE : "VOUCHER_LINE.ledger_id"
```

Columns such as `created_by` and `approved_by` point to `APP_USER`.

## Transaction flow

All calls are synchronous REST. There is no WebSocket; users refresh to see the latest data.

```mermaid
flowchart TD
    U["User: React UI"] -->|REST request| API["Spring Boot API: login and permission check"]
    API --> T{Action}

    T -->|Create loan| L1["Save CUSTOMER, LOAN, LOAN_GUARANTOR, LEDGER"]
    L1 --> L2["Payment voucher, plus Receipt for document charge"]
    T -->|Due entry| D1["Allocate: default, interest, principal"]
    D1 --> D2["LOAN_RECEIPT and Receipt voucher"]
    T -->|Close or settle| C1["LOAN_CLOSURE, Receipt voucher, waiver Journal"]
    T -->|Manual voucher| M1["Payment, Receipt, Contra or Journal"]

    L2 --> V
    D2 --> V
    C1 --> V
    M1 --> V

    V{"Valid and balanced?"}
    V -->|No| R["Roll back, return error"]
    V -->|Yes| P["Commit: VOUCHER, VOUCHER_LINE, balances, AUDIT_LOG"]
    P -->|REST response| U
    R -->|REST response| U
```

Each action is saved in one database transaction. A nightly job fills `LOAN_INTEREST_ACCRUAL`.
