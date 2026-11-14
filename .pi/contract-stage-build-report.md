# Contract-stage build report

## Files

- Moved `.pi/AGENTS.MD` to root `AGENTS.md`, unchanged; destination absence checked first.
- Added `.pi/extensions/workflow/index.ts` and `core.ts`: commands, branch-local state, structured context, reusable artifact guard.
- Added `.pi/extensions/question.ts`: byte-for-byte official installed example; origin recorded in README.
- Added `.pi/skills/contract/SKILL.md`, `.pi/tests/contract.test.mjs`, `.pi/README.md`, this report.
- Existing `approve-bash.ts` and `prompts/snapshot-plan.md` unchanged. No application/schema/dependency changes.

## Design

Used installed 1.5.2 extensions documentation and all requested examples, plus skills documentation. Verified `SessionManager.appendCustomEntry` against installed declaration. New sessions seed state via command-context `newSession({setup})`; replacement `session_start` owns permissions/UI. No stale runtime API use after switching and no model-triggering announcement. Active-branch restoration also handles tree navigation. Normal sessions persist only baseline tools, no active feature context.

Exact tool allowlist plus tool-call gate excludes unrelated modification tools. Shared stage/artifact derivation can target plan.md in future, but no plan mode is implemented. Paths use exact resolved equality and component filesystem checks, not protected-paths substring matching. Existing symlinks, nonregular targets and hard links are rejected. Built-in writer may create missing parents. State/prerequisite validation failures restrict tools and explain blockers.

Procedure and required inputs occupy one stable structured prompt section, refreshed without document-message accumulation. Existing contracts require user authority classification and explicit reopening confirmation for approved revisions. Approval is not inferred from document text. Classification relies on the user's explicit choice; authoritative approval/version tracking remains deferred. The skill still instructs the agent to stop if approval is discovered later.

## Executed checks

- `git status --short` initially: clean.
- Conflict preflight: all proposed destinations absent; move/copy succeeded.
- `node --test .pi/tests/contract.test.mjs`: first run failed because macOS temporary-directory alias differed from canonical repository path. One repair round canonicalized the test fixture root.
- Same command rerun: PASS (1 grouped test). Covers slug/target derivation, exact tools, write/edit allowed and denied paths, traversal, target and ancestor symlinks, no entry overwrite, mocked fresh entry/exit, baseline restoration, resume reconstruction, stable labelled context, busy rejection and malformed-state fail-closed gate.
- `git diff --check`: PASS at verification time.
- No package installs, model requests, application tests, database operations, migrations, resets, stashes, commits or pushes.

## Bounded explicit-classification correction

Removed both keyword-based approval checks from `workflow/index.ts`; retained existing-artifact classification and explicit reopening confirmation. Updated README and focused tests. Skill instructions and path/tool guards are unchanged. Drafts containing `Status: Draft — not approved` and incidental approved-vendor wording now pass mocked resumption and write/edit preflight. Regression checks also verify that cancelling reopening preserves session entries, tools and artifact, and confirming enters with `reopened approved contract` intent without overwriting the artifact.

Executed `node --test .pi/tests/contract.test.mjs`: PASS (1 grouped filesystem/mock lifecycle test, including existing path/tool restrictions). Executed `git diff --check`: PASS. No repair round needed, application changes or live model requests. These are mock/preflight checks, not live Pi tool execution or TUI integration.

## Limitations / untested

Tests use a stub replacement lifecycle, not live Pi. Real TUI question interaction, resource discovery/import resolution, actual runtime teardown/rebinding, compaction, resume across processes, two simultaneous sessions, replacement cancellation and provider prompt projection remain manually untested. README provides smoke steps. No live TUI/model integration tests were run. The later scripted SDK check initially blocked before tool execution, then passed after the separately authorized fixture correction recorded below.

Guard is not an OS sandbox; external filesystem races/direct extension writes remain outside it. Existing user shell behaviour is preserved. Baseline tools must remain registered on resume; missing tools block rather than silently broaden access. Approval-version tracking and an authoritative approval engine are deferred. No planning/implementation modes, dummy next-stage command or automation helpers were added.

## Scripted SDK integration verification attempt (historical; corrected below)

Scope: added `.pi/tests/workflow.integration.test.mjs` and updated README/report only. Production extension and pending UI adjustments unchanged. Existing working-tree changes were present at task entry; the earlier clean-status statement above describes the original build, not this task.

