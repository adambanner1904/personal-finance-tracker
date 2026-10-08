# Personal Finance Tracker — Ticket Board

A lightweight file-based board. Move a ticket file between folders as it progresses.

```
tickets/
  1-backlog/      not started, grouped into block folders
    block-1-accounts/
    block-2-snapshots/
    block-3-history/
    block-4-reporting/
    block-5-launch/
  2-ready/        next up, prerequisites met, ready to pick up
  3-in-progress/  actively being built (keep to ONE ticket)
  4-done/         complete per the definition of done
```

## How to use it

1. Follow the workflow order below, subject to each ticket's prerequisites.
2. Move the next eligible ticket into `2-ready/`, then into `3-in-progress/` when work starts.
3. Keep exactly one ticket in `3-in-progress/`.
4. For remaining workflow tickets, keep the `**Status:**` line in sync with the folder.
5. Move a ticket to `4-done/` only when its acceptance criteria are met.

## Definition of done

- Works locally end to end
- Validation and relevant failure handling are present
- Happy path and important edge cases are tested
- Ticket acceptance criteria are met
- Committed with a sensible message

## Product direction

v1 is a private, hosted, server-rendered snapshot tracker. The core workflow is to maintain institutions and accounts, record complete dated account-balance snapshots, review history, and correct mistakes without losing the fact that a snapshot was edited.

- Only today and past snapshot dates are allowed. "Today" uses Europe/London.
- A new snapshot is prefilled from the latest snapshot strictly before its date. Accounts with no earlier entry start blank.
- Every active account must have a valid balance in a new snapshot. Negative balances are valid for overdrafts.
- Saving the snapshot and all entries is atomic; a user can have only one snapshot per date.
- Account archive removes it from future snapshot forms but never deletes or hides its historical entries.
- History is date-range based. Account columns come from entries present in the selected range; blank cells mean no entry, not zero.
- Editing a snapshot does not add accounts created after that snapshot date. Show a last-edited timestamp after corrections; no full audit trail in v1.
- The dashboard shows the latest total and the difference from the previous snapshot. Advanced analytics are not part of v1.

## Workflow blocks and ticket order

### Block 1 — Account setup and lifecycle

Backlog folder: `1-backlog/block-1-accounts/`

| ID | Title | Status |
|---|---|---|
| PFT-014 | Accounts grouped by institution: create, edit and list | in progress |
| PFT-015 | Archive and unarchive accounts without losing history | backlog |

Institutions remain simple groupings. Fixed account types and reporting categories are deferred.

### Block 2 — Start a dated snapshot

Backlog folder: `1-backlog/block-2-snapshots/`

| ID | Title | Status |
|---|---|---|
| PFT-016 | Start a snapshot for today or a past date | backlog |
| PFT-017 | Enter a complete snapshot with previous-value prefill | backlog |
| PFT-018 | Save snapshot and entries atomically | backlog |

### Block 3 — Review and correct history

Backlog folder: `1-backlog/block-3-history/`

| ID | Title | Status |
|---|---|---|
| PFT-019 | Browse snapshot history in a date-range table | backlog |
| PFT-020 | View and correct a saved snapshot | backlog |

### Block 4 — Core reporting

Backlog folder: `1-backlog/block-4-reporting/`

| ID | Title | Status |
|---|---|---|
| PFT-021 | Show latest total and change since previous snapshot | backlog |

### Block 5 — Launch and protect data

Backlog folder: `1-backlog/block-5-launch/`

| ID | Title | Status |
|---|---|---|
| PFT-025 | Finish form feedback, errors and safe logging | backlog |
| PFT-026 | Configure and deploy the first hosted version | backlog |
| PFT-027 | Back up the database and test restore | backlog |

CI checks are optional and should be evaluated during launch work against their benefit and maintenance cost. Deployment should be repeatable; automatic deployment is optional.

## Deferred scope

These are future candidates, not v1 commitments or ready-to-build tickets:

- **Multi-user access and account recovery:** support multiple users, add password reset, improve post-login redirects and authentication failure feedback, and consider separating authentication only if useful.
- **Auditability:** track user activity with a deliberately scoped audit service.
- **Analytics and reporting:** consider category reports, account breakdowns, and charts.
- **Architecture boundaries:** assess separating backend/database access only if future complexity justifies it.

The known password-confirmation mismatch message bug remains a v1 form-feedback fix and is tracked in PFT-025.

## Board housekeeping

Tickets in `4-done/` document completed work and are excluded from the remaining workflow. Keep active ticket status metadata synchronized with folder placement and keep only one ticket in progress.
