# PFT-021 — Show latest total and change since previous snapshot

**Block:** 4 — Core reporting
**Status:** backlog
**Size:** M
**Prerequisites:** PFT-018

## Purpose

Answer the core question: what is the latest recorded total, and how did it change since the previous snapshot?

## Tasks

- [ ] Load the user's latest snapshot and total
- [ ] Load the chronologically previous snapshot and total when one exists
- [ ] Calculate the signed difference between the two totals
- [ ] Show latest snapshot date, total, and difference on the dashboard
- [ ] Provide an empty state directing the user to start their first snapshot
- [ ] For a single snapshot, show the total without inventing a difference

## Acceptance criteria

- [ ] Total is the exact sum of stored entries in the latest snapshot, including negative balances
- [ ] Difference compares against the immediately previous snapshot by snapshot date
- [ ] No snapshots shows a clear first-snapshot action
- [ ] One snapshot shows a total and no delta
- [ ] Positive, zero, and negative changes are represented with correct signs

## Notes

- Do not add category cards, percentage change, charts, or a general analytics dashboard to v1.
- The selected date-range history table provides account-level comparison.
