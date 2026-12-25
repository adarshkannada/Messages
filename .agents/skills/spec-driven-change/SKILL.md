---
name: spec-driven-change
description: >-
  Mandatory spec-first workflow for implementing any feature, bug fix, or code change in this
  repository. Use whenever the user asks to implement, modify, add, fix, or refactor anything:
  analyze requirements, perform static analysis of the codebase, ask clarifying questions about
  gaps and improvements, write a detailed spec under /specs/, wait for user approval, and then
  implement strictly according to the approved spec.
---

# Spec-Driven Change Workflow

Every time the user asks to implement a change in this repository, **follow these phases in order**. Do **not** edit production source files until the user explicitly approves the written spec.

## Phase 1: Requirement Analysis & Static Analysis

1. **Parse the requirement** — Restate the goal, expected user-visible behavior, constraints, and non-goals.
2. **Perform static analysis** — Inspect the relevant parts of the codebase before asking questions:
   - Locate affected files, Compose screens (`MainActivity.kt`, `ThreadActivity.kt`), models, helpers, DAOs, resources, and any legacy XML adapters that could be impacted.
   - Trace existing data flow, state management, lifecycle handling, permissions, intents/URIs, and theme/dark-mode behavior.
   - Check for existing helpers, conventions, or related code that can be reused.
   - Identify potential risks, regressions, edge cases, and gaps between the request and the current architecture.

## Phase 2: Clarifying Questions

Before writing the final spec or any code, present concise, focused questions to the user covering:

- **Missing details / ambiguities** (e.g., exact behavior, UI placement, defaults, formatting, scope).
- **Edge cases & gaps** discovered during static analysis (e.g., empty/null inputs, dark mode, permissions, rotation/lifecycle, legacy vs Compose paths).
- **Suggested improvements** that are worth considering (clearly marked as optional).

Use `ask_question` / structured choices where helpful, or concise numbered questions in chat. Wait for the user's answers before proceeding to Phase 3.

## Phase 3: Write the Spec into `/specs/`

Once the user provides the needed details:

1. Create a markdown spec file at `/specs/<YYYY-MM-DD>-<kebab-case-slug>.md` (or `/specs/<kebab-case-slug>.md`) using [spec-template.md](./resources/spec-template.md).
2. Ensure **every** required section is filled with concrete, actionable details tailored to this repo:
   - **Requirement** — Problem statement, functional requirements, non-functional requirements, out-of-scope / non-goals.
   - **Solution** — Chosen approach, rationale, alternatives considered (if any), and impact on existing behavior.
   - **Design** — Exact files/symbols to add or modify, data models/state changes, UI/UX details (light & dark themes, Compose state, accessibility), error handling, and edge-case behavior.
   - **Implementation Plan** — Ordered, atomic step-by-step checklist the agent will follow, referencing exact file paths and functions.
   - **Test Plan** — Build & static check commands (`.\gradlew.bat :app:assembleFossDebug`, `:app:detekt`, `:app:lintFossDebug`), manual/device test scenarios, edge cases, and regression checks (note: `:app` has no automated `src/test` or `src/androidTest` suites unless added).
   - **Validation Plan** — Acceptance criteria checklist, live emulator/device verification steps (screenshots, UI inspection, `logcat` checks), code review checklist, and changelog (`mychanges.md`) update.
3. Share the link to the spec file, summarize any key decisions, and **explicitly ask the user to approve the spec** before implementation.

## Phase 4: Wait for Approval

- **STOP** after presenting the spec. Do not modify application code until the user approves.
- If the user requests changes to the spec, update the spec file in `/specs/` and ask for approval again.

## Phase 5: Implement Following the Approved Spec

Once the user approves:

1. Follow the approved **Implementation Plan** strictly. If an unexpected gap or deviation arises during implementation, stop and confirm with the user rather than silently diverging from the spec.
2. Execute the **Mandatory Workflow After Every Change** from [AGENTS.md](../../../AGENTS.md):
   - Branch from latest `origin/main`.
   - Build and run static checks (`:app:assembleFossDebug`, `:app:detekt`, `:app:lintFossDebug`).
   - Review the full `git diff` (thread safety, lifecycle guards, Compose state, intent/URI safety).
   - Identify and fix any defects.
   - Live-test on the connected emulator/device after **every** new change and fix (including review fixes) — exercise the exact changed behavior and edge cases from the Test Plan, not just a smoke-launch, and inspect screenshots/UI state and `logcat`.
   - Rebuild and re-run live tests after any fix uncovered during testing.
   - Prevent regressions in neighboring flows.
   - For **features and bug fixes only**, update `mychanges.md` at the top with heading `### <mon dd> - v<major>.<minor>` (e.g., `### dec 25 - v1.12`) and short, simple bullets (no date-only heading or separate version bullet). Skip `mychanges.md` for docs-only, rule/skill, or framework/tooling-only changes.
   - Commit cleanly on the branch, push to `origin`, and open a PR (or provide the PR link).
3. Verify every item in the spec's **Validation Plan** and report results to the user.
