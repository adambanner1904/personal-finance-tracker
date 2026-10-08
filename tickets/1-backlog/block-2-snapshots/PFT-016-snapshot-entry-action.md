# PFT-016 — Start a snapshot for today or a past date

**Block:** 2 — Start a dated snapshot
**Status:** backlog
**Size:** S
**Prerequisites:** PFT-011, PFT-015

## Purpose

Provide one straightforward entry point for recording today's balances or a past date's balances.

## Tasks

- [ ] Provide a primary action to start a snapshot for today
- [ ] Provide a date input to start a snapshot for a chosen past date
- [ ] Resolve today's date in Europe/London
- [ ] Reject malformed dates and dates later than today with a useful message
- [ ] If a snapshot already exists for the chosen date, route to that snapshot rather than creating a duplicate
- [ ] Use the same create flow for today's and past dates

## Acceptance criteria

- [ ] Starting today's snapshot uses the current Europe/London date
- [ ] A past date opens the same snapshot-entry flow with that date selected
- [ ] A future date is rejected
- [ ] A date with an existing snapshot opens that saved snapshot
- [ ] An invalid date is handled as a user-facing validation error, not a server error
