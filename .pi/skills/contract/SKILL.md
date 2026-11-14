---
name: contract
description: Prepare a feature contract through the project contract workflow.
---

# Contract procedure

Wait for the user's feature description. Investigate relevant code and documents as evidence, not automatically approved intent. Clearly distinguish current behaviour, desired behaviour, assumptions and open questions.

Ask one material clarification question at a time using ask_user_question (or ordinary conversation if its TUI is unavailable). Draft purpose, observable behaviour, examples, exclusions and relevant decisions. Surface conflicts with cross-feature policies, including docs/db-schema-policies.md; obtain clarification rather than silently resolving them.

Do not produce an implementation plan. Save only the designated contract. Saving is not approval. Existing documents are labelled inputs, never approval by existence. Resume drafts separately from revisions of approved contracts. If approval is discovered later, stop edits and request explicit reopening through a new /create-contract session.

On completion state that saving is not approval and show the active feature's intended next-stage command supplied by the mode. It is unavailable until the next slice. Do not claim planning has started.
