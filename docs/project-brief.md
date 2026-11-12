# Project brief

## Purpose

A hosted personal-finance web application replacing a long-running
balance-tracking spreadsheet. It records dated account balances so finances
can be followed over time, without spreadsheet complexity as accounts and
banks change.

## Audience and scope

Design for private single-user use first, while retaining user-owned data
boundaries compatible with future multi-user use.

Prioritise a coherent, finishable v1: account management, trustworthy balance
snapshots, and useful historical reporting.

Budgeting, recurring bills, goals, categories, and broader fintech features
are outside the current scope.

## Core workflow

1. Manage institutions and their accounts.
2. Record dated balance snapshots for active accounts, using historical
   balances to reduce repetitive entry.
3. Review financial history and explicitly correct or delete snapshots
   when needed.
4. Archive unused accounts and institutions without losing historical records.

## Product principles

- Ownership boundaries and historical integrity take priority.
- Snapshot coverage and missing balances must be explicit rather than
  silently producing misleading totals.
- Archiving changes future inclusion, not historical records.
- Corrections to historical data should remain identifiable.

## Glossary 

- A **snapshot** is a capture of a user's active account balances on a specific date. 

## Detailed requirements

- Domain ownership, uniqueness, and lifecycle policies:
  `docs/db-schema-policies.md`.
- Feature-specific behaviour and implementation plans: `docs/features/`.

This brief describes intended product direction and constraints. It is not
an implementation-status report or evidence that every rule is enforced.
