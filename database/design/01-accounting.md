# Accounting module

Holds the money: chart of accounts, vouchers and balances.

```mermaid
erDiagram
    BRANCH ||--o{ LEDGER : has
    BRANCH ||--o{ VOUCHER : records
    FINANCIAL_YEAR ||--o{ VOUCHER : contains
    FINANCIAL_YEAR ||--o{ VOUCHER_SEQUENCE : numbers
    ACCOUNT_GROUP ||--o{ LEDGER : classifies
    VOUCHER ||--|{ VOUCHER_LINE : has
    LEDGER ||--o{ VOUCHER_LINE : posted_to
    LEDGER ||--|| LEDGER_BALANCE : current
    LEDGER ||--o{ LEDGER_DAILY_BALANCE : by_date
    BRANCH ||--o{ DAY_CLOSE : closes
    LEDGER ||--o{ DAY_CLOSE : counted

    BRANCH {
        bigint id PK
        varchar code UK
        varchar name
        boolean is_active
    }
    FINANCIAL_YEAR {
        bigint id PK
        varchar code UK
        date start_date
        date end_date
        boolean is_closed
    }
    ACCOUNT_GROUP {
        bigint id PK
        varchar name UK
        enum side "LIABILITY ASSET INCOME EXPENSE"
        enum normal_balance "DR CR"
        boolean is_cash_bank
    }
    LEDGER {
        bigint id PK
        bigint group_id FK
        bigint branch_id FK "null if company wide"
        varchar code UK
        varchar name UK
        boolean is_system
        boolean is_active
    }
    VOUCHER {
        bigint id PK
        bigint branch_id FK
        bigint fy_id FK
        bigint loan_id FK "nullable"
        enum type "PAYMENT RECEIPT CONTRA JOURNAL OPENING CLOSING"
        int voucher_no "unique per branch, year, type"
        date voucher_date
        varchar narration
        enum status "DRAFT POSTED CANCELLED"
        enum source "MANUAL LOAN_SCREEN SYSTEM"
        varchar request_id UK "stops double posting"
        varchar cancel_reason
        bigint created_by FK
        bigint cancelled_by FK
        timestamptz created_at
        int version
    }
    VOUCHER_LINE {
        bigint id PK
        bigint voucher_id FK
        int line_no
        bigint ledger_id FK
        decimal debit
        decimal credit
        date bank_date "null until on statement"
    }
    VOUCHER_SEQUENCE {
        bigint branch_id PK
        bigint fy_id PK
        enum type PK
        int last_no
    }
    LEDGER_BALANCE {
        bigint ledger_id PK
        decimal balance "debit positive"
        boolean allow_negative "false for cash and bank"
        timestamptz updated_at
    }
    LEDGER_DAILY_BALANCE {
        bigint ledger_id PK
        bigint branch_id PK
        date txn_date PK
        decimal debit
        decimal credit
    }
    DAY_CLOSE {
        bigint id PK
        bigint branch_id FK
        bigint ledger_id FK
        date close_date
        decimal system_amount
        decimal counted_amount
        varchar remarks "required if amounts differ"
        bigint closed_by FK
    }
```

## Rules

- `VOUCHER_LINE` is the source of truth. The balance tables are stored totals and can be rebuilt from the lines.
- Total debit must equal total credit.
- A payment credits cash or bank, a receipt debits cash or bank, a contra uses only cash and bank, and a journal uses neither.
- Cash and bank balances cannot go below zero.
- A posted voucher is never edited or deleted. Cancel it with a reason and reverse its balances.
- Lock the sequence and balance rows while posting, so two users cannot get the same number or overspend cash.
- `DAY_CLOSE` records the cash matching check. It allows one row per account per day, `UNIQUE (ledger_id, close_date)`, and changes no balance.
- When the counted amount differs from the system amount, `remarks` is required.
- The service updates `LEDGER_BALANCE` and `LEDGER_DAILY_BALANCE` in the same transaction as the voucher.
- On a posted line, only `bank_date` can change, for bank matching.
