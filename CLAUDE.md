# Finance ERP service: project notes

Shared notes for developers and for Claude Code. Keep them up to date as decisions change.

## Product

- Finance ERP is a general product that other businesses can use too. Vasantham is the first customer.
- Core code (customers, accounting, loans, users, activity log) must not hard-code Vasantham rules. Put business-specific values in configuration or in seed data.
- Vasantham's specific loan rules, such as interest and settlement order, are kept in configuration until the client confirms them.

## Folder structure

- Each feature has its own package: `customer/` and `loan/`. `common/` holds shared code only.
- Inside each feature, put classes in subfolders by role: `controller/`, `service/`, `repository/` (one per table), `entity/` (table classes only, one per table), `dto/`, `enums/`, `validator/`. `loan/` also has `strategy/` for interest and payment rules.
- `loan/` may import from `customer/`. `customer/` must never import from `loan/`.

## Stack

- Spring Boot 4.2.1, Java 25, Gradle (wrapper included)
- PostgreSQL 18 (not MySQL), Flyway
- React UI in a separate repo
- REST only, no WebSocket. Users refresh to see the latest data.

## Where things are

| What | Where |
|---|---|
| Database design | `database/design/` |
| Deployment checklist, update on each new environment | `PRODUCTION_NOTES.md` |
| Report and bank matching queries | `database/queries/accounting-reports.sql` |
| Migrations | `src/main/resources/db/migration/` |
| Clickable demo, the requirement reference | `docs/demo/index.html` (open in a browser) |

## Run locally

Create the database once, as the `postgres` superuser:

```sql
CREATE USER finance_user WITH PASSWORD 'choose_your_own';
CREATE DATABASE finance_erp OWNER finance_user;
```

Profiles are `local` (the default) and `prod`, chosen with `SPRING_PROFILES_ACTIVE`. Set `SPRING_DATASOURCE_PASSWORD` in your shell or IDE run configuration (see `.env.example`; Spring Boot does not read `.env`), then run `.\gradlew.bat bootRun`. `.\gradlew.bat test` also needs the database.

## Migrations

- Add a new script for every change. Never edit one that has been shared.
- Name it `V<yyyyMMdd>_<HHmm>__description.sql`, so two people do not pick the same version.
- No passwords, test data or real customer data in scripts.

## Current state

- All three modules (accounting, users and security, loan management) have migration scripts.
- No seed data for roles, permissions or a first user.
- Customer and loan APIs are built (design: `docs/customer-api-design.md`). No accounting services and no login yet.
- Accounting is a `TODO` in small methods inside `LoanService`, `LoanReceiptService` and `LoanClosureService`. Until they are filled in, those saves answer 503 and store nothing.
- Every change to a loan must start with `LoanRepository.findForChange`. It raises the loan's version, so two PCs cannot save the same loan at once.
- The login placeholder is `common/security/CurrentUser`.
- `ApiIntegrationTest` writes data. It runs only with `FINANCE_TEST_DATABASE=disposable`, against a throwaway database.
- Loan status and `loan_closure` must be saved in one transaction.

## Accounting service rules

The database does **not** update the balance tables. The service must, in the same transaction as the voucher.

- **Post:** update `ledger_balance` (debit minus credit), and insert or add to the `ledger_daily_balance` row for ledger, branch and voucher date.
- **Cancel:** set `CANCELLED` with a reason, then subtract from both tables. Use a plain `UPDATE` for the daily row, because an upsert with negative values fails its check.
- **Numbering:** take the number from `voucher_sequence` with `INSERT ... ON CONFLICT ... DO UPDATE ... RETURNING`.
- **Double posting:** send a `request_id`.
- Balance and voucher type rules are checked by the database at commit.
- Only `bank_date` can change on a posted line.
- P&L excludes `CLOSING` vouchers.
- Write a test that compares both balance tables with the totals from `voucher_line`.

## Loan rules

- Each loan has its own ledger. Its balance is the outstanding principal.
- Saving a loan action and its voucher happens in one transaction.
- Daily loans have dues (`LOAN_INSTALMENT`). Monthly loans do not: interest is collected, and principal changes only when repaid.
- A due payment clears default, then interest, then principal.
- A settlement clears principal first, and the rest is waived.
- Interest rule (confirmed by the client): one month is a calendar month, same date to same date, whatever its length (28 to 31 days). Monthly rate on remaining principal. Interest is paid in advance on the loan's monthly date (loan on 5 Jan: first month cut upfront on 5 Jan; interest for 5 Feb to 5 Mar paid on 5 Feb). Interest is always cut upfront, so there is no upfront flag on `LOAN`. For monthly loans it covers the first month.
- Closing a loan: staff enter an interest refund (0 if none). Close posts two vouchers in one transaction: a receipt for the repayment, and a payment for the refund. The refund cannot exceed the interest paid for the current month (to confirm).
- The loan screen shows the voucher lines as a read-only preview. Staff never enter debit or credit.

## Matching

- **Cash:** `day_close`, one row per account per day. A remark is required when amounts differ. It changes no balance.
- **Bank:** set `voucher_line.bank_date` for entries seen on the statement.

## Work split

- Accounting module: ledgers, vouchers, balances, accounting reports, matching.
- Finance module: customers, loans, dues, interest, closing, settlement, loan reports.
- Together: project setup, login, error format.
- Finance code calls accounting through a service and never writes voucher or balance tables directly. Proposed interface:

```java
public interface VoucherService {
    VoucherResult post(VoucherRequest request);   // type, date, narration, lines, loanId, requestId
    void cancel(Long voucherId, String reason);
    BigDecimal balance(Long ledgerId);
}

public interface LedgerService {
    Long createLoanLedger(String name, Long branchId);
}
```

## Plan

Target: ready for a trial around 26 January 2027.

1. About one week on the core services: ledgers, vouchers, customers, loan create, due entry, trial balance.
2. Then start the UI, loan create and due entry first, while the remaining services continue.

## Open questions

- Do weekly loans work like daily loans?
- Is there a penalty for a missed daily due?
- Are the demo's interest formula and settlement order correct?
- What access do employees get for party creation, loan close and seize?
