# Spec: Remove Fossify Fake-Version Dialog & User-Facing Fossify Branding

- **Status:** Implemented & Verified
- **Date:** 2026-12-26
- **Branch:** `fix/remove-fossify-branding`

## 1. Requirement

### Problem Statement
Users see a warning dialog similar to *"you are using a fake version of the app, download the correct one from fossify.org"*. This happens because `MainActivity.onCreate()` calls `appLaunched(BuildConfig.APPLICATION_ID)` from `org.fossify:commons:6.1.6`, which flags any non-`org.fossify.*` package ID (`com.smskeeper`) as a fake copy of Fossify Messages.

Additionally, the app still contains user-facing Fossify branding and links (Fossify's `AboutActivity`, `org.fossify.contacts` package queries/intent routing, and a FossifyOrg GitHub comment in `strings.xml`), even though `sms keeper` is maintained independently.

### Functional Requirements
- [ ] FR-1: Remove the `appLaunched(BuildConfig.APPLICATION_ID)` call in `MainActivity.kt` so the Fossify fake-version / sideloading dialog never appears.
- [ ] FR-2: Replace Fossify's `AboutActivity` (`startAboutActivity(...)`) with a clean Material 3 Compose `AboutDialog` inside `MainActivity.kt` displaying **sms keeper**, version name (`BuildConfig.VERSION_NAME`), and a concise local description (no `fossify.org` links, FAQs, donation/store promos, or Fossify branding).
- [ ] FR-3: Remove `org.fossify.commons.activities.AboutActivity` declaration from `AndroidManifest.xml`.
- [ ] FR-4: Remove `<package android:name="org.fossify.contacts" />` and `<package android:name="org.fossify.contacts.debug" />` from `<queries>` in `AndroidManifest.xml`.
- [ ] FR-5: Remove the `org.fossify.contacts` / `org.fossify.contacts.debug` private-app routing branch from `Activity.startContactDetailsIntent()` in `app/src/main/kotlin/org/fossify/messages/extensions/Activity.kt` so it always opens the system Contacts app cleanly.
- [ ] FR-6: Remove the `https://github.com/FossifyOrg/Commons/...` comment from `app/src/main/res/values/strings.xml`.
- [ ] FR-7: Remove unused `FAQItem` import (and `checkWhatsNewDialog()` / `Release` import only if unused or Fossify-specific) in `MainActivity.kt`.

### Non-Functional Requirements
- Light and dark Material 3 theme support for the new Compose `AboutDialog`.
- Minimal, scoped changes — keep `org.fossify:commons` library internals and `package org.fossify.messages` untouched to avoid unnecessary regressions.
- No crashes or missing-activity errors when opening About or View Contact.

### Out of Scope / Non-Goals
- Renaming the Kotlin package / namespace from `org.fossify.messages` to `com.smskeeper`.
- Removing the `org.fossify:commons` Gradle dependency itself.
- Modifying `CustomizationActivity` or `ManageBlockedNumbersActivity` declarations (still used internally by Settings).

## 2. Solution

### Proposed Approach
1. **Eliminate the fake-version dialog**: Delete `appLaunched(BuildConfig.APPLICATION_ID)` from `MainActivity.onCreate()`.
2. **Replace `AboutActivity` with a local Compose `AboutDialog`**:
   - Add `isAboutDialogOpen` state in `MainScreen()`.
   - When the user taps **Menu → About**, open a clean M3 `AlertDialog` showing app name (`sms keeper`), version (`BuildConfig.VERSION_NAME`), and short local description (`"Independent SMS manager with smart categorization, OTP copy, and automatic bill & ticket reminders."`).
   - Delete `launchAbout()` and remove `org.fossify.commons.activities.AboutActivity` from `AndroidManifest.xml`.
3. **Clean remaining Fossify references**:
   - Remove `org.fossify.contacts` / `org.fossify.contacts.debug` `<queries>` entries in `AndroidManifest.xml`.
   - Simplify `Activity.startContactDetailsIntent()` in `extensions/Activity.kt` to open the standard Android Contacts lookup URI directly without checking for `org.fossify.contacts`.
   - Remove the `FossifyOrg/Commons` comment from `strings.xml`.

### Alternatives Considered
- **Option A: Full rename of `org.fossify.messages` → `com.smskeeper`.** Deferred per user selection; high churn across ~100 files with no user-visible benefit right now.
- **Option B: Remove `org.fossify:commons` entirely.** Deferred per user selection; 586+ references across every screen/dialog/adapter make it a separate multi-phase project.

### Static Analysis Findings
- **Anti-fake trigger**: `MainActivity.kt:127` → `appLaunched(BuildConfig.APPLICATION_ID)`.
- **About screen**: `MainActivity.kt:496` → `launchAbout()` calls `startAboutActivity(...)` → opens `org.fossify.commons.activities.AboutActivity` (`AndroidManifest.xml:119`).
- **Contacts coupling**: `AndroidManifest.xml:24-25` (`<queries>`) and `extensions/Activity.kt:67-86` (`startContactDetailsIntent`).
- **Comment URL**: `app/src/main/res/values/strings.xml:144` (`https://github.com/FossifyOrg/Commons/...`).

## 3. Design

### Affected Files & Symbols
| File | Change | Summary |
| :--- | :--- | :--- |
| `app/src/main/kotlin/org/fossify/messages/activities/MainActivity.kt` | Modify | Remove `appLaunched(BuildConfig.APPLICATION_ID)`; replace `launchAbout()` with Compose `AboutDialog` state & composable; clean unused `FAQItem` import. |
| `app/src/main/AndroidManifest.xml` | Modify | Remove `org.fossify.commons.activities.AboutActivity` and `org.fossify.contacts` / `.debug` `<queries>` entries. |
| `app/src/main/kotlin/org/fossify/messages/extensions/Activity.kt` | Modify | Remove `org.fossify.contacts` special-case in `startContactDetailsIntent()`. |
| `app/src/main/res/values/strings.xml` | Modify | Remove `FossifyOrg/Commons` URL comment. |

### UI / UX Design
- **`AboutDialog`** (Material 3 `AlertDialog`):
  - Title: `sms keeper` (bold, `titleLarge`) + info icon or subtle version pill `v${BuildConfig.VERSION_NAME}`.
  - Body: Short, neutral description of `sms keeper` (no external Fossify links, no ads/promos, no FAQ spam).
  - Single confirm button: `OK`.
  - Uses Material 3 theme colors exclusively for crisp Light & Dark mode rendering.

### Edge Cases & Error Handling
- No leftover `startAboutActivity` callers anywhere in the codebase.
- `startContactDetailsIntent()` keeps its `try / catch (e: Exception)` guard in case no Contacts app is installed.
- `appLaunched()` removal has no side effects on SMS permissions, database loading, or notifications (all handled directly in `MainActivity.onCreate()` via `loadMessages()`, `checkAndDeleteOldRecycleBinMessages()`, `clearAllMessagesIfNeeded()`, and `registerContactsObserverIfNeeded()`).

## 4. Implementation Plan

1. [ ] Create branch `fix/remove-fossify-branding` from latest `origin/main` (note: check whether to branch from `origin/main` or note `feat/robust-reminders` is separate).
2. [ ] Edit `MainActivity.kt`: remove `appLaunched(BuildConfig.APPLICATION_ID)`, replace `launchAbout()` with Compose `AboutDialog`.
3. [ ] Edit `AndroidManifest.xml`: remove `AboutActivity` and `org.fossify.contacts` `<queries>`.
4. [ ] Edit `extensions/Activity.kt`: remove `org.fossify.contacts` branch in `startContactDetailsIntent()`.
5. [ ] Edit `res/values/strings.xml`: remove `FossifyOrg/Commons` comment.
6. [ ] Build (`.\gradlew.bat :app:assembleFossDebug`).
7. [ ] Live-test on `emulator-5554`:
   - Fresh launch `com.smskeeper.debug` → verify **no** fake-version / `fossify.org` dialog appears.
   - Open **Menu → About** in Light & Dark modes → verify clean **sms keeper** Compose `AboutDialog`.
   - Check `logcat` for zero errors/crashes.
8. [ ] Update `mychanges.md` with bumped version entry (e.g. `### dec 26 - v1.14` or next version) and short bullets.
9. [ ] Commit cleanly, push to `origin`, and provide PR link.

## 5. Test Plan

### Automated / Build Checks
- `.\gradlew.bat :app:assembleFossDebug`

### Manual & Edge-Case Scenarios
| # | Scenario | Expected Result |
| :- | :--- | :--- |
| 1 | Fresh launch of `com.smskeeper.debug` | App opens directly to Personal tab with **no** fake-version / `fossify.org` dialog. |
| 2 | Menu → About (Light Mode) | Clean Compose `AboutDialog` opens showing `sms keeper`, version, and description. |
| 3 | Menu → About (Dark Mode) | Same dialog renders with crisp dark-mode contrast; `OK` dismisses cleanly. |
| 4 | Tap **View contact** in a thread | Opens system Android Contacts app without referencing `org.fossify.contacts`. |
| 5 | Grep for `fossify.org` / `appLaunched` / `FossifyOrg` | Zero remaining matches in `app/src`. |

## 6. Validation Plan

### Acceptance Criteria
- [ ] AC-1: No fake-version / `fossify.org` popup appears on launch or resume.
- [ ] AC-2: About dialog shows `sms keeper` branding and version with zero Fossify links or references.
- [ ] AC-3: `AndroidManifest.xml`, `extensions/Activity.kt`, and `strings.xml` contain no user-facing Fossify URLs, `AboutActivity`, or `org.fossify.contacts` references.
- [ ] AC-4: Build succeeds cleanly and `logcat` shows zero errors during live testing.

### Delivery Checklist
- [ ] Full `git diff` reviewed.
- [ ] Live-tested on `emulator-5554` in both light and dark modes.
- [ ] `mychanges.md` updated.
- [ ] Committed, pushed, and PR link provided.
