# V1 contract and service design — local snapshot tracker

**Status:** Approved — explicitly approved by the user after review.

This document captures the product direction agreed through the v1 interview
and subsequently approved as the v1 contract. Approval covers the contract,
not an implementation plan or implementation.

This is a behaviour contract and high-level service design, not an
implementation plan. It does not authorise schema changes, dependency changes,
authentication changes, implementation, or deletion of tickets.

## 1. Purpose and success

Provide a practical local application for recording account balances and
understanding the user's overall financial position, alongside their existing
spreadsheet.

The first useful version lets the user:

- Maintain institutions and accounts.
- Record a complete snapshot of current balances with minimal repetitive input.
- Read the saved balances back and inspect older snapshots.
- See the latest overall balance and three meaningful group totals, together
  with their monetary changes since the previous snapshot.
- Correct ordinary data-entry mistakes, including an incorrect date, and
  delete an accidentally created snapshot.
- Back up and restore the local database using a straightforward manual process.

Success means the user can repeat their real balance-recording workflow in the
application and compare the results with their spreadsheet. The spreadsheet
remains the source of truth during this initial parallel use. Replacing it is
not a prerequisite for declaring this version useful.

## 2. Operating model

- Run locally; hosting is not a v1 requirement and need not follow on a schedule.
- Prioritise private single-user use while preserving existing user ownership
  boundaries and session-based authentication.
- Keep the existing Scala/Play application and explicit SQL-oriented persistence.
  No architectural separation or framework migration is part of this contract.
- Start recording new snapshots, with optional manual entry of a few recent
  spreadsheet rows. Bulk import is not required.

## 3. Domain and service boundaries

### Institutions and accounts

Institutions group accounts. Accounts hold their names, institution membership,
current category, and archive state; dated balances belong to snapshot entries,
not to a mutable current-balance field on an account.

- Support institution and account setup, listing, renaming, and archive/unarchive.
- Account creation must use an institution owned by the signed-in user.
- Preserve the existing policy that an institution can be archived only when
  all its accounts are archived. Automatic institution archival is not required.
- Archived accounts are excluded from new snapshots but remain available through
  their stored historical entries.
- Unarchiving makes an account eligible for new snapshots again.
- Normal account workflows must not hard-delete accounts with history.
- Moving an account between institutions is deferred; create and rename are
  sufficient for v1.

### Categories

Every account belongs to exactly one of:

1. **House Deposit**
2. **Long-term Savings**
3. **Free Capital**

These are mutually exclusive display groupings, not allocations of portions of
an account balance. An account's whole balance contributes to its category.

- Require a category when setting up an account and allow it to be changed.
- Do not infer a category from an institution, account name, or financial product.
- Reclassification applies to all history for display and comparison purposes.
- Do not store category changes as changes to historical balances or require
  per-snapshot category assignments.
- Existing accounts need an explicit category assignment before category-based
  reporting is treated as complete. The implementation plan must address this
  transition without silently inventing classifications.

### Snapshots

A snapshot is a user-owned dated record containing explicit balances for a set
of accounts. Its stored entries are the historical balance record.

- Allow only one snapshot per user per date.
- Allow only one entry per account within a snapshot.
- Balances must be exact decimal monetary values, with no floating-point loss.
- Accept negative and zero balances; blank is not zero.
- Support at most two fractional digits and display monetary values to two
  decimal places.
- Dates are calendar dates; “today” uses **Europe/London**.
- Snapshot dates must be today or earlier.

## 4. Record a new snapshot

### Initial state and prefill

- Opening snapshot creation selects today's date.
- Include all of the user's **currently active accounts**, grouped or clearly
  labelled by institution and ordered consistently by institution/account name.
- Prefill each account from its latest recorded balance strictly before the
  selected date. The source can differ between accounts.
- If an account has no earlier entry, leave its balance blank.
- Provide an explicit action to load defaults for a selected date.
- Changing the date alone preserves displayed amounts and notes. Explicitly
  loading defaults replaces displayed amounts, preserves notes, and does not
  save a snapshot.
- Invalid loading input must produce useful feedback and preserve submitted
  values rather than becoming a server error.

### Backdated creation boundary

New snapshots use the currently active account set even when their date is in
the past. V1 does not reconstruct which accounts were active on a historical
date or ask for effective account start/archive dates.

Consequently, manual backfilling is suitable only when the current account set
fits the date being recorded. This is an explicit limitation, accepted because
the normal workflow is recording balances today. Future import work may revisit
historical account selection.

### Validation and save

- Require an explicit valid balance for every included account.
- Show field-level errors, retain entered values on failure, and show a clear
  total for the entered snapshot.
- With no active accounts, explain the situation, provide a route to account
  setup, and prevent an empty snapshot from being saved.
