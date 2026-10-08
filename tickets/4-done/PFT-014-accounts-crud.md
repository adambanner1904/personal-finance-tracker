# PFT-014 — Accounts grouped by institution: create, edit and list

**Block:** 1 — Account setup and lifecycle
**Status:** in progress
**Size:** M
**Prerequisites:** PFT-012

## Purpose

Let the user maintain accounts under institutions, with only the fields needed to identify and group balances in v1.

## Scope

- Institutions are simple groupings; multiple accounts may belong to one institution.
- An account has a name and institution. Do not add fixed account types or reporting categories in v1.
- Account edits must not modify saved snapshot entries.
- Accounts can be archived, but archive behavior is implemented in PFT-015.

## Tasks

- [x] Repository operations to list accounts with institution names, find by account and owner, insert, and update
- [x] `GET /accounts` lists accounts grouped by institution, including archived state when available
- [x] `GET/POST /accounts/new` creates an account under an owned institution
- [x] `GET/POST /accounts/:id/edit` renames or moves an account between the user's institutions
- [x] Validate account name and institution ownership on the server
- [x] Show a useful empty state when the user has no institutions
- [x] Cover repository, service, validation, ownership, and controller behavior with tests

## Acceptance criteria

- [x] An account can be created under an institution and is listed under the correct institution
- [x] Multiple accounts can belong to the same institution
- [ ] Invalid or another user's institution IDs are rejected without changing data
- [x] An account can be renamed or moved without changing historical snapshot entries
- [x] The UI does not offer hard deletion

## Notes

- This ticket is the only ticket currently marked in progress.
- Snapshot inclusion and archive lifecycle are governed by PFT-015 and later snapshot tickets.
