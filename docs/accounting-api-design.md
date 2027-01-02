# API design: Accounting

All 28 APIs below are built. The loan screens post through them: see "How the loan module is connected".

- Requirement: the Accounts screens in `docs/demo/index.html`. Schema: `database/design/01-accounting.md`.
- Code: `finance/accounting/`, in the same folders as `loan/`. It never imports `loan/` or `customer/`.
- No migration was added.

## Common rules

- Base path: `/api/accounting`. Errors use the common format.
- `branchId` is always optional. Without it, the default branch is used.
- Dates are `yyyy-MM-dd`, months are `yyyy-MM`. Pages: `page` starts at 0, `size` is 20 if left out and at most 100.
- A **balance** is debit positive and credit negative. Report amounts are positive on their own side.

## 1. Ledgers and bank accounts

| # | API | What it does |
|---|---|---|
| A1 | `GET /account-groups` | Groups for the dropdown |
| A2 | `GET /ledgers` | List with current balance, in pages. Filters: `search`, `groupId`, `cashBank`, `active`, `loan` |
| A3 | `GET /ledgers/{id}` | One ledger |
| A4 | `POST /ledgers` | Add: `name`, `groupId`, optional `code` and `branchId` |
| A5 | `PUT /ledgers/{id}` | `name` and `active` |
| A6 | `GET /bank-accounts` | Bank accounts with balance and status |
| A7 | `POST /bank-accounts` | Add: `name`, optional `code`. **Admin only** |
| A8 | `PUT /bank-accounts/{id}` | `name` and `active`. **Admin only** |

- For a "pay from" or "received in" dropdown use `GET /ledgers?cashBank=true&active=true`.
- The code is made from the name if left out. Group and code never change.
- A ledger can be made inactive only at zero balance, and never if it is a system ledger.
- A4 and A5 refuse bank accounts.

## 2. Vouchers

| # | API | What it does |
|---|---|---|
| V1 | `POST /vouchers` | Post a payment, receipt, contra, journal or opening voucher |
| V2 | `GET /vouchers` | List, newest first. Filters: `from`, `to`, `type`, `search` (narration, ledger, type and number) |
| V3 | `GET /vouchers/{id}` | One voucher with its lines |
| V4 | `GET /vouchers/next-number` | Number to show on the form: `type`, optional `date`. The real one is given on save |
| V5 | `POST /vouchers/{id}/cancel` | Cancel, with a `reason` |

```json
{
  "type": "PAYMENT", "voucherDate": "2026-12-31", "narration": "December rent",
  "requestId": "a new id for each form",
  "lines": [ { "ledgerId": 21, "debit": 8000 }, { "ledgerId": 9, "credit": 8000 } ]
}
```

- Always send a `requestId`. Sending the same voucher again returns the one already saved. The same id with different content is refused (409).
- Any past date is accepted, unless that year is closed. A missing financial year is added automatically.
- V1 refuses the ledger of a customer loan (400), except in an opening voucher: use the loan screens. For the ledger dropdown use `GET /ledgers?active=true&loan=false`.
- V5 refuses loan-screen vouchers (change them from the loan) and closing vouchers (reopen the year).
- Neither posting nor cancelling can take cash or bank below zero. This checks the current balance, not the balance on a past date.

## 3. Reports

| # | API | What it does |
|---|---|---|
| R1 | `GET /reports/trial-balance` | `asOn`. `includeClosing=false` shows the figures before that year's closing entry |
| R2 | `GET /reports/balance-sheet` | `asOn`. Groups, ledgers and profit, with both totals |
| R3 | `GET /reports/profit-loss` | `from`, `to`. Closing vouchers are left out |
| R4 | `GET /reports/day-book` | `from`, `to`. Posted vouchers with lines, oldest first, in pages |
| R5 | `GET /reports/books/{type}` | `from`, `to`, `ledgerId`. Opening, totals, closing, and entries with a running balance, in pages |
| R6 | `GET /reports/cash-position` | `from`, `to` (at most 366 days). Opening, operated and closing per account, and closing per day |
| R7 | `GET /reports/monthly` | `from`, `to` as months (at most 24). Loans given, collections, income, expenses, closing |

