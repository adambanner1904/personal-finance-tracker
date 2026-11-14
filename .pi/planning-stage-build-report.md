# Planning-stage build report

## Scope and exact changes

- `.pi/extensions/workflow/core.ts`: reused slug/artifact derivation and exact-artifact filesystem guard; added raw-byte SHA-256 contract reading/comparison; extended version-1 validation to planning state with an `approvedInput` path/digest. Old contract/off states remain valid without new fields.
- `.pi/extensions/workflow/index.ts`: added `/create-plan`; idle/prerequisite checks, explicit reviewed/approved-contract confirmation, post-confirmation and final pre-entry fingerprint checks, existing-plan draft/reopened classification and reopening confirmation. Entry never writes artifacts or sends a model-triggering announcement. Fresh sessions seed only custom workflow state, not the preceding discussion.
- Planning restoration, run preparation and tool preflight validate the approved input and fail closed. A blocked status/widget explains recovery: `/workflow-off`, then `/create-plan <feature>` to review and confirm the current contract again. Exit validates the baseline independently of broken artifacts. All stage transitions retain the original baseline, including transitions through off; tree navigation to a branch without state restores the preceding workflow baseline.
- Preserved contract architecture, guard and classification. Contract UI now advertises the implemented planning command. Context explicitly supersedes the unchanged contract skill's historical unavailable notice. Relative status paths and nonduplicating two-line widgets remain; planning advertises `/implement <feature>` as unavailable, without registering it.
- `.pi/skills/plan/SKILL.md`: automatic planning procedure: selective actual-code inspection, distinction between requirements/facts/technical choices, one question at a time, stop for product amendment/reapproval, bounded steps/files/dependencies, example-linked proposed checks, risks/exclusions, no application implementation/check execution, saving is not approval.
- `.pi/tests/contract.test.mjs`: retained contract regressions; added grouped filesystem/mock planning entry, confirmation/cancellation, entry-time drift, lifecycle, context, UI, baseline, restored fingerprint and unsafe-input tests.
- `.pi/tests/workflow.integration.test.mjs`: extended existing installed-SDK scripted pipeline fixture with actual built-in write/edit planning restrictions, raw-byte drift/deletion/symlink/hard-link pre-execution blocking, invalid-input restoration and provider-facing nonaccumulating required context.
- `.pi/README.md`: commands, fingerprint/recovery/state compatibility, permissions/context/display, test boundaries and untested live checks.
- Added this report. No changes to approve-bash.ts, question.ts, snapshot-plan.md, root AGENTS.md, application code, dependencies, real feature artifacts or databases. Pre-existing untracked/deleted working-tree files were not reset, stashed or otherwise cleaned up.

## Approval fingerprint behaviour

`approvedInput: { path, sha256 }` lives in the branch-local `project-workflow-v1` custom entry. The digest hashes raw bytes, without line-ending or Markdown normalization. The confirmation identifies path and digest and asks the user to confirm they reviewed and approved that current contract. Existence/keywords never grant approval. The extension checks immediately after confirmation, after any plan reopening dialogue and immediately before requesting replacement. Restoration checks again, so filesystem changes during replacement result in a blocked planning session rather than permission to modify.

Every planning run supplies only a fingerprint-matched contract in its required context. Every tool-call preflight also rechecks the contract (including before write/edit). Missing, changed or unsafe input removes mutation tools, blocks the pending call and shows recovery instructions. State never updates the digest to match changed input. A blocker is latched within the current instance; reload/tree restoration revalidates the original persisted fingerprint. Approved-contract writes remain prohibited even with a matching fingerprint.

## Installed API/source inspection (not runtime evidence)

Read installed Pi 1.5.2 extension documentation in full, skills and SDK documentation, relevant official pirate and plan-mode examples (including plan-mode utilities/README), and the SDK full-control example. Inspected installed declarations/implementation for command `newSession` setup, branch custom entries, runtime replacement ordering, tool-call gating, structured prompt options, session prompt lifecycle and pi-ai transcript prompt replay.

Kept the existing supported `newSession({ setup: ...appendCustomEntry... })` architecture. Replacement binding/session_start owns tool/UI restoration; no old pi/context is used after successful replacement. Stable structured sections are refreshed via `before_agent_start`, not persistent document messages. The installed example's bash allowlist/execution mode was deliberately not adopted: this slice exposes exactly seven tools and only permits plan mutations.

## Executed checks

Initial inspection included `git status --short`, directory listings and bounded `rg` queries of installed source. Existing working-tree changes were present at entry.

1. `node --test .pi/tests/contract.test.mjs .pi/tests/workflow.integration.test.mjs`
   - FAIL: 2 focused grouped tests passed; SDK grouped test failed at its post-run prompt assertion (`0 !== 1`). Contract and planning destination write/edit assertions preceding that assertion passed. Later drift/restoration cases were not yet reached.
2. One repair round, test fixture only: replaced post-run `session.systemPrompt` inspection with supported `getCurrentSystemPrompt(context.messages)` captured inside the scripted provider. Installed source shows run-specific prompt options are cleared after completion; inspecting the actual provider-facing transcript tests the intended property.
3. Same exact command rerun:
   - PASS: 3 tests, 0 failures, 0 skipped; exit 0.
   - Scripted SDK uses 26 predetermined provider responses (13 tool turns plus terminal turns), no HTTP/model fallback. It verifies contract write/control behaviour, plan write/edit success, contract/unrelated write/edit rejection with destination-specific pipeline errors, unchanged files on denial, input mutation after run preparation and before tool execution, removal of mutation tools, fingerprint rechecks on reopened sessions, and one effective copy of each required planning-input section.

`git diff --check` is run separately after writing this report; its result is recorded below.

No application tests, database starts, migrations, package installs, remote model requests, real credential access or infrastructure operations were performed.

## Evidence boundaries and limitations

- Focused tests: disposable filesystem fixtures plus direct-handler mocks for UI/commands/session replacement. They verify cancellation, prerequisites, classification, fingerprint binding, relative UI, baseline transitions, off recovery and stable context. These are **not** pipeline integration.
- Scripted SDK integration: real installed Pi 1.5.2 resource loader, extensions, branch-local in-memory session state, built-in tools and actual tool pipeline. Isolated environment/HOME/auth paths and scripted provider prevent real credential discovery/network model calls. State is seeded; it does **not** verify interactive command-driven runtime replacement or live approval dialogs. Source inspection supports those APIs but is not execution evidence.
- Live TUI rendering, question interaction, /reload resource discovery, process restart/resume, real tree navigation and command replacement cancellation by other extensions remain untested here; the user will perform these separately. Mock lifecycle and fresh SDK-session restoration do not establish those live behaviours.
- This is extension policy, not OS isolation. Other extensions' direct writes, external processes and user shell escapes are outside the guard. Existing shell approval behaviour is unchanged. Built-ins must not be replaced by untrusted tool overrides. Filesystem check/use races remain, including during entry, between validated reads and subsequent requests, and between preflight and mutation. Repeated checks do not eliminate that limitation.
- Approval attests to the user's confirmation, not an independent authority engine or tamper-proof session storage. No plan approval/implementation engine is added. Malformed/unavailable original baselines fail closed rather than inventing normal permissions. Full required artifacts can consume significant context.
