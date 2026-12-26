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
2. **Test changes** — Build and verify compilation after every edit (e.g., `.\gradlew.bat :app:assembleFossDebug` or `:app:compileFossDebugKotlin`), run JVM unit tests (`.\gradlew.bat :app:testFossDebugUnitTest`), and add/update unit tests in `app/src/test/` whenever touching pure-logic helpers (parsers, formatters, filters, classifiers).
3. **Hard pre-commit code review gate** — Do **not** commit until ALL of the following are done:
   - Run `studio_analyze_file` on **every** modified Kotlin file and fix all new errors and unused imports.
   - Read the **full** `git --no-pager diff` line by line (never only `git diff --stat`).
   - Run `git grep` to confirm zero leftover references when removing symbols/features.
   - Check regex/substring false positives (word boundaries, ordinals, leap dates, negative/fallback branches), thread safety, lifecycle guards (`!isFinishing && !isDestroyed`), Compose state persistence (`remember` vs `rememberSaveable`), stale `remember(...)` keys, and intent/URI safety.
4. **Identify defects** — Actively look for edge cases, hidden bugs, stale UI state, permission issues, and UX inconsistencies introduced or exposed by the change.
5. **Live test (mandatory for every new change and fix)** — After every new feature, bug fix, or code-review fix, build, install, and live-test the **exact changed behavior and affected edge cases** on the connected emulator/device (e.g., `emulator-5554`). A simple smoke-launch is **not** enough: exercise real end-to-end user flows, include at least **one negative/edge case** and **one config-change check** (dark mode / rotation on the modified screen), verify screenshots/UI state, check `logcat` for errors or crashes, and re-test after any subsequent edit.
6. **Fix issues** — Immediately fix any defects or issues uncovered during testing, code review, or live testing, then rebuild and re-run unit + live tests.
7. **Prevent regressions** — Do not break existing functionality while implementing new features or fixes. Keep changes minimal, scoped, and consistent with the existing architecture. Re-test affected neighboring flows after fixes.
8. **Update changelog** — Keep `mychanges.md` up to date for **features and bug fixes only**. Do **not** add entries for documentation-only, rule/skill, or framework/tooling-only changes. Every new entry must be added at the top using the heading format `### <mon dd> - v<major>.<minor>` (lowercase 3-letter month, day, and bumped version — e.g., `### dec 25 - v1.12`), followed by a short, simple bullet list of changes (no separate version bullet, no long sentences).
9. **Commit and create PR** — Stage only intended files, commit cleanly on the new branch, push to `origin`, and open a pull request (or provide the GitHub PR creation link if `gh` is unavailable).

## Project Notes

- Read `ARCHITECTURE.md` first for build config, Compose vs. View screens, package map, Room schema info, and the quick "Where to Look" index. Update `ARCHITECTURE.md` only when adding, removing, or moving major components or packages.
- Main UI screens (`MainActivity.kt`, `ThreadActivity.kt`, `SettingsActivity.kt`) use **Jetpack Compose** and Material 3. Legacy XML layouts (`item_message.xml`, `ThreadAdapter.kt`) still exist but are not used by the Compose `ThreadActivity`.
- JVM unit tests live under `app/src/test/` (run via `.\gradlew.bat :app:testFossDebugUnitTest`). There are currently no `src/androidTest` instrumented tests; rely on unit tests, Gradle builds, static checks, and live device/emulator testing.
- Only update `mychanges.md` for completed **features and bug fixes** (skip docs-only, rule/skill, and framework/tooling-only changes). Use heading format `### <mon dd> - v<major>.<minor>` (e.g., `### dec 25 - v1.12`) with short, simple bullets. Do **not** use a date-only heading or put the version as a bullet item.
- App launcher name is `sms keeper` (configured in `app/build.gradle.kts` via `resValue("string", "app_launcher_name", "sms keeper")` and resource `strings.xml` files).