- Validate the exact eligible account set on the server at save time, independently
  of hidden fields or browser validation.
- A missing, duplicate, extra, archived, or foreign account must not produce an
  invalid or partial snapshot.
- If eligibility changes while the form is open, require review of the updated
  account list; do not silently save a different set of balances.
- Save the snapshot and every entry atomically. Failure must leave no partial
  header or entry set.
- After success, open the saved snapshot with clear success feedback.
- An existing date must not create a duplicate or overwrite stored values.
  Identify the conflict and provide access to the existing snapshot, while
  preserving unsaved input when reporting a failed submission.

## 5. Readback and overview

### Latest-state overview

Show:

- The latest snapshot date and overall total.
- House Deposit, Long-term Savings, and Free Capital totals for that snapshot.
- Signed monetary changes for the overall total and each category against the
  immediately previous snapshot by snapshot date, not creation time.
- A clear action to record a snapshot and access saved snapshots.

Calculations must use stored entries, including entries for accounts that are
now archived. Both snapshots in a comparison use each account's **current**
category. The three category totals must reconcile to the overall total.

A change is the difference between recorded balances, not an investment-return
calculation. Deposits, withdrawals, account-set changes, and reclassification
can affect group comparisons; v1 does not separate those effects.

- With no snapshots, show a clear first-snapshot action.
- With one snapshot, show totals without inventing a previous value or change.
- Represent positive, zero, and negative changes correctly.
- A category with no stored entries contributes zero to the aggregate; this
  does not imply a zero balance for any account with a missing entry.

### Saved snapshots

- Provide simple access to older snapshots, newest first.
- Opening a snapshot shows its date, total, and every stored account balance,
  clearly identified by account and institution.
- Include historical entries regardless of current account archive state.
- Do not build historical readback from the current active-account list.
- Provide access to correction and deletion from the saved-record workflow.
- Snapshot lists and detail must never expose another user's data.

A full date-range table with an account column for every represented account is
not required for this version. Page composition, navigation layout, and whether
the overview and snapshot list share a page are implementation/design choices,
not requirements for separate screens.

## 6. Correct or delete a snapshot

### Corrections

- Allow correction of balances and the snapshot date.
- Prefill editing from saved values, not from new-snapshot defaults.
- Preserve exactly the originally stored account set, including now-archived
  accounts. Do not add newer accounts or remove historical entries.
- Changing the date does not recalculate eligibility or reload balances.
- Apply the same monetary and date validation as creation.
- Reject a date change that conflicts with another snapshot owned by the user;
  do not overwrite or merge snapshots.
- Invalid edits retain submitted input and leave stored data unchanged.
- Save a correction atomically; no partial entry updates.
- Subsequent readback and comparisons reflect the corrected balances/date.

A full audit trail or previous-version restoration is not required. This
contract does not introduce a separate audit service.

### Deletion

- Allow deletion of an accidentally created snapshot through an explicit
  confirmation identifying the record being removed.
- Delete its entries together with the snapshot, atomically.
- Deletion must not delete accounts, institutions, or other snapshots.
- Subsequent overview and previous-snapshot comparisons use the remaining data.
- Do not introduce an undo/recycle-bin system for v1.

All correction and deletion operations must enforce ownership. Changes to data
must use appropriate request methods and standard CSRF protection, not
unprotected GET actions. Existing state-changing archive/unarchive routes need
to be assessed against that requirement rather than assumed safe as written.

## 7. Feedback and failure handling

- Expected validation errors must be actionable and must not become generic
  server errors.
- Preserve submitted values where a form needs correction.
- Account setup, snapshot creation, saved-snapshot browsing, and the overview
  need useful empty states and a clear next action where appropriate.
- Missing or inaccessible snapshots must not disclose another user's records.
- Unexpected persistence failures must not produce misleading success feedback.
- Do not expose credentials, session tokens, or full financial payloads in
  diagnostic output. Local-only use does not remove the need for safe handling.

This is not a general authentication redesign or a production-hosting hardening
project. Existing authentication is retained; relevant failures encountered in
v1 workflows still need to be handled correctly.

## 8. Local backup and recovery

Provide a manual command that produces a timestamped native PostgreSQL backup
of the local application database, plus documented restoration steps.

- Use PostgreSQL's supported backup/restore tools.
- Make the selected source database and resulting backup location clear.
- Report failures; do not claim a backup succeeded when it did not.
- Exercise restoration into a **separate empty database**, never over the normal
  development/use database as a test.
- Verify restored snapshot and entry counts and representative totals,
  including the latest snapshot total.
- Treat dump files as sensitive financial data and keep them out of version
  control.
