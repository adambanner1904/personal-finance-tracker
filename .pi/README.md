# Feature workflow (Pi 1.5.2)

## Commands

- `/create-contract <lowercase-hyphenated-feature>` starts a fresh contract session. Supply the feature description in the next message. Input: project brief and contract procedure; output: `docs/features/<feature>/contract.md`.
- `/create-plan <feature>` starts a fresh planning session. Requires an existing ordinary `docs/features/<feature>/contract.md`, the planning procedure, and explicit user confirmation that they reviewed and approved the current contract for planning. Output: `docs/features/<feature>/plan.md`.
- `/workflow-off` starts a fresh normal session and restores the original pre-workflow tool selection, including from blocked states with a valid baseline.

Entry requires an idle agent and validates prerequisites before replacing the session. It never creates/overwrites artifacts or requests a model response merely to announce entry. Cancellation leaves session, tools and files unchanged. No preceding discussion is copied to the new session.

Existing targets require explicit classification: resume draft, or reopen an approved artifact with additional reopening confirmation. Approval is never inferred from wording or existence. Saving either document is not approval. Contract-mode behaviour is retained; its next-stage command is now available. The unchanged contract skill's historical unavailable notice is explicitly superseded by mode context.

## Planning approval and recovery

Confirmation identifies the contract's relative path and SHA-256 fingerprint of its raw bytes. The fingerprint is checked after confirmation and again immediately before entry, including after existing-plan classification/reopening. State stores `approvedInput: { path, sha256 }` in the active branch's custom workflow entry. No project-global approval flag or keyword parser is used.

Restoration (reload/resume/tree), every planning run, and tool-call preflight recheck the safe contract path and exact byte fingerprint. Missing, changed, symlinked, hard-linked or otherwise unsafe input blocks modifications and shows a clear blocked state. It never silently approves new contents. Recover with:

```text
/workflow-off
/create-plan <feature>
```

Review and explicitly confirm the current contract again. Repair missing/unsafe files externally first where necessary. A blocker remains latched in the current extension instance; restoration revalidates the recorded fingerprint rather than replacing it. Malformed state or unavailable baseline tools fails closed; an invalid/unrecoverable baseline cannot be reconstructed by the extension.

## Permissions and context

Both stages expose exactly `read`, `grep`, `find`, `ls`, `ask_user_question`, `write`, `edit`. Only the designated stage artifact can be written/edited; the planning contract is read-only. Exact destination checks reject traversal, existing symlink components, nonordinary targets and hard-linked targets. Missing parents are permitted for built-in write's parent creation. No bash, codemode or alternative modification tool is exposed.

Planning automatically supplies its procedure, fingerprint-matched contract, and existing plan labelled with its draft/reopened intent. Stable structured `contract_workflow` / `plan_workflow` context is refreshed rather than appending repeated required-input messages. Discover code/policies/technical documentation selectively. The planning procedure requires actual code inspection, one material question at a time, and stopping for contract amendment/reapproval when a product decision is missing. It prohibits application implementation and executing application checks. Proposed checks must be distinguished from executed evidence.

State remains version 1 with the existing custom-entry key. Legacy `question` names in saved baselines are mapped to `ask_user_question` in memory during restoration; session files are not rewritten. Only plan entries require an approved-input fingerprint. The original baseline is preserved through contract/plan/off transitions. Tree navigation to a branch without workflow state restores the preceding workflow's baseline. Off/no-workflow clears workflow displays and the next run clears workflow prompt sections.

## Display

Bottom status: `plan · docs/features/<feature>/plan.md` (or the corresponding contract path), relative to repository root. The two-line upper widget shows feature/intent and next command without repeating the artifact path. Internal paths remain canonical absolute paths. Planning shows the copyable `/implement <feature>` as **unavailable**. No dummy implementation command is registered.

## Boundaries

This is extension policy, not OS isolation. Guards apply to model tool calls (including nested calls), not external programs, other extensions' direct filesystem access or user shell escapes. The Bash approval gate is installed globally at `~/.pi/agent/extensions/approve-bash.ts`, not in this project's extensions directory. It requires approval for every agent Bash command and blocks Bash when interactive approval is unavailable. Its behaviour and user shell behaviour are unchanged. Do not bypass the workflow with shell escapes. Built-in tools must not be overridden by unrelated extensions. There is an unavoidable filesystem check/use race, including between approval checks and later reads/writes; repeated validation narrows but does not eliminate it. Full required documents are supplied without silent truncation and can consume substantial model context.

Clarification uses the global `~/.pi/agent/extensions/ask-user-question.ts` extension, which must be installed. The duplicate project-local question tool has been removed. It requires the TUI; planning stops for interactive clarification if it is unavailable. The SDK test explicitly loads that global file before isolating HOME and does not discover other user resources. `/skill:grill-me` is a separate global interview; use `/workflow-off` first for an independent interview rather than mixing it with the artifact-writing workflow.

## Checks

```sh
node --test .pi/tests/contract.test.mjs .pi/tests/workflow.integration.test.mjs
git diff --check
```

Focused tests use disposable filesystem fixtures and mocked ExtensionAPI/lifecycle/UI handlers; they are not pipeline integration. The scripted SDK test uses installed Pi 1.5.2, actual extensions and built-in write/edit through the real tool pipeline, isolated HOME/config/auth paths, in-memory sessions and predetermined provider responses. No remote model or real credential access. It seeds branch state: command-driven session replacement and interactive approval are covered by mocks/source inspection, not SDK pipeline tests.

Live TUI/restart checks are separate and unexecuted: verify resource discovery, confirmation/cancellation dialogs, no entry model request, fresh-session context, relative-path display, reload, quit/resume, tree navigation, blocked recovery, original baseline restoration across transitions, existing shell gate and independent sessions. See `.pi/planning-stage-build-report.md` for this slice's executed results and limitations; the contract-stage report retains historical results.
