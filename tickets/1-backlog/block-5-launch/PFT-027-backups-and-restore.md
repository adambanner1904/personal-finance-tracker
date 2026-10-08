# PFT-027 — Back up the database and test restore

**Block:** 5 — Launch and protect data
**Status:** backlog
**Size:** M
**Prerequisites:** PFT-026

## Purpose

Protect the user's financial history with a verifiable backup and a restore procedure that has been exercised.

## Tasks

- [ ] Choose provider-managed backups, scheduled database dumps, or a simple combination
- [ ] Set a retention window and document the accepted recovery point objective
- [ ] Verify backups are being created and can be accessed
- [ ] Document restore steps, including restoring to a separate empty database
- [ ] Perform a restore test without touching production
- [ ] Verify restored snapshot counts, entry counts, and latest snapshot total

## Acceptance criteria

- [ ] A backup exists and its creation can be verified
- [ ] The restore procedure is documented and has been followed successfully
- [ ] The restored data passes snapshot, entry, and total spot checks
- [ ] Retention and acceptable data-loss window are documented

## Notes

- Prefer the simplest trustworthy mechanism supported by the chosen host.
- Do not test restoration over the production database.