- Document that manual backups protect only changes present when a backup was
  taken, and that a same-disk backup does not protect against disk failure.

Automatic scheduling, provider-managed backups, and a hosted recovery system
are not v1 requirements. Backup destination, off-device copying, and retention
remain operational choices to settle before relying on backups as the only
recovery mechanism.

## 9. Behaviour examples

1. **Everyday entry:** opening the form today shows active accounts and earlier
   balances. An unchanged balance can be retained; a blank account needs an
   explicit amount. Saving redirects to the list of snapshots page.
2. **Per-account prefill:** the immediately previous snapshot lacks an account's
   entry, but an older snapshot contains it. Use that account's older balance,
   rather than requiring all defaults to come from one snapshot.
3. **Reclassification:** an account changes from Free Capital to House Deposit.
   Its saved balances and overall totals remain unchanged; both historical and
   latest category totals are regrouped using House Deposit.
4. **Archive:** an account is archived after a snapshot. New forms omit it, but
   the saved snapshot still shows its entry and includes it in its total.
5. **Correct a date:** a saved snapshot's date is changed to another valid,
   unoccupied date. Its account set and entered balances remain the same; its
   chronological position and affected comparisons change.
6. **Delete an accident:** confirming deletion removes that snapshot and its
   entries. The overview uses the latest remaining snapshots.
7. **Recovery:** a manually created backup is restored to a separate database;
   counts and representative totals agree with the backed-up data.

## 10. Current implementation evidence and remaining verification

The interview included read-only inspection of code, tickets, documents, and
existing tests. **Tests and end-to-end checks were not executed for this
contract.** These observations are starting evidence, not completion claims.

| Area | Observed starting point | Gap or verification needed |
|---|---|---|
| Account setup | Create, rename, list, archive/unarchive operations exist. | Verify intended workflows, ownership and lifecycle policies; reconcile misleading ticket claims about moving accounts. |
| Categories | The required account-level three-category behaviour was not established by the inspected implementation. | Implement and verify explicit assignments, reclassification, and reporting. |
| Entry/prefill | London-today defaults, explicit date loading, per-account earlier-balance queries, decimal validation, and retained-input handling exist. | Verify end to end; complete total/empty-state feedback and consistent load-date validation. |
| Save | Transactional creation, eligible-account-set checks, duplicate handling, and database constraints appear in code/schema. Rollback, ownership, and concurrency tests exist. | Execute appropriate checks; verify live enforcement and navigation to saved/existing records. |
| Readback | Snapshot list controller supplies an empty placeholder list; latest-state home content is a placeholder. | Saved-data browsing/detail and overview calculations remain substantive work. |
| Corrections/deletion | No functional snapshot detail/edit/delete routes were found in the inspected routes. | Implement and verify the contracted behaviour. |
| Local recovery | PostgreSQL startup and migration scripts exist. | Manual backup tooling, recovery documentation, and a successful isolated restore are not established. |

Implementation planning must investigate details rather than treating this
summary as a complete code audit. Checks must use the isolated test database;
never run truncating database tests against the user's working database.
Starting databases or applying migrations still requires permission.

## 11. Relationship to existing documents and tickets

Inputs to this contract include:

- `docs/project-brief.md`
- `docs/db-schema-policies.md`
- `docs/features/snapshot-form/snapshot-form.md`
- `tickets/README.md` and the old ticket criteria
- The inspected application code, schema migrations, and tests

These inputs are not evidence of approval or implementation completeness.

This approved contract is the v1 scope reference.
It deliberately differs from older inputs:

- Hosting is no longer a v1 milestone.
- Three account categories are core, rather than deferred reporting work.
- A latest-state overview and simple saved-record access take priority over a
  full date-range comparison table.
- Snapshot correction includes date changes, and accidental snapshots can be
  deleted.
- Prefill uses the latest earlier balance per account, not necessarily one
  immediately preceding snapshot for every account.
- Historical account eligibility reconstruction is excluded; new snapshots use
  currently active accounts.
- The read/render-only feature contract's disabled-save boundary describes an
  earlier slice, not the desired v1 endpoint.

Existing ownership, uniqueness, and historical-preservation policies remain
inputs to planning and must not be silently weakened. Necessary amendments or
new schema/dependency needs require the applicable approval gates.

No old documents or tickets are changed by approval of this contract. Ticket statuses
are not reliable evidence of completion. Ticket deletion and reconciliation of
older documents require a separate authorised action after the replacement
scope has been reviewed.

## 12. Approval and next stage

The contract has been explicitly approved. The remaining stages are:

1. Prepare an implementation plan against the approved contract and actual code
   when separately authorised.
2. Obtain approval of that plan before implementation.

No implementation plan or permission to begin implementation is implied here.
