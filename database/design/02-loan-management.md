# Loan management module

Holds the business details of customers and loans. `BRANCH`, `LEDGER` and `VOUCHER` belong to the [accounting module](01-accounting.md).

```mermaid
erDiagram
    CUSTOMER ||--o{ LOAN : takes
    BRANCH ||--o{ LOAN : issues
    LEDGER ||--o| LOAN : principal_account
    LOAN ||--o{ LOAN_GUARANTOR : secured_by
    LOAN ||--o{ LOAN_INTEREST_ACCRUAL : accrues
    LOAN ||--o{ LOAN_INSTALMENT : "daily loans only"
    LOAN ||--o{ LOAN_DEFAULT_CHARGE : charged
    LOAN ||--o{ LOAN_INTEREST_DATE_CHANGE : moves
    LOAN ||--o{ LOAN_RECEIPT : collects
    LOAN ||--o| LOAN_CLOSURE : ends_with
    LOAN ||--o{ VOUCHER : generates
    VOUCHER ||--o| LOAN_RECEIPT : accounted_by
    LOAN ||--o{ LOAN_PLEDGE : holds
    CUSTOMER ||--o{ DOCUMENT : provides
    LOAN ||--o{ DOCUMENT : has
    LOAN_PLEDGE ||--o{ DOCUMENT : proved_by

    CUSTOMER {
        bigint id PK
        varchar customer_code UK
        varchar name
        varchar phone
        varchar address
        varchar aadhaar_no_enc "encrypted"
        varchar aadhaar_last4 "shown on screens"
        varchar pan_no_enc "encrypted"
        varchar pan_last4 "shown on screens"
        timestamptz created_at
    }
    LOAN {
        bigint id PK
        int loan_no UK
        bigint customer_id FK
        bigint branch_id FK
        bigint ledger_id FK,UK
        enum collection_type "DAILY WEEKLY MONTHLY"
        decimal principal_amount
        decimal monthly_rate
        decimal document_charge
        date loan_date
        enum status "ACTIVE CLOSED SETTLED"
        bigint created_by FK
        int version
    }
    DOCUMENT {
        bigint id PK
        bigint customer_id FK
        bigint loan_id FK "nullable"
        bigint pledge_id FK "nullable"
        enum doc_type "AADHAAR PAN PHOTO PLEDGE OTHER"
        varchar file_name
        varchar storage_key "where the file is kept"
        varchar content_type
        bigint file_size
        bigint uploaded_by FK
        timestamptz uploaded_at
    }
    LOAN_PLEDGE {
        bigint id PK
        bigint loan_id FK
        enum item_type "GOLD LAND PROPERTY VEHICLE CHEQUE PROMISSORY_NOTE OTHER"
        varchar description
        varchar reference_no
        decimal estimated_value
        date received_date
        enum status "HELD RETURNED"
        date returned_date
        varchar returned_to
    }
    LOAN_GUARANTOR {
        bigint id PK
        bigint loan_id FK
        varchar name
        varchar phone
        varchar relationship
    }
    LOAN_INTEREST_ACCRUAL {
        bigint loan_id PK
        date accrual_date PK
        decimal principal_base
        decimal rate
        int day_count "30 day month"
        decimal amount
    }
    LOAN_INSTALMENT {
        bigint id PK
        bigint loan_id FK
        int instalment_no "unique per loan"
        date due_date
        decimal due_amount
        decimal paid_amount
    }
    LOAN_DEFAULT_CHARGE {
        bigint id PK
        bigint loan_id FK
        date charge_date
        decimal amount
        varchar reason
    }
    LOAN_INTEREST_DATE_CHANGE {
        bigint id PK
        bigint loan_id FK
        date old_date "unique per loan"
        date new_date
        decimal extra_interest "0 if none"
        varchar reason
        bigint changed_by FK
        timestamptz changed_at
    }
    LOAN_RECEIPT {
        bigint id PK
        bigint loan_id FK
        bigint voucher_id FK,UK
        date receipt_date
        decimal amount_received
        decimal default_paid
        decimal interest_paid
        decimal principal_paid
        decimal interest_refund "0 if none"
        bigint refund_voucher_id FK "nullable"
    }
    LOAN_CLOSURE {
        bigint loan_id PK
        enum closure_type "CLOSED SETTLED"
        date closed_date
        decimal total_due
        decimal amount_received
        decimal amount_waived
        varchar reason
        bigint receipt_voucher_id FK
        bigint waiver_voucher_id FK
        bigint approved_by FK
    }
```

## Rules

- Interest is always cut upfront when a loan is given. No loan is paid out in full.
- Files are kept in file storage, not in the database. `DOCUMENT` holds only their location.
- Aadhaar and PAN numbers are stored in full, encrypted by the service. Both are kept: the encrypted full number and the last four.
- Screens show the full Aadhaar and PAN numbers to admin and staff. Views of these numbers are not recorded in `AUDIT_LOG`.
- Documents are opened only by users with permission. Document views are not recorded in `AUDIT_LOG`.
- A loan cannot be closed or settled while a pledged item is still `HELD`, unless an admin approves.
- Pledged items are returned as part of closing, in the same transaction. Returning one while the loan is active needs an admin's approval.
- Daily loans have a due schedule in `LOAN_INSTALMENT`.
- Monthly loans have no schedule. Interest is collected, and principal stays unchanged until the customer repays it.
- A due payment clears default first, then interest. Anything above that is interest in advance for the next month. It never reduces the principal; staff must start a principal repayment for that.
- The monthly interest date can be moved from a coming month onwards. The loan date never changes. Staff enter the interest for the extra days, 0 if none.
- Part of the principal can be repaid at any time. If interest or default is pending, staff enter how much of it is collected, and the rest stays pending. The interest taken with a repayment is only for the repaid amount; interest on the remaining loan is a due with its own voucher. They may also refund interest paid for the running month.
- A settlement clears principal first, and the rest is waived.
- Interest is the monthly rate on the remaining principal, for each calendar month from the same date to the same date. Month length (28 to 31 days) does not change the amount. Interest is paid in advance on the loan's monthly date, not at the start of the month. Example: a loan given on 5 Jan has its first month's interest cut upfront on 5 Jan (covering 5 Jan to 5 Feb). On 5 Feb, interest for 5 Feb to 5 Mar is paid in advance, and so on.
- On closing, an interest refund may be given (entered by staff, 0 if none). It is recorded as a separate payment voucher; the repayment is a separate receipt voucher.
- A back-dated receipt means interest accruals must be recalculated from that date.
- Pending interest and default calculations ignore receipts whose voucher is cancelled.

## Audit log and user activity log

- `AUDIT_LOG` keeps only critical events:
  - Loan created or status changed
  - Receipt recorded or voucher cancelled
  - Loan closed or settled, including the approver
  - Pledged item returned or seized
  - Customer name, phone or address changed
  - User and role changes
- Everything else goes to the separate user activity log. This includes screen and document views, and the Aadhaar and PAN views.
- Login attempts are kept in `LOGIN_ACTIVITY`.

## To confirm with the client

- Which pledge items are accepted?
- Do weekly loans have a due schedule like daily loans?
- Is there a penalty for a missed daily due?
- The interest formula and the settlement order are sample rules in the demo.
- Party creation, loan close and seize access for employees are undecided. There are no seizure tables yet.
