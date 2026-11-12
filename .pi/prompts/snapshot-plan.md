---
description: Plan the snapshot form against its approved specification
---

Read docs/snapshot-form.md and docs/db-schema-policies.md.

This stage is investigation and planning only.
Do not modify files, execute commands, or implement the feature.

Inspect the relevant snapshot/account code, database definitions,
and existing test conventions. Use targeted searches and reads,
not an exhaustive repository inventory.

Return at most 600 words:
1. A source-grounded implementation plan, naming affected files
   and any proposed new files.
2. How initial loading, date changes, and explicit balance loading
   will preserve the approved behaviour.
3. Verification to perform, using repository-supported commands.
   Clearly label these as proposed, not executed.
4. Remaining blockers, contradictions, or decisions not settled
   by the specification.

Do not silently change the specification or expand the scope.
If a schema change appears necessary, explain it without making it.

