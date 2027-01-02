# API design: Customer and Loan

## Context
All 29 APIs below are built. Loan saves post their vouchers in the accounting module, in the same transaction.

- This part covers customer and loan. Accounting belongs to another module.
- Requirement: `docs/demo/index.html`. Schema: `database/design/02-loan-management.md`.
- One migration was added for the interest refund on closing: `V20261230_1000__loan_closure_interest_refund.sql` (refund amount and refund voucher link on `loan_closure`).
- What changed in this document after coding: `docs/customer-api-design-correction.md`.

## Folders
```
finance/customer/{controller, service, repository, entity, dto, enums, validator}
finance/loan/{controller, service, repository, entity, dto, enums, validator, strategy}
finance/common/   shared: encryption, error format, configuration, audit log, current user
```

| Folder | Holds |
|---|---|
| `controller` | Receives requests and checks their fields |
| `service` | The rules and the transactions |
| `repository` | Database access, one per table, including search and report queries |
| `entity` | Table classes only, one per table |
| `dto` | Request and response data |
| `enums` | Fixed lists such as loan status |
| `validator` | Business checks |
| `strategy` | Interest rule for daily, weekly and monthly loans, and how a payment is split |

Loan code may use customer code, never the reverse.

## Words used below
**Ready**: works fully now. **Preview**: shows the calculation and saves nothing.

## 1. Customer

| # | API | What it does | You send | You get | State |
|---|---|---|---|---|---|
| C1 | `POST /api/customers` | Add a customer | name, phone, address, Aadhaar, PAN | customer with code, numbers masked | Ready |
| C2 | `GET /api/customers` | List and search, in pages | `name`, `phone` (any part of either), `page`, `size` (all optional) | list of customers | Ready |
| C3 | `GET /api/customers/{id}` | One customer | id | customer, numbers masked | Ready |
| C4 | `PUT /api/customers/{id}` | Edit details | same as C1 | updated customer | Ready |
| C5 | `GET /api/customers/{id}/identity` | Full Aadhaar and PAN | id | both numbers | Ready |
| C6 | `GET /api/customers/{id}/loans` | That customer's loans, with `remainingPrincipal`, `pendingInterest`, `defaultAmount` and `nextInterestDate` as on today (0 and empty when closed) | id | list of loans, smallest loan number first | Ready (code lives in `loan/`) |

Rules: name required, phone is 10 digits (families may share one), Aadhaar and PAN are optional and stored encrypted.

**Fields for C1 and C4**

| Field | Required | Rule |
|---|---|---|
| `name` | Yes | up to 100 characters |
| `phone` | Yes | 10 digits |
| `address` | No | up to 300 characters |
| `aadhaarNo` | No | 12 digits |
| `panNo` | No | capital letters, like `ABCDE1234F` |

**C4:** leaving out `aadhaarNo` or `panNo` keeps the stored number. Leaving out `address` clears it, so always send the current address.

**Pages (C2 and L3):** `page` starts at 0. `size` is 20 if left out, and at most 100. Customers (C2) are listed by ID, smallest first.

### Aadhaar and PAN card files (`document` table)
The **numbers** go in the `customer` table through C1. The **card files** (scan or photo) go in `document`, one row per file. They are uploaded separately, after the customer is created.

| # | API | What it does | State |
|---|---|---|---|
| C7 | `POST /api/customers/{id}/documents` | Upload one file with its type (form upload) | Ready once `FINANCE_DEFAULT_USER_ID` is set |
| C8 | `GET /api/customers/{id}/documents` | List the customer's files | Ready |
| C9 | `GET /api/customers/{id}/documents/{docId}` | Open a file | Ready |

The screen can still show one form: it calls C1, then C7 for each file. A failed upload can be retried without creating the customer twice.

**Form fields for C7** (both required)
- `docType`: `AADHAAR`, `PAN`, `PHOTO` or `OTHER`. `PLEDGE` is refused, because pledge files belong to a loan.
- `file`: JPEG, PNG or PDF, up to 5 MB.

