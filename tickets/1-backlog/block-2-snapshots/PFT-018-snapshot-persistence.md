# PFT-018 — Save snapshot and entries atomically

**Block:** 2 — Start a dated snapshot
**Status:** backlog
**Size:** M
**Prerequisites:** PFT-006, PFT-017

## Purpose

Persist each dated snapshot as a complete and internally consistent historical record.

## Tasks

- [ ] Insert the snapshot header and its account entries in one database transaction
- [ ] Enforce one snapshot per user per date and one entry per account per snapshot with database constraints
- [ ] Verify on the server that the submitted account set is exactly the user's active account set at save time
- [ ] Map duplicate-date conflicts to a useful message and route to the existing snapshot
- [ ] Keep money values exact to two decimal places
- [ ] Redirect to the saved snapshot on success

## Acceptance criteria

- [ ] A successful save creates exactly one snapshot and one entry for each active account
- [ ] A missing, extra, archived, or foreign account entry cannot produce a partial or invalid snapshot
- [ ] A failure during entry insertion rolls back both the header and all entries
- [ ] A duplicate date cannot create a second snapshot and is handled without a server error
- [ ] Negative balances and two-decimal precision round-trip correctly

## Notes

- Form validation improves feedback, but the service/repository boundary must enforce completeness and ownership independently.
- Compose repository operations in one transaction using the existing `ConnectionIO` conventions.
