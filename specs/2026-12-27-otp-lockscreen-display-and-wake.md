# Spec: Show OTP on Lock Screen & Wake Screen

- **Status:** Draft (Awaiting User Approval)
- **Date:** 2026-12-27
- **Branch:** `fix/robust-reminder-detection` (same PR as requested)

## 1. Requirement

### Problem Statement
When an OTP SMS arrives while the phone is locked or its screen is off, the user has to pick up the phone, wake it, unlock it, and read/copy the OTP to type it into a computer browser.

Current state (verified via static analysis):
- **Not supported.** [NotificationHelper.kt](file:///C:/Users/freedom/Documents/github/Messages/app/src/main/kotlin/org/fossify/messages/helpers/NotificationHelper.kt) does not set `VISIBILITY_PUBLIC` on OTP notifications or on its notification channel.
- It does not wake the screen when an OTP arrives while the screen is off (though `android.permission.WAKE_LOCK` is already declared in [AndroidManifest.xml](file:///C:/Users/freedom/Documents/github/Messages/app/src/main/AndroidManifest.xml#L11)).
- There is no setting in [Config.kt](file:///C:/Users/freedom/Documents/github/Messages/app/src/main/kotlin/org/fossify/messages/helpers/Config.kt) or [SettingsActivity.kt](file:///C:/Users/freedom/Documents/github/Messages/app/src/main/kotlin/org/fossify/messages/activities/SettingsActivity.kt) to control showing OTPs on the lock screen.

### Functional Requirements
- **FR-1 (New Setting):** Add a boolean preference `showOtpOnLockScreen` (`SHOW_OTP_ON_LOCK_SCREEN = "show_otp_on_lock_screen"`) in [Config.kt](file:///C:/Users/freedom/Documents/github/Messages/app/src/main/kotlin/org/fossify/messages/helpers/Config.kt), **ON (`true`) by default**.
- **FR-2 (Settings UI):** Add a **"Notifications"** card in [SettingsActivity.kt](file:///C:/Users/freedom/Documents/github/Messages/app/src/main/kotlin/org/fossify/messages/activities/SettingsActivity.kt) with a Material 3 Compose `SettingsSwitchItem`:
  - Title: `"Show OTP on lock screen"`
  - Subtitle: `"Wake screen briefly and display OTP codes on the lock screen"`
  - Bound to `config.showOtpOnLockScreen` with Compose state persistence.
- **FR-3 (Dedicated Public OTP Notification Channel):**
  - Add `OTP_NOTIFICATION_CHANNEL_ID = "sms_keeper_otp"` in [Constants.kt](file:///C:/Users/freedom/Documents/github/Messages/app/src/main/kotlin/org/fossify/messages/helpers/Constants.kt).
  - When an OTP is detected (`otpMatch != null`) **and** `config.showOtpOnLockScreen` is `true` **and** the thread does not have a custom notification channel:
    - Route the notification to `sms_keeper_otp` created with `IMPORTANCE_HIGH` and `lockscreenVisibility = Notification.VISIBILITY_PUBLIC`.
    - Set `builder.setVisibility(NotificationCompat.VISIBILITY_PUBLIC)` on the notification itself.
    - Make the OTP prominently visible in the lock-screen notification (e.g., `setPublicVersion(...)` or `VISIBILITY_PUBLIC` with the highlighted `displayBody` and `Copy <code>` action so it's readable without unlocking — even when `lockScreenVisibilitySetting` is `LOCK_SCREEN_SENDER` or `LOCK_SCREEN_NOTHING`? When `showOtpOnLockScreen` is ON, show OTP code clearly on lock screen regardless of `lockScreenVisibilitySetting`!).
    - Wait: keep `LOCK_SCREEN_SENDER_MESSAGE` default behavior intact, and when `showOtpOnLockScreen` is ON + `otpMatch != null`, set `VISIBILITY_PUBLIC` and include `Copy <code>` action + OTP title/text.
- **FR-4 (Wake Screen Briefly on OTP):**
  - When `otpMatch != null` and `config.showOtpOnLockScreen` is `true`:
    - Check `PowerManager.isInteractive`.
    - Only if the screen is currently **off** (`!powerManager.isInteractive`), acquire a timed `WakeLock` (`@Suppress("DEPRECATION") PowerManager.SCREEN_DIM_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP or PowerManager.ON_AFTER_RELEASE`, tag `"smskeeper:otp_wakeup"`) for **8,000 ms** (`acquire(8_000L)`), wrapped in `runCatching` so no device-specific power exception can ever crash notification posting.
    - Do **not** wake the screen for non-OTP SMS or when `showOtpOnLockScreen` is `false`.
- **FR-5 (Toggle Off Behavior):**
  - When `config.showOtpOnLockScreen` is `false`:
    - Route OTP SMS through the normal `sms_keeper_messages` channel.
    - Do **not** set `VISIBILITY_PUBLIC` (use `NotificationCompat.VISIBILITY_PRIVATE`).
    - Do **not** wake the screen.
    - Keep `Copy <code>` action when unlocked/normal visibility rules apply.
- **FR-6 (Safety Note on Android 15+ System Redaction):**
  - Add no new risky permissions (`SYSTEM_ALERT_WINDOW` / `USE_FULL_SCREEN_INTENT` not needed).
  - Note: Android 15+ may apply OS-level sensitive-notification redaction on lock screens unless the user allows sensitive notifications in Android system settings; our `VISIBILITY_PUBLIC` channel and notification are the standard, sanctioned mechanism.

### Non-Functional Requirements
- Works on `minSdk = 26` through `targetSdk = 36`.
- Uses existing `WAKE_LOCK` permission already in `AndroidManifest.xml`.
- Zero Room DB changes.
- Minimal, scoped changes following existing Compose/Material 3 and `Config` conventions.
- Thread-safe and exception-safe WakeLock handling (timed `acquire(timeoutMs)` with `runCatching`, no leaked indefinite WakeLocks).

### Out of Scope / Non-Goals
- Full-screen Activity overlay over the keyguard.
- Auto-unlocking the device.
- Changing notification behavior for non-OTP SMS or reminders.

## 2. Solution

### Chosen Approach
1. **Preference & Constant:** Add `SHOW_OTP_ON_LOCK_SCREEN = "show_otp_on_lock_screen"` and `OTP_NOTIFICATION_CHANNEL_ID = "sms_keeper_otp"` in [Constants.kt](file:///C:/Users/freedom/Documents/github/Messages/app/src/main/kotlin/org/fossify/messages/helpers/Constants.kt), and `var showOtpOnLockScreen: Boolean` (default `true`) in [Config.kt](file:///C:/Users/freedom/Documents/github/Messages/app/src/main/kotlin/org/fossify/messages/helpers/Config.kt).
2. **NotificationHelper.kt:**
   - Add `private const val OTP_WAKE_LOCK_TIMEOUT_MS = 8_000L`.
   - In `showMessageNotification(...)`:
     - Compute `val showOtpPublicly = otpMatch != null && context.config.showOtpOnLockScreen`.
     - If `!hasCustomNotifications`, choose `OTP_NOTIFICATION_CHANNEL_ID` (with `lockscreenVisibility = Notification.VISIBILITY_PUBLIC`) when `showOtpPublicly`, otherwise `NOTIFICATION_CHANNEL_ID`.
     - Set `setVisibility(NotificationCompat.VISIBILITY_PUBLIC)` when `showOtpPublicly`, and `setVisibility(NotificationCompat.VISIBILITY_PRIVATE)` for OTP notifications when `showOtpOnLockScreen` is `false`.
     - When `showOtpPublicly` and `lockScreenVisibilitySetting != LOCK_SCREEN_SENDER_MESSAGE`, still provide a clean OTP `MessagingStyle`/`BigTextStyle` content showing the sender and highlighted OTP body so the user sees the OTP on the lock screen as intended.
     - When `showOtpPublicly`, call `wakeScreenForOtp()` which checks `!powerManager.isInteractive` and acquires a timed `8_000L` ms WakeLock safely inside `runCatching`.
     - Set `setPublicVersion(...)` on the builder when `showOtpPublicly` so SystemUI has an explicit public lock-screen representation containing the sender + OTP code.
3. **SettingsActivity.kt:**
   - Add `private var showOtpOnLockScreenState = mutableStateOf(true)` initialized from `config.showOtpOnLockScreen`.
   - Add a **Notifications** `SettingsCard` near the top of `SettingsScreen` containing a `SettingsSwitchItem` for `"Show OTP on lock screen"`.

## 3. Design

### Affected Files & Symbols
| File | Change | Summary |
| :--- | :--- | :--- |
| [Constants.kt](file:///C:/Users/freedom/Documents/github/Messages/app/src/main/kotlin/org/fossify/messages/helpers/Constants.kt) | Modify | Add `OTP_NOTIFICATION_CHANNEL_ID` and `SHOW_OTP_ON_LOCK_SCREEN`. |
| [Config.kt](file:///C:/Users/freedom/Documents/github/Messages/app/src/main/kotlin/org/fossify/messages/helpers/Config.kt) | Modify | Add `var showOtpOnLockScreen: Boolean` defaulting to `true`. |
| [NotificationHelper.kt](file:///C:/Users/freedom/Documents/github/Messages/app/src/main/kotlin/org/fossify/messages/helpers/NotificationHelper.kt) | Modify | Route public OTPs to `sms_keeper_otp` channel with `VISIBILITY_PUBLIC`, set notification visibility & `publicVersion`, keep `Copy <code>`, and call timed `wakeScreenForOtp()` when screen is off. |
| [SettingsActivity.kt](file:///C:/Users/freedom/Documents/github/Messages/app/src/main/kotlin/org/fossify/messages/activities/SettingsActivity.kt) | Modify | Add **Notifications** card with `"Show OTP on lock screen"` toggle. |

### Edge Cases
- **Screen already ON:** `!powerManager.isInteractive` is `false` → no WakeLock acquired.
- **Screen OFF, OTP arrives, setting ON:** `wakeScreenForOtp()` acquires timed `8_000L` ms WakeLock → screen turns on and shows the public OTP notification with the OTP code highlighted.
- **Screen OFF, OTP arrives, setting OFF:** No WakeLock acquired; notification uses `sms_keeper_messages` with `VISIBILITY_PRIVATE`.
- **Screen OFF, non-OTP SMS arrives, setting ON:** No WakeLock acquired; normal channel & visibility unchanged.
- **Rapid consecutive OTPs:** Each `wakeLock.acquire(8_000L)` is self-releasing with no leak (or we reuse a fresh timed WakeLock safely per call).
- **Custom thread notification channel:** If the user explicitly configured a custom channel for a thread, preserve `threadId.toString()` as the channel ID while still respecting `setVisibility(...)` and `wakeScreenForOtp()`.
- **SettingsActivity rotation / dark mode:** `showOtpOnLockScreenState` is reloaded from `config` in `onCreate` and renders with Material 3 `SettingsSwitchItem`.

## 4. Implementation Plan

- [ ] **Step 1:** Add `OTP_NOTIFICATION_CHANNEL_ID` and `SHOW_OTP_ON_LOCK_SCREEN` to [Constants.kt](file:///C:/Users/freedom/Documents/github/Messages/app/src/main/kotlin/org/fossify/messages/helpers/Constants.kt).
- [ ] **Step 2:** Add `showOtpOnLockScreen` (default `true`) to [Config.kt](file:///C:/Users/freedom/Documents/github/Messages/app/src/main/kotlin/org/fossify/messages/helpers/Config.kt).
- [ ] **Step 3:** Update [NotificationHelper.kt](file:///C:/Users/freedom/Documents/github/Messages/app/src/main/kotlin/org/fossify/messages/helpers/NotificationHelper.kt) to support the `sms_keeper_otp` public channel, `VISIBILITY_PUBLIC` / `VISIBILITY_PRIVATE`, `publicVersion`, and timed 8s `wakeScreenForOtp()`.
- [ ] **Step 4:** Add the **Notifications** section and `"Show OTP on lock screen"` switch in [SettingsActivity.kt](file:///C:/Users/freedom/Documents/github/Messages/app/src/main/kotlin/org/fossify/messages/activities/SettingsActivity.kt).
- [ ] **Step 5:** Run `:app:testFossDebugUnitTest`, `:app:assembleFossDebug`, and `studio_analyze_file` on all 4 modified files; review full `git --no-pager diff`.
- [ ] **Step 6:** Live-test on `emulator-5554`:
  - Verify `"Show OTP on lock screen"` appears in **Settings** (ON by default), toggle it OFF and back ON, and check dark mode.
  - Lock/turn off emulator screen (`adb shell input keyevent KEYCODE_SLEEP`), send an OTP SMS, verify screen wakes up and `dumpsys notification` shows channel `sms_keeper_otp` with `vis=PUBLIC` and `Copy <code>`.
  - Toggle setting OFF, lock/sleep screen, send an OTP SMS, verify screen stays OFF and notification uses `sms_keeper_messages` with `vis=PRIVATE`.
  - Check `logcat` for zero crashes/errors.
- [ ] **Step 7:** Update [mychanges.md](file:///C:/Users/freedom/Documents/github/Messages/mychanges.md) `### dec 27 - v1.15` entry with a concise bullet, commit, and push to `origin/fix/robust-reminder-detection`.

## 5. Test Plan

### Automated Checks
- `.\gradlew.bat :app:testFossDebugUnitTest`
- `.\gradlew.bat :app:assembleFossDebug`
- `studio_analyze_file` on `Constants.kt`, `Config.kt`, `NotificationHelper.kt`, `SettingsActivity.kt`

### Live Emulator Scenarios
1. Settings screen shows **Notifications → Show OTP on lock screen** ON by default; renders cleanly in light and dark mode.
2. Setting ON + screen sleeping + OTP SMS → screen wakes up, notification on `sms_keeper_otp` with `vis=PUBLIC` and OTP visible.
3. Setting OFF + screen sleeping + OTP SMS → screen remains off, notification on `sms_keeper_messages` with `vis=PRIVATE`.
4. Non-OTP SMS while screen sleeping → screen remains off.
5. `logcat` clean with zero crashes or WakeLock exceptions.

## 6. Validation Plan

- [ ] All unit tests pass and `:app:assembleFossDebug` builds cleanly.
- [ ] `studio_analyze_file` reports zero new errors or unused imports.
- [ ] Full `git --no-pager diff` reviewed.
- [ ] Live emulator checks completed for both ON and OFF states, screen-off wakeup, and Settings UI (light + dark mode).
- [ ] `mychanges.md` updated and commit pushed to `origin/fix/robust-reminder-detection`.