Each file must record who uploaded it. Until login is built, that is the user id in `FINANCE_DEFAULT_USER_ID`; without it C7 answers 503. Files are kept in the folder set by `DOCUMENT_STORAGE_PATH`.

## 2. Loan entry and view

| # | API | What it does | State |
|---|---|---|---|
| L1 | `POST /api/loans/preview` | Shows interest cut, amount the customer receives, document charge | Ready |
| L2 | `POST /api/loans` | Create a loan with guarantors | Ready |
| L3 | `GET /api/loans` | List, in pages, with filters, smallest loan number first | Ready |
| L4 | `GET /api/loans/{id}` | Details, guarantors, remaining principal, pending interest, default | Ready |

**Fields for L1 and L2** (the same request for both)

| Field | Required | Rule |
|---|---|---|
| `customerId` | Yes | |
| `collectionType` | Yes | `DAILY`, `WEEKLY` or `MONTHLY` |
| `amount` | Yes | more than 0 |
| `monthlyRate` | Yes | percent per month, at least 0.01 |
| `loanDate` | Yes | not in the future |
| `payFromLedgerId` | Yes | cash or bank account the money leaves |
| `documentCharge` | No | 0 if left out |
| `guarantors` | No | up to 10, each with `name` (required), `phone`, `relationship` |
| `requestId` | No | see "Rules for all requests" |

**Filters for L3** (all optional): `status` (`ACTIVE`, `CLOSED`, `SETTLED`), `collectionType`, `name`, `phone`, `amount`, `rate`, `loanDate`, `closedDate`, `page`, `size`.

## 3. Due entry (collection)

| # | API | What it does | State |
|---|---|---|---|
| D1 | `GET /api/loans/pending-interest` | Loans with unpaid interest or default. Optional filter: `collectionType` | Ready |
| D12 | `GET /api/loans/interest-due` | Collection list of a month, in date order: who has to pay interest, also on dates still to come. Optional: `month` (`yyyy-MM`, this month if left out, up to one year ahead) and `collectionType` | Ready |
| D2 | `POST /api/loans/{id}/receipts/preview` | Splits an amount: default, then interest, then interest in advance. Never principal | Ready |
| D3 | `POST /api/loans/{id}/receipts` | Save the due | Ready |
| D4 | `GET /api/loans/{id}/receipts` | Payment history | Ready |
| D5 | `GET /api/loans/{id}/instalments` | Due schedule (daily loans) | Built, but the list is empty until the schedule rule is known |
| D6 | `POST /api/loans/{id}/default-charges` | Add a default (penalty) amount | Ready |
| D13 | `GET /api/loans/{id}/default-charges` | Defaults added to a loan, in the order they were added | Ready |
| D7 | `POST /api/loans/{id}/repayments/preview` | Part of the principal given back: what is pending, the refund limit, the net to pay and the principal after | Ready |
| D8 | `POST /api/loans/{id}/repayments` | Save the part repayment. The loan continues | Ready |
| D9 | `POST /api/loans/{id}/interest-date-changes/preview` | The date being replaced, the extra days and a by-day amount as a guide | Ready |
| D10 | `POST /api/loans/{id}/interest-date-changes` | Move the monthly interest date | Ready |
| D11 | `GET /api/loans/{id}/interest-date-changes` | History of date changes | Ready |

| API | Required fields | Optional fields |
|---|---|---|
| D2, D3 | `amount`, `date`, `receivedInLedgerId` | `requestId` |
| D6 | `amount`, `date` | `reason` |
| D7, D8 | `date`, `receivedInLedgerId`, `principal` | `interest`, `defaultAmount`, `interestRefund`, `requestId` |
| D9 | `newDate` | |
| D10 | `newDate`, `extraInterest`, `reason` | |

A due never reduces the principal; only D8 and closing do. Money paid early is kept as interest in advance and covers the next month when it starts. A due can be at most the pending default and interest plus one month's interest ahead.

On closing, interest paid in advance can be given back: `refundLimit` in S1 includes it.

