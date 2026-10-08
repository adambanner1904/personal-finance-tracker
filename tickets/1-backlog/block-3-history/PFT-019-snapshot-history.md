# PFT-019 — Browse snapshot history in a date-range table

**Block:** 3 — Review and correct history
**Status:** backlog
**Size:** M
**Prerequisites:** PFT-018

## Purpose

Let the user compare saved snapshots across a chosen date range without displaying accounts irrelevant to that period.

## Tasks

- [ ] List the user's snapshots within a selected date range, newest first
- [ ] Provide date-range controls with a useful default range
- [ ] Render a date column and total for each snapshot
- [ ] Derive account columns from the union of account entries actually present in snapshots in the selected range
- [ ] Group or label account columns by their institution
- [ ] Render a blank cell when a snapshot has no entry for a displayed account; do not imply a zero balance
- [ ] Handle empty ranges with a useful empty state
- [ ] Fetch the range and entries with a bounded number of queries

## Acceptance criteria

- [ ] Snapshots in the range are shown newest first with correct per-snapshot totals
- [ ] An account appears as a column only if at least one snapshot in the selected range has a stored entry for it
- [ ] An archived account appears for ranges containing its historical entries and is absent from ranges containing only later snapshots with no entry
- [ ] Missing entries render blank, never as zero
- [ ] Accounts and snapshots belonging to another user are never exposed
- [ ] An empty range renders without errors

## Notes

- Determine columns from stored snapshot entries, not the account's current active/archive state.
- An entry stored for a snapshot remains historical truth even if the account is later renamed, moved, or archived.
