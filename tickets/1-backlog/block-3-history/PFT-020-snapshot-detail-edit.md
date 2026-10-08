# PFT-020 — View and correct a saved snapshot

**Block:** 3 — Review and correct history
**Status:** backlog
**Size:** L
**Prerequisites:** PFT-018

## Purpose

Show the complete contents of a saved snapshot and allow corrections without silently obscuring that its original values were changed.

## Tasks

- [ ] Show snapshot date, total, and every stored account entry grouped by institution
- [ ] Include entries for accounts that have since been archived
- [ ] Provide an edit flow prefilled with the snapshot's saved values
- [ ] Preserve the set of accounts represented by that historical snapshot; do not add accounts created after its date
- [ ] Save corrections to entries transactionally and set a last-edited timestamp
- [ ] Show the last-edited timestamp on snapshot detail and history
- [ ] Enforce snapshot ownership and return not-found for another user's snapshot

## Acceptance criteria

- [ ] Detail shows every persisted entry regardless of the account's current archive state
- [ ] Editing a snapshot does not silently add later-created accounts or remove historical entries
- [ ] Invalid edits preserve submitted values and do not partially update entries
- [ ] Successful correction updates balances and records a visible last-edited timestamp
- [ ] An unedited snapshot has no last-edited marker
- [ ] A snapshot belonging to another user is not visible or editable

## Notes

- New snapshots require the active account set; editing an older snapshot instead preserves the entry set originally saved for that snapshot.
- A last-edited timestamp is the v1 history signal; a full audit trail is deferred.