**Monthly list (D12):** `interest` is that month's own amount, `paid` is what is already paid of it, `oldInterest` is unpaid from earlier months, and `totalToCollect` is everything still to pay, with default. A loan given in that month is not listed, because its first month was cut upfront. Paid loans stay in the list with `totalToCollect` 0.

**Defaults (D6, D13):** staff add a default by hand when needed. Nothing is added automatically, and an added default cannot be removed. To stop a mistyped amount, the unpaid default on a loan cannot be more than its remaining principal (400).

D1, D12, R2 and R3 return `customerId`, so a name in the list can open the customer.

**Interest date change (D9 to D11)**
- Monthly loans only. The loan date and months already due never change.
- `newDate` is the first date to pay on: 10 March moves interest from the 5th to the 10th, from March. It must be after the next interest date and within one year.
- `extraInterest` is for the days in between, entered by staff, 0 if none. It becomes due on the old date and is collected as a normal due.
- A change cannot be edited or deleted. To correct one, add another with a later date.

**Part repayment (D7, D8)**
- If interest is pending, D8 answers 409 until `interest` is sent. Staff decide how much to collect, from 0 to the interest on the repaid amount (`interestOnRepaid` in D7). The rest stays pending.
- Example: 1,00,000 at 2% with 2,000 pending. Repaying 50,000 takes at most 1,000 interest. The other 1,000 belongs to the remaining loan and is collected with D3, which gives it its own voucher.
- `defaultAmount` is also required when a default is pending: from 0 to the full pending amount.
- D7 does not refuse a blank amount. It returns `interestRequired` or `defaultRequired`, so the screen can show the field.
- `interestRefund` is at most the interest paid for the running month, less refunds already given. It posts a separate payment voucher.
- `principal` must be less than the remaining principal. For the full amount, use S2.
- The lower principal counts from the next monthly date.

## 4. Close and settle

| # | API | What it does | State |
|---|---|---|---|
| S1 | `POST /api/loans/{id}/closure/preview` | Total due, the interest refund entered (input `interestRefund`, 0 if none), the net amount the customer pays after refund, and for a settlement the waived amount | Ready |
| S2 | `POST /api/loans/{id}/close` | Close with full payment. Input includes `interestRefund` (0 if none). Posts two vouchers in one transaction: a receipt for the repayment and a payment for the refund | Ready |
| S3 | `POST /api/loans/{id}/settle` | Accept less and waive the rest. Needs reason and approver | Ready |

| API | Required fields | Optional fields |
|---|---|---|
| S1 | `date` | `interestRefund`, `settlementAmount` |
| S2 | `date`, `receivedInLedgerId` | `interestRefund`, `returnedPledgeIds`, `returnedTo`, `approvedByUserId`, `requestId` |
| S3 | `date`, `receivedInLedgerId`, `amount`, `reason`, `approvedByUserId` | `returnedPledgeIds`, `returnedTo`, `requestId` |

- S1 previews a full close. Send `settlementAmount` to preview a settlement instead.
- S2 and S3 hand back the items in `returnedPledgeIds` in the same transaction, so the return is undone if the close fails. `returnedTo` is then required.
- S2 needs `approvedByUserId` only when a pledged item is still held after that.
- In S2 and S3, the approver must be an active user with the `ADMIN` role.
- If nothing is owed and there is no refund, S2 closes the loan without a voucher.
- A settlement clears principal first. Its amount must be less than the total due.

## 5. Pledges

| # | API | What it does | State |
|---|---|---|---|
| P1 | `POST /api/loans/{id}/pledges` | Record an item received | Ready |
| P2 | `GET /api/loans/{id}/pledges` | Items on a loan | Ready |
| P3 | `POST /api/loans/{id}/pledges/{pledgeId}/return` | Mark returned: date and to whom. For items collected after closing. On an active loan it needs an admin's approval | Ready |

| API | Required fields | Optional fields |
|---|---|---|
| P1 | `itemType`, `description`, `receivedDate` | `referenceNo`, `estimatedValue` |
| P3 | `returnedDate`, `returnedTo` | `approvedByUserId` |

`itemType` is `GOLD`, `LAND`, `PROPERTY`, `VEHICLE`, `CHEQUE`, `PROMISSORY_NOTE` or `OTHER`.

