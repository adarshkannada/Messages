# Spec: Replace Inherited FossifyOrg Workflows with Standalone CI

- **Status:** Approved & Implemented
- **Date:** 2026-12-28
- **Branch:** `chore/standalone-github-actions-ci`

## 1. Requirement

### Problem Statement
After detaching `adarshkannada/Messages` from its upstream Fossify fork, 10 inherited GitHub Actions workflows in `.github/workflows/` still reference reusable workflows in `FossifyOrg/.github`. Those workflows fail because they require Fossify's internal GitHub App secrets (e.g., `app-id` / `client-id` in `actions/create-github-app-token`) and Play Store configuration.

### Functional Requirements
- [ ] FR-1: Remove all 10 inherited `FossifyOrg` workflow files from `.github/workflows/`.
- [ ] FR-2: Keep the existing [release-apk.yml](file:///C:/Users/freedom/Documents/github/Messages/.github/workflows/release-apk.yml) unchanged.
- [ ] FR-3: Add a standalone [ci.yml](file:///C:/Users/freedom/Documents/github/Messages/.github/workflows/ci.yml) workflow that runs on `pull_request` (targeting `main`), `push` (to `main`), and `workflow_dispatch`:
  - Sets up JDK 21 (`temurin`) and Gradle (`gradle/actions/setup-gradle@v4`).
  - Runs `./gradlew :app:assembleFossDebug :app:testFossDebugUnitTest`.
  - Uploads unit test reports (`app/build/reports/tests/testFossDebugUnitTest/`) when tests fail.

### Non-Functional Requirements
- Zero dependency on `FossifyOrg` repositories or custom secrets.
- Minimal permissions (`contents: read`).
- Matches JDK 21 and Gradle action versions already used in `release-apk.yml`.
- Concurrency group cancels superseded PR runs to save Actions minutes.
- Skip `mychanges.md` update (tooling/CI-only change per `AGENTS.md`).

### Out of Scope / Non-Goals
- Modifying [release-apk.yml](file:///C:/Users/freedom/Documents/github/Messages/.github/workflows/release-apk.yml).
- Uploading debug APK artifacts on every PR.
- Adding Detekt or Android Lint steps to CI.
- Re-creating FossifyOrg housekeeping workflows (`pr-labeler`, `no-response`, `image-minimizer`, `update-commons`, `update-lint-baselines`, `validate-fastlane-metadata`, `release`, `prepare-release-pr`).

## 2. Solution

### Proposed Approach
Delete the 10 inherited FossifyOrg workflow files and add a single, clean `.github/workflows/ci.yml` tailored to `sms keeper`'s actual Gradle tasks (`:app:assembleFossDebug` and `:app:testFossDebugUnitTest`).

### Alternatives Considered
- **Option A — Disable workflows in GitHub UI only:** Rejected because stale `FossifyOrg` YAML files remain in git and can be accidentally re-enabled.
- **Option B — Copy FossifyOrg's reusable workflow internals:** Rejected because they rely on FossifyOrg's Play Store tracks, Fastlane setup, and GitHub App credentials.

### Static Analysis Findings
- **Files inspected:** All 11 files in `.github/workflows/` (`release-apk.yml` is standalone and uses `actions/checkout@v4`, `actions/setup-java@v4` with JDK 21 `temurin`, and `gradle/actions/setup-gradle@v4`; the other 10 all call `uses: FossifyOrg/.github/.github/workflows/...`).
- **Risks & gaps:** No app source code or Gradle scripts are touched. Confirm `gradlew` has executable permissions on Linux runners (it already runs in `release-apk.yml`).

## 3. Design

### Affected Files & Symbols
| File | Change | Summary |
| :--- | :--- | :--- |
| `.github/workflows/ci.yml` | Add | Standalone CI running `:app:assembleFossDebug :app:testFossDebugUnitTest` on PR/push to `main` and manual dispatch. |
| `.github/workflows/pr.yml` | Delete | Inherited FossifyOrg workflow. |
| `.github/workflows/testing-build.yml` | Delete | Inherited FossifyOrg workflow. |
| `.github/workflows/release.yml` | Delete | Inherited FossifyOrg workflow. |
| `.github/workflows/prepare-release-pr.yml` | Delete | Inherited FossifyOrg workflow. |
| `.github/workflows/update-commons.yml` | Delete | Inherited FossifyOrg workflow (cron causing `client-id` error). |
| `.github/workflows/update-lint-baselines.yml` | Delete | Inherited FossifyOrg workflow. |
| `.github/workflows/validate-fastlane-metadata.yml` | Delete | Inherited FossifyOrg workflow. |
| `.github/workflows/pr-labeler.yml` | Delete | Inherited FossifyOrg workflow. |
| `.github/workflows/no-response.yml` | Delete | Inherited FossifyOrg workflow. |
| `.github/workflows/image-minimizer.yml` | Delete | Inherited FossifyOrg workflow. |

### Workflow Design (`ci.yml`)
- `name: CI`
- Triggers: `pull_request` (`branches: [main]`, ignoring docs-only paths optionally? Keep it running on all PRs to `main` or ignore `*.md` / `specs/**` so docs PRs stay instant — let's ignore `specs/**` and `*.md` on `pull_request` & `push` while `workflow_dispatch` always runs).
- `permissions: contents: read`
- `concurrency: { group: ci-${{ github.workflow }}-${{ github.ref }}, cancel-in-progress: true }`
- Job `build-and-test` on `ubuntu-latest`:
  1. `actions/checkout@v4`
  2. `actions/setup-java@v4` (`distribution: temurin`, `java-version: 21`)
  3. `gradle/actions/setup-gradle@v4`
  4. `run: ./gradlew :app:assembleFossDebug :app:testFossDebugUnitTest --stacktrace`
  5. `if: failure()` → `actions/upload-artifact@v4` uploading `app/build/reports/tests/testFossDebugUnitTest/` (retention 7 days).

## 4. Implementation Plan

Ordered checklist for execution after approval:
1. [ ] Fetch `origin` and create branch `chore/standalone-github-actions-ci` from `origin/main`.
2. [ ] Delete the 10 inherited `FossifyOrg` workflow files from `.github/workflows/`.
3. [ ] Create `.github/workflows/ci.yml` as designed above.
4. [ ] Verify `.github/workflows/` contains only `ci.yml` and `release-apk.yml`, and verify zero leftover `FossifyOrg/.github` references via `git grep`.
5. [ ] Validate YAML syntax locally (PowerShell/Python check if available) and run `.\gradlew.bat` check via `studio_gradle_build` (`:app:assembleFossDebug :app:testFossDebugUnitTest`).
6. [ ] Review full `git --no-pager diff` line by line.
7. [ ] Commit cleanly (do **not** edit `mychanges.md` — tooling/CI-only change), push to `origin`, and provide the PR creation link.

## 5. Test Plan

### Automated / Local Checks
- `git grep "FossifyOrg/.github"` returns no matches.
- Only `ci.yml` and `release-apk.yml` exist in `.github/workflows/`.
- `:app:assembleFossDebug :app:testFossDebugUnitTest` succeeds locally via Gradle.
- YAML syntax validation passes for `.github/workflows/ci.yml`.

### Remote CI Verification (after push / PR)
- Confirm `CI` runs cleanly on the PR / `workflow_dispatch` with zero `create-github-app-token` errors.
- Confirm `release-apk.yml` remains intact and untouched.

## 6. Validation Plan

### Acceptance Criteria
- [ ] AC-1: All 10 `FossifyOrg` workflow files are deleted.
- [ ] AC-2: `release-apk.yml` is unchanged.
- [ ] AC-3: `ci.yml` is valid YAML, uses no FossifyOrg references or secrets, and runs `:app:assembleFossDebug :app:testFossDebugUnitTest`.
- [ ] AC-4: `git grep "FossifyOrg/.github"` finds zero remaining references.
- [ ] AC-5: Branch pushed to `origin` with PR link provided (`mychanges.md` unchanged per `AGENTS.md`).
