# Schema Policies

See [Snapshot form: read-and-render contract](features/snapshot-form/snapshot-form.md) for form
behaviour and slice-specific implementation boundaries.

## Ownership

- An institution can belong to exactly one user
- An account can belong to one institution and by extension one user
- A snapshot belongs to one user
- A snapshot entry belongs to a single snapshot and reference an account owned by the same user

## Uniqueness

- A user can only have one institution with a given name 
- A user can only have one snapshot per date. The source migration declares `unique(user_id, snapshot_date)`; live database and submission enforcement have not been verified
- A snapshot can only have one entry per an account

## Lifecycle

- Institutions and accounts can be archived meaning they will not be used for future snapshots but will exist historically
- An institution may be archived only when all its accounts are archived; an archived institution must not contain an active account. Automatic institution archival is not required
- Snapshots are not archived; they can be edited or deleted
- Users are deactivated in preference to hard deletion

## Deletion

- Deleting a snapshot deletes it's entries
- Deleting an account with history is not allowed; accounts with entries must be archived instead

## Timestamps

- created_at is set via default and never changed
- updated_at is maintained via triggers on all main tables