## 6. Dashboard and reports

| # | API | What it does | State |
|---|---|---|---|
| R1 | `GET /api/loans/dashboard` | Totals: active, closed, settled, pending interest, default, remaining principal | Ready |
| R2 | `GET /api/loans/reports/principal-balance` | Given, remaining and paid per active loan | Ready |
| R3 | `GET /api/loans/reports/balance-sheet` | Principal and interest balance per active loan (interest includes default) | Ready |
| R4 | `GET /api/customers/{id}/ledger` | Statement for one customer, by customer ID, across all their loans: loan summary (smallest loan number first) and every payment in the financial year, with loan balance. Two customers with the same name and phone are never merged | Ready |

R1, R2 and R3 take an optional `collectionType` filter. Cash and bank balances come from `GET /api/accounting/reports/cash-position`.

**Later:** loan and pledge documents, monthly and yearly reports (need accounting).

## Rules for all requests
- Dates are `YYYY-MM-DD`. Amounts have at most 2 decimals. Loan entries cannot have a future date.
- `requestId` is an optional text, up to 50 characters, that the screen creates once per save. It stops a double click from saving twice: the second save answers 409, "This entry was already saved".

## Errors
Every error has the same format:
```json
{
  "timestamp": "2026-12-30T10:15:30+05:30",
  "status": 400,
  "error": "Bad Request",
  "message": "phone must be 10 digits"
}
```

| Code | Meaning |
|---|---|
| 400 | A field is missing or wrong, or a rule is broken (for example, paying more than is owed) |
| 404 | The customer, loan, pledge or file does not exist |
| 409 | Not possible now: the loan is already closed, admin approval is missing, the entry was already saved, cash or bank does not hold enough, the financial year is closed, or another PC saved the same loan first. For the last one, refresh and try again |
| 413 | The file is larger than 5 MB |
| 503 | No user is set (`FINANCE_DEFAULT_USER_ID`), or a branch or system ledger is missing. Nothing was saved |

## How saves reach accounting
- `LoanVoucherService` posts every voucher. The debits and credits are listed in `docs/accounting-api-design.md`.
- If accounting refuses a voucher, the whole save is undone.
- Money accounts must be cash or bank ledgers. Loan vouchers cannot be cancelled from the voucher screen.

## Questions for the client

| # | Question | What the code does today |
|---|---|---|
| 1 | **Daily loans:** how many days, and how much per day? | No schedule is created |
| 2 | **Weekly loans:** do they have a schedule? | No schedule is created |
| 3 | **Daily and weekly interest:** is one month also cut upfront? | Uses the monthly rule |
| 4 | **Loan dated the 29th to 31st:** which date in a shorter month? | The last day of that month |
| 5 | **Settlement:** is an interest refund allowed? | No, only on a full close |
| 6 | **Refund on closing:** is there a limit? | At most the interest paid for the current month |
| 7 | **Default:** entered by hand, or calculated for a missed due? | Entered by hand (D6) |

**Interest rule (confirmed):** calendar month, same date to same date, whatever the month length. Interest is paid in advance on the loan's monthly date (loan on 5 Jan: next interest for 5 Feb to 5 Mar is paid on 5 Feb). On closing, staff enter an interest refund (0 if none), which the close screen must show.

## Still open
- **Login is not built.** Anyone on the network can call these APIs, including C5, which shows full Aadhaar and PAN numbers. Until login exists, "created by" and "uploaded by" use `FINANCE_DEFAULT_USER_ID`.
- The `loan_interest_accrual` table was designed for 30-day months and needs review. The services do not use it.
- `spring-boot-starter-aspectj` and the activity log settings are not used by any code.

## Running the tests
```
.\gradlew.bat test
```
- Needs PostgreSQL, `SPRING_DATASOURCE_PASSWORD` and `FINANCE_CRYPTO_KEY`. It also runs any new migrations on that database.
- The API tests write data, so they are skipped unless `FINANCE_TEST_DATABASE=disposable` is set. **Set it only when connected to an empty throwaway database, never the real one.**
