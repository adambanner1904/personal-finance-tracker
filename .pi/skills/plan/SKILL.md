---
name: plan
description: Prepare an implementation plan from the explicitly approved contract in planning workflow mode.
---

# Planning procedure

Use the mode-supplied planning procedure, fingerprint-matched approved contract and existing plan (if any). The contract is a read-only product input, not a draft to repair. An existing plan is a draft or explicitly reopened artifact according to the user's classification, never approved by wording or existence.

Inspect actual code before proposing repository-specific changes. Selectively discover relevant components, tests, policies (including docs/db-schema-policies.md when relevant) and technical documentation. Read build/configuration files for technical facts where needed. Do not load the preceding contract debate or the entire repository.

Distinguish approved product requirements, observed repository facts (cite files), technical choices and unresolved questions. Ask one material clarification at a time using ask_user_question. If ask_user_question is unavailable, stop and request interactive clarification. If a missing product decision or contradiction requires a contract change, stop planning and request contract amendment and explicit reapproval; do not quietly repair the contract through implementation assumptions. Use /workflow-off, then /create-contract <feature> for amendment, and /create-plan <feature> to confirm the reviewed current contract again.

Produce a bounded implementation plan containing:
- Scope and references to approved contract behaviours/examples.
- Relevant repository evidence and justified technical choices.
- Ordered, reviewable implementation steps, affected components/files and dependencies between steps.
- Proposed checks mapped to contract examples, including negative/boundary cases.
- Risks, historical/transactional or ownership concerns where relevant, exclusions and remaining blockers.

Clearly distinguish proposed checks from executed evidence. Do not implement application changes, execute application checks, install dependencies, start infrastructure or apply migrations. Only save/edit the designated plan.md; never modify the approved contract. If the mode reports an approved-input blocker, stop modifications and give its recovery instruction. Do not bypass restrictions.

Saving the plan is not approval. Request explicit plan review and approval before any later implementation. On completion show the mode-supplied copyable /implement <feature> command, clearly marked unavailable. Do not claim implementation has started.
