# PFT-017 — Enter a complete snapshot with previous-value prefill

**Block:** 2 — Start a dated snapshot
**Status:** backlog
**Size:** L
**Prerequisites:** PFT-015, PFT-016

## Purpose

Make snapshot entry quick for unchanged balances while ensuring every active account has an explicit value for the chosen date.

## Tasks

- [ ] Load active accounts for the user, grouped and ordered by institution then account name
- [ ] For the chosen date, load the latest snapshot strictly before it and its entries
- [ ] Prefill balances only from that earlier snapshot; leave accounts with no earlier entry blank
- [ ] Show an empty state when there are no active accounts and direct the user to account setup
- [ ] Require a value for every active account
- [ ] Parse balances as decimal currency values with two fractional digits; allow negative values for overdrafts
- [ ] Reject malformed values and preserve all submitted values on validation failure
- [ ] Show field-level errors and a clear total for the entered snapshot

## Acceptance criteria

- [ ] A new snapshot is prefilled from the latest strictly earlier snapshot, not a later snapshot
- [ ] With no earlier entry for an account, the field is blank and the user must enter a value
- [ ] Archived accounts are not shown or required
- [ ] A missing or malformed balance prevents submission and shows an actionable field-level message
- [ ] Negative balances are accepted
- [ ] Values are represented and displayed to two decimal places without floating-point loss
- [ ] Failed submissions retain the user's entered values

## Notes

- Do not infer zero from a blank field.
- Snapshot persistence, completeness enforcement against current active accounts, and duplicate-date handling are finalized in PFT-018.
