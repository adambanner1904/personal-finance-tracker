# PFT-015 — Archive and unarchive accounts without losing history

**Block:** 1 — Account setup and lifecycle
**Status:** backlog
**Size:** M
**Prerequisites:** PFT-014

## Purpose

Stop tracking an account in future snapshots without deleting it or hiding its saved history.

## Tasks

- [x] Add archive and unarchive actions scoped to the signed-in user's account
- [x] Show archived accounts clearly on the account list and allow unarchiving
- [x] Confirm archive action and explain that historical entries are retained
- [ ] Centralize the query for active accounts used by new-snapshot workflows
- [ ] Ensure historical reads use stored snapshot entries rather than the current active-account list
- [x] Prevent hard deletion from the normal account UI

## Acceptance criteria

- [ ] Archived accounts are omitted from new snapshot forms and completeness validation
- [ ] Historical snapshots and date ranges still show stored entries for archived accounts
- [ ] A range containing only snapshots after the account was archived does not show it unless an entry exists in that range
- [ ] Unarchiving makes the account eligible for future snapshots without changing its prior history
- [ ] Another user's account cannot be archived or unarchived by guessing its ID

## Notes

- An account's current archive state must not rewrite historical snapshot data.
- No hard delete is available in normal use.
