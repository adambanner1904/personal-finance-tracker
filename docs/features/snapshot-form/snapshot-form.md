# Snapshot form: read-and-render contract

## Scope
Display accounts and prefill balances on the snapshot form.
Submission, editing saved snapshots, deletion, and unrelated
refactoring are excluded.

## Approved behaviour
- On initial opening, select today's date in Europe/London and load
  its defaults. No user-timezone settings feature is required.
- Show the signed-in user's unarchived accounts.
- An institution may be archived only when all its accounts are
  archived; an archived institution must not contain an active account.
  Automatic institution archival is not required. The snapshot query
  checks account archival status, without an institution-archive filter.
  Changing archival operations is outside this slice.
- For each account, its default is the latest recorded balance
  whose snapshot date is strictly before the selected date.
  Record-entry time does not determine the default.
- If no earlier balance exists, show a blank editable amount.
  Do not substitute zero.
- Changing the date alone preserves displayed amounts and notes.
- An explicit "Load balances for this date" action replaces
  displayed amounts with defaults for the selected date.
  This may replace manually entered amounts.
- Loading balances preserves notes and does not save a snapshot.
- An invalid load date displays an error while preserving the submitted
  date, notes, and raw balance inputs. A valid explicit load replaces
  amounts even when the previous inputs were not valid numbers.
- Keep Create Snapshot disabled and explain that saving is not
  implemented in this slice.
- Do not add automatic refresh or a date-change confirmation dialog.

## Existing invariant
Snapshot dates must be unique per user. The source migration declares
`unique(user_id, snapshot_date)`. Live database and submission enforcement
have not been verified; changing submission or uniqueness enforcement
is outside this slice.

## Implementation constraints
Follow existing project patterns.
Inspect the snapshot schema and relevant tests before proposing
changes. Any required schema change needs separate approval.

