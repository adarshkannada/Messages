# Agent Rules

Follow these rules for every change made in this repository:

## Mandatory Spec-First Workflow (Before Every Change)

Every time you are asked to implement a feature, bug fix, refactor, or any code change, you **MUST** first activate and follow the [`spec-driven-change`](.agents/skills/spec-driven-change/SKILL.md) skill:

1. **Analyze the requirement & perform static analysis** of the affected codebase.
2. **Ask clarifying questions** covering missing details, gaps, edge cases, and improvements before writing code.
3. **Write a detailed spec** into `/specs/` containing: **Requirement**, **Solution**, **Design**, **Implementation Plan**, **Test Plan**, and **Validation Plan**.
4. **Wait for explicit user approval** of the spec before modifying production code.
5. **Implement strictly following the approved spec**, then complete the mandatory post-change workflow below.

## Mandatory Workflow After Every Change

1. **Branch from latest `main`** — Fetch `origin` and check out a new branch from `origin/main` before committing new work.
2. **Test changes** — Build and verify compilation after every edit (e.g., `.\gradlew.bat :app:assembleFossDebug` or `:app:compileFossDebugKotlin`), and run any relevant static checks (`:app:detekt`, `:app:lintFossDebug`).
3. **Code review** — Review the full `git diff` for your changes before finishing. Check thread safety, lifecycle guards (`!isFinishing && !isDestroyed`), Compose state correctness, intent/URI safety, and code cleanliness.
4. **Identify defects** — Actively look for edge cases, hidden bugs, stale UI state, permission issues, and UX inconsistencies introduced or exposed by the change.
5. **Live test (mandatory for every new change and fix)** — After every new feature, bug fix, or code-review fix, build, install, and live-test the **exact changed behavior and affected edge cases** on the connected emulator/device (e.g., `emulator-5554`). A simple smoke-launch is **not** enough: exercise the real end-to-end user flows, verify screenshots/UI state (including light & dark modes when UI changes), check `logcat` for errors or crashes, and re-test after any subsequent edit.
6. **Fix issues** — Immediately fix any defects or issues uncovered during testing, code review, or live testing, then rebuild and re-run live tests.
7. **Prevent regressions** — Do not break existing functionality while implementing new features or fixes. Keep changes minimal, scoped, and consistent with the existing architecture. Re-test affected neighboring flows after fixes.
8. **Update changelog** — Keep `mychanges.md` up to date for **features and bug fixes only**. Do **not** add entries for documentation-only, rule/skill, or framework/tooling-only changes. Every new entry must be added at the top using the heading format `### <mon dd> - v<major>.<minor>` (lowercase 3-letter month, day, and bumped version — e.g., `### dec 25 - v1.12`), followed by a short, simple bullet list of changes (no separate version bullet, no long sentences).
9. **Commit and create PR** — Stage only intended files, commit cleanly on the new branch, push to `origin`, and open a pull request (or provide the GitHub PR creation link if `gh` is unavailable).

## Project Notes

- Main UI screens (`MainActivity.kt`, `ThreadActivity.kt`) use **Jetpack Compose** and Material 3. Legacy XML layouts (`item_message.xml`, `ThreadAdapter.kt`) still exist but are not used by the Compose `ThreadActivity`.
- There are currently no `src/test` or `src/androidTest` automated test suites configured in `:app`; rely on Gradle builds, static checks, and live device/emulator testing.
- Only update `mychanges.md` for completed **features and bug fixes** (skip docs-only, rule/skill, and framework/tooling-only changes). Use heading format `### <mon dd> - v<major>.<minor>` (e.g., `### dec 25 - v1.12`) with short, simple bullets. Do **not** use a date-only heading or put the version as a bullet item.
- App launcher name is `sms keeper` (configured in `app/build.gradle.kts` via `resValue("string", "app_launcher_name", "sms keeper")` and resource `strings.xml` files).
