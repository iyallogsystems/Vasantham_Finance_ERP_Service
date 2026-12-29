# Corrections to `customer-api-design.md`

The APIs are built. All 29 endpoints (method and URL) are the same in the design document and the code. The text around them was written before coding and had become wrong in places. This list records what was corrected. **No endpoint was added, removed or renamed, and no code was changed.**

## Corrected

| Where | Before | Now |
|---|---|---|
| Context | "No APIs exist today", review copy | All APIs are built; "Waits" ones answer 503 |
| Context | A migration is needed | Added: `V20261230_1000__loan_closure_interest_refund.sql` |
| Folders | `model`, `dao`, "empty" | `controller`, `service`, `repository`, `entity`, `dto`, `enums`, `validator`, plus `strategy` in loan |
| C2 and L3 | page | `page` (from 0) and `size` (20, at most 100) |
| C4 | same as C1 | Also: leaving out Aadhaar or PAN keeps the stored number; leaving out address clears it |
| C7 | no state; storage not read by any code | Types AADHAAR, PAN, PHOTO, OTHER; JPEG, PNG or PDF up to 5 MB; needs `FINANCE_DEFAULT_USER_ID` until login exists, else 503 |
| S2 | Waits | Waits, except when nothing is owed and there is no refund: then no voucher is needed and the close saves now |
| How "Waits" works | one `AccountingGateway` class | `TODO accounting` methods in `LoanService`, `LoanReceiptService`, `LoanClosureService` |
| R1 to R4 | R4 row had 4 columns in a 3-column table | Fixed, so it displays correctly |
| Questions | written before coding | Open questions kept, with what the code does today |
| Also, Verification | "After coding...", old test list | What is still open, and how to run the tests |

## Added, taken from the code

1. **Request fields:** exact JSON names, required or optional, for each POST and PUT.
2. **Optional items built beyond the design:** `requestId` on saves, `approvedByUserId` on close, and a `collectionType` filter on D1, R1, R2 and R3.
3. **Errors:** the format and the status codes.
