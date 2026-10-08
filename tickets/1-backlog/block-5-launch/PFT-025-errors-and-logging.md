# PFT-025 — Finish form feedback, errors and safe logging

**Block:** 5 — Launch and protect data
**Status:** backlog
**Size:** M
**Prerequisites:** PFT-011, PFT-019, PFT-020, PFT-021

## Purpose

Make expected validation failures understandable and unexpected failures safe to encounter and diagnose.

## Tasks

- [ ] Fix the known password-confirmation mismatch bug so the user sees a clear validation message
- [ ] Audit forms used in the snapshot and account workflows for field-level validation feedback and retained input
- [ ] Provide styled not-found and generic error pages
- [ ] Ensure production errors never expose stack traces or internal details to the user
- [ ] Log unexpected errors with enough context to diagnose them without recording passwords, tokens, or full balance values
- [ ] Check core pages for clear empty states

## Acceptance criteria

- [ ] A password-confirmation mismatch displays a clear error on the sign-up form
- [ ] Expected form errors re-render the form and do not become generic server errors
- [ ] Unknown URLs and missing owned resources display a useful not-found response
- [ ] Unexpected production failures show a friendly message, while diagnostic detail remains server-side
- [ ] Logs do not contain credentials, reset tokens, or full account balances
- [ ] Empty account, snapshot-entry, history, and dashboard states give a clear next action where applicable