Verified installed Pi 1.5.2 SDK documentation, full-control/extensions examples and installed declarations/implementation for `ModelRuntime.registerProvider` / `streamSimple`, `createAssistantMessageEventStream`, `DefaultResourceLoader`, `SessionManager.inMemory`, and `bindExtensions`. The scripted-provider API is supported; no packages were installed or missing. The test uses disposable HOME/config/auth paths, clears inherited credential/environment configuration before SDK import, disables catalog network refresh, loads actual workflow/question extensions, and uses built-in tools. State is seeded in real in-memory branch entries, not by calling guard callbacks. It does not exercise workflow commands/session replacement.

Intended assertions: designated contract write succeeds; identical built-in probe write is denied with the exact destination restriction and no probe file; off-state control permits that probe. **These assertions were not reached and are not verified.**

Exact verification commands/results (output was bounded to normal test summaries/failure stacks):

1. `node --test .pi/tests/contract.test.mjs; node --test .pi/tests/workflow.integration.test.mjs; git diff --check`
   - Focused filesystem/mock lifecycle test: PASS, 1 test.
   - New SDK integration test: FAIL, 1 test, provider registration requires `baseUrl`.
   - Diff check: PASS, no output. The semicolon-separated command's final status does not imply the integration passed.
2. One repair round: supplied the custom provider's required placeholder `baseUrl: 'https://scripted.invalid'`; its transport is the scripted callback, not HTTP.
3. `node --test .pi/tests/contract.test.mjs && node --test .pi/tests/workflow.integration.test.mjs && git diff --check`
   - Focused test: PASS, 1 test.
   - Integration: FAIL, 1 test, `getActiveToolNames().includes('write')` is false after extension startup. Diff check skipped by `&&`.
4. `git diff --check`: PASS, no output (run separately after read-only diagnosis).

Read-only diagnosis: installed SDK `_refreshToolRegistry` filters registered built-in/custom tools through the explicit allowlist. The test fixture supplies `tools: ['write']`, but workflow `validate` requires all seven tools, so restoration fails closed and removes write. This is a fixture setup error, not evidence of a production defect. No production repair was attempted. Stopped test repairs after the one allowed round; the failing test remains clearly labelled, rather than substituting direct-handler mocks or claiming coverage.

No remote model requests or real user credential-file access were made. No scripted assistant/tool turns were reached. No live TUI/model testing, application tests, databases, migrations, production bypass commands, or UI changes were performed. At that point, a future authorized repair was required to correct fixture tool registration before establishing pipeline coverage.

## Authorized fixture correction — scripted SDK integration PASS

Changed only the integration fixture's `createAgentSession` allowlist to `['read', 'grep', 'find', 'ls', 'question', 'write', 'edit']` and strengthened the pre-write assertion to exact active-tool-set equality (sorted for order independence). Seeded baseline `['write']`, off-mode control, guard and production validation are unchanged. No assertions were removed or direct-handler calls substituted.

Executed exact commands:

- `node --test .pi/tests/contract.test.mjs .pi/tests/workflow.integration.test.mjs`: PASS, 2 tests, 0 failures, 0 skipped; exit 0.
- `git diff --check` (separate invocation after tests): PASS, no output; exit 0.

All three scripted SDK pipeline scenarios now pass: designated contract file written with expected contents; `guard-probe.md` rejected with the exact contract-destination restriction and left absent; the same probe arguments succeed with workflow state off and write-only baseline restored. The integration also verifies persisted tool results, execution-end events, no extension errors, and exactly six scripted provider responses (three tool-call turns and three terminal turns). No additional repair round was needed after the authorized fixture correction.

This is actual Pi SDK tool-pipeline integration using the real workflow extension and built-in writer with scripted assistant responses, not live TUI/model testing. Command-driven session replacement, interactive classification and other manual smoke scenarios remain unverified. No production/UI/application changes, package installations, remote model requests or real credential access were performed during that fixture correction.

## Authorized contract-mode display adjustment

Changed `.pi/extensions/workflow/index.ts` display only: bottom status uses the repository-relative artifact path (`contract · docs/features/<feature>/contract.md`); upper widget has only feature/intent and next-stage command lines. Canonical absolute targets, permissions, state format, approvals, session transitions, required context and tool selection are unchanged.

Focused mocked-lifecycle assertions in `.pi/tests/contract.test.mjs` verify the exact relative status, exact two-line widget (no duplicate path), unchanged absolute state target, restored contract display, and clearing both UI elements on workflow exit, off-state tree restoration and restoration of a branch with no workflow entry. README updated to describe the display.

Executed:
- `node --test .pi/tests/contract.test.mjs .pi/tests/workflow.integration.test.mjs`: PASS, 2 tests, 0 failures, 0 skipped; exit 0.
- `git diff --check` (separately): PASS, no output; exit 0.

No repair round needed. Display assertions use the mocked UI/lifecycle; the accompanying passing integration check exercises the real SDK tool pipeline with scripted assistant responses, not live TUI/model rendering. No application changes or remote model requests.