Without dates, R6 uses today and the others use this financial year up to today.

| Screen | Call |
|---|---|
| Ledger statement | R5 `LEDGER` with `ledgerId` |
| Cash book, cash operation book | R5 `CASH` |
| Bank book, bank operation book | R5 `BANK`, with `ledgerId` for one account |
| Book of operations | R5 `ALL` |
| Dashboard opening and closing balance, closing amount | R6 |
| Monthly and yearly report | R7 |

## 4. Year-end closing

| # | API | What it does |
|---|---|---|
| Y1 | `GET /financial-years` | Years, open or closed |
| Y2 | `GET /financial-years/{id}/closing/preview` | Profit, the closing entry, and `problems` that stop the close. Saves nothing |
| Y3 | `POST /financial-years/{id}/close` | Post the closing voucher and lock the year. No body |
| Y4 | `POST /financial-years/{id}/reopen` | Cancel the closing voucher and unlock the year, with a `reason` |

- The closing voucher is dated the last day of the year. It brings every income and expense ledger to zero, moves the profit or loss to Owner's capital, and moves Owner's drawings into capital.
- Assets, liabilities and capital carry on by themselves. The new year needs no opening voucher.
- A year can be closed after its last day, once the earlier years are closed. Reopen the latest closed year first.
- Nothing can be posted or cancelled up to the end of the last closed year, including backdated loans.
- Bank dates can still be set in a closed year, since they change no balance.

## 5. Cash and bank matching

| # | API | What it does |
|---|---|---|
| M1 | `GET /matching` | `ledgerId`, `date`. System amount, bank entries to tick, and the saved check |
| M2 | `POST /matching` | Save the check: `ledgerId`, `date`, `countedAmount`, `remarks`. Saving again replaces it |
| M3 | `PUT /matching/bank-dates` | `ledgerId` and up to 500 `entries` of `lineId` and `bankDate`. A null date removes the tick |
| M4 | `GET /matching/history` | `ledgerId`. Past checks, newest first, in pages |

- Bank system amount = balance in the books, less entries the statement does not show yet.
- M1 lists unticked entries and those ticked since the first of that month.
- A remark is required when the amounts differ.

## How the loan module is connected

`LoanVoucherService` in `loan/service/` makes these calls, inside the loan's transaction:

| Need | Call |
|---|---|
| Loan ledger | `LedgerService.createLoanLedger(name, branchId)` |
| Interest, default, document charge and waiver ledgers | `LedgerService.systemLedgerId("INTEREST")` and so on |
| Voucher | `VoucherService.post(new VoucherCommand(..., VoucherSource.LOAN_SCREEN, loanId, requestId, lines))` |
| Repeated click, before the amounts are checked | `VoucherService.requireNewRequest(requestId)` |

| Loan action | Voucher | Debit | Credit | Request id |
|---|---|---|---|---|
| Loan given | PAYMENT | loan ledger: full amount | cash or bank: what the customer receives; `INTEREST`: interest cut upfront | `requestId` |
| Document charge | RECEIPT | cash or bank | `DOCCHARGE` | `requestId-doc` |
| Due, part repayment, close, settle | RECEIPT | cash or bank: total | `DEFAULT`, `INTEREST`, loan ledger: each part | `requestId` |
| Interest refund | PAYMENT | `INTEREST` | cash or bank | `requestId-refund` |
| Principal waived in a settlement | JOURNAL | `WAIVER` | loan ledger | `requestId-waiver` |

Lines of zero are left out. `post` checks the money available, under a lock, so the loan code does not check it again.

`post` refuses a request id that was already used, so a double click cannot tie a new loan to an old voucher.
