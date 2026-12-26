# Spec: Robust Automatic Reminders & Redesigned Reminder Cards

- **Status:** Implemented & Verified
- **Date:** 2026-12-26
- **Branch:** `feat/robust-reminders`

## 1. Requirement

### Problem Statement
The app's automatic reminder creation (`ReminderHelper.kt`) only catches a narrow set of travel/movie formats and one overly simplistic bill regex (`bill.*due.*(\d{1,2}[-/]\d{1,2}[-/]\d{2,4})`). Real-world credit card payment reminders, internet/broadband bills, mobile postpaid/recharge expiry reminders, and utility bills (electricity, gas, water, DTH, insurance) are frequently missed or saved with a generic `"Bill Payment Due"` title and a midnight (`00:00`) timestamp.

In addition, the Reminder UI in `MainActivity.kt` is a plain single-line `Row` with no card styling, category indicator, due-status badge, completion toggle, delete action, or source SMS context, and clicking a reminder does **not** jump to or highlight the originating SMS in `ThreadActivity.kt`.

### Functional Requirements
- [ ] FR-1: Automatically create reminders for **new incoming SMS** across all four categories:
  - Credit card bills & bank payments (due date, minimum due, statement due, last date to pay, auto-debit notices, EMI/loan due dates)
  - Internet / broadband / WiFi bills & mobile postpaid bills / prepaid plan expiry
  - Electricity, gas, water, DTH & insurance premium bills
  - Existing travel (KSRTC m-Ticket, KSRTC direct PNR, IRCTC train) & movie ticket parsers (kept and hardened)
- [ ] FR-2: Parse common real-world date formats strictly (`isLenient = false`):
  - Numeric: `dd-MM-yyyy`, `dd/MM/yyyy`, `dd.MM.yyyy`, `dd-MM-yy`, `dd/MM/yy`, `dd.MM.yy`, `yyyy-MM-dd`
  - Text month: `dd MMM yyyy`, `dd-MMM-yyyy`, `dd MMM yy`, `dd MMMM yyyy`, `dd MMM`, `dd MMMM`, `MMM dd, yyyy`, `MMM dd yyyy`, `MMM dd` (including ordinal suffixes like `5th Jan 2027`, `1st Feb`)
  - Reject invalid calendar dates (e.g., `32/13/2026`).
  - Handle missing-year rollover (if more than 30 days in the past, assume next year).
- [ ] FR-3: Set a sensible default reminder time of **9:00 AM** local time when the SMS contains a due date without a specific time. Preserve explicit times when present (e.g., bus/train departure or movie showtime).
- [ ] FR-4: Generate informative titles including bill/event category, provider/bank name (from SMS body or sender address), optional last 4 digits of card/account, and optional amount (e.g., `HDFC Credit Card (XX1234) - Rs. 5,432`, `Airtel Broadband Bill - Rs. 999`, `Electricity Bill Due`).
- [ ] FR-5: Deduplicate auto-generated reminders by `sms_id` so the same SMS never creates duplicate reminder entries.
- [ ] FR-6: Refresh the Reminders list in `MainActivity` when new SMS arrive (`Events.RefreshConversations` / `onResume`) while the activity is active.
- [ ] FR-7: Redesign each Reminder item in `MainActivity.kt` as a polished Material 3 card (`ElevatedCard` / `OutlinedCard`) displaying:
  - Category icon & tonal badge (Credit Card, Internet/Mobile, Utility, Travel, Movie, Custom)
  - Descriptive title & formatted due date/time (`dd MMM yyyy, h:mm a`)
  - Due-status chip (`Overdue`, `Today`, `Tomorrow`, `Upcoming`, or `Completed`)
  - Source SMS indicator (sender name/title + `"View SMS"` link when `smsThreadId` is set)
  - `"Auto"` pill for auto-generated reminders
  - Mark-as-done / undo toggle button (using existing `isCompleted` column)
  - Delete button with clean removal from Room DB
- [ ] FR-8: Clicking a reminder card (or its `"View SMS"` link) opens `ThreadActivity` with `THREAD_ID`, `THREAD_TITLE`, and `SEARCHED_MESSAGE_ID` (when `smsId` is available). `ThreadActivity` scrolls to and briefly highlights the linked source SMS bubble.

### Non-Functional Requirements
- Light and dark Material 3 theme support with high-contrast tonal colors.
- Thread safety: Room DB reads/writes on `ensureBackgroundThread`, UI updates on `runOnUiThread` guarded with `!isFinishing && !isDestroyed`.
- No database schema version bump required — reuse all existing `reminders` columns (`id`, `title`, `due_date`, `sms_id`, `sms_thread_id`, `is_auto_generated`, `creation_date`, `is_completed`).
- Minimal, scoped changes consistent with existing Compose / Material 3 architecture.

### Out of Scope / Non-Goals
- Scanning historical/existing inbox SMS (only new incoming SMS from now on).
- Scheduling `AlarmManager` / WorkManager push notifications at reminder due time.
- Editing existing reminders inline (only create, mark complete/incomplete, delete, and view source SMS).

## 2. Solution

### Proposed Approach
1. **Harden `ReminderHelper.kt`** into a structured, multi-category parser:
   - Keep and tighten existing KSRTC, IRCTC, and Movie regexes (strict `SimpleDateFormat`, `isLenient = false`).
   - Add bill/payment detection with **intent gating** (must contain a bill/payment/due keyword) to prevent false positives on promotional or transaction-completed SMS (e.g., `"Thank you for your payment"`, `"Bill paid"` are excluded unless another due date is explicitly stated).
   - Extract provider/sender name from a curated brand map (Indian banks, telecoms, ISPs, utilities) with cleaned sender-ID fallback (stripping DLT prefixes/suffixes like `AD-HDFCBK-S` → `HDFCBK`).
   - Extract optional amount (`Rs. X`, `INR X`, `₹X`) and card/account suffix (`XX1234`, `ending 1234`).
   - Parse dates with a unified, strict multi-format parser that strips ordinals (`st`, `nd`, `rd`, `th`), sets `09:00:00.000` when no time is present, and rolls missing years forward when needed.
   - Check `getReminderBySmsId(smsId)` before inserting to prevent duplicates.
   - Pass `senderAddress = address` and `senderName = senderName` from `SmsReceiver.kt`.
2. **Extend `RemindersDao.kt`** with `updateCompleted(id: Long, isCompleted: Boolean)` so cards can toggle completion without rewriting the whole row.
3. **Redesign `ReminderListItem` → `ReminderCard` in `MainActivity.kt`**:
   - Infer category icon and accent from the reminder title (no schema migration needed).
   - Show relative due status (`Overdue`, `Today`, `Tomorrow`, `Upcoming`, `Completed`), formatted date/time, optional `"Auto"` badge, source thread/sender chip with `"View SMS"` affordance, completion toggle, and delete icon button.
   - Sort active reminders by `dueDate ASC` and show completed reminders visually dimmed below active ones (or sorted cleanly with `isCompleted ASC, dueDate ASC`).
   - Reload reminders whenever `Events.RefreshConversations` fires or `onResume` runs so newly arrived auto-reminders appear immediately without tab switching.
   - Pass `SEARCHED_MESSAGE_ID = reminder.smsId` when launching `ThreadActivity`.
4. **Add target-message scroll & highlight to `ThreadActivity.kt`**:
   - Read `SEARCHED_MESSAGE_ID` from `intent` in `onCreate`.
   - After `threadItemsList` is populated, find the matching `Message` index and call `scrollState.animateScrollToItem(index)`.
   - Temporarily highlight the matched `ChatBubble` with a primary-colored border and subtle tint for ~2.5 seconds, then fade it out.
   - If the target message is older than the currently loaded page (`MESSAGES_LIMIT`), fetch/include it via `messagesDB.getThreadMessages(threadId)` fallback so the link always resolves when the message still exists.

### Alternatives Considered
- **Option A: Adding a `category` and `amount` column to Room `reminders` table.** Rejected for now to avoid an unnecessary DB migration (`version = 11 -> 12`) when title/sender metadata and category inference already satisfy all requirements cleanly.
- **Option B: ML/LLM-based SMS parsing.** Rejected — overkill, slower, requires extra permissions/models, and deterministic regex + intent gating is fast, offline, predictable, and matches `OtpHelper.kt` conventions.

### Static Analysis Findings
- **Files inspected:**
  - `app/src/main/kotlin/org/fossify/messages/helpers/ReminderHelper.kt` (154 lines)
  - `app/src/main/kotlin/org/fossify/messages/models/Reminder.kt` (17 lines)
  - `app/src/main/kotlin/org/fossify/messages/interfaces/RemindersDao.kt` (22 lines)
  - `app/src/main/kotlin/org/fossify/messages/receivers/SmsReceiver.kt` (157 lines)
  - `app/src/main/kotlin/org/fossify/messages/databases/MessagesDatabase.kt` (182 lines)
  - `app/src/main/kotlin/org/fossify/messages/activities/MainActivity.kt` (lines 460–560, 615–880, 965–1150, 1225–1265, 1490–1604)
  - `app/src/main/kotlin/org/fossify/messages/activities/ThreadActivity.kt` (lines 100–260, 1130–1310)
- **Reusable helpers/components:**
  - `MessagesDatabase.getInstance(context).RemindersDao()`
  - `Constants.SEARCHED_MESSAGE_ID`, `Constants.THREAD_ID`, `Constants.THREAD_TITLE` (already defined and passed by search results in `MainActivity.kt`)
  - Material 3 components and icons already available in `androidx.compose.material.icons`
  - `OtpHelper.kt` pattern of intent gating + strict filtering
- **Risks & gaps found:**
  - `ReminderHelper.parseDate()` uses lenient `SimpleDateFormat` and defaults missing time to `00:00`.
  - `ReminderHelper.parseAndSaveReminder()` has no duplicate guard (`getReminderBySmsId` exists in `RemindersDao` but is never called).
  - `SmsReceiver` does not pass `address` or `senderName` to `ReminderHelper`.
  - `MainActivity` uses `key = { it.id!! }` which can crash if `id` is ever null, and never refreshes reminders on `Events.RefreshConversations`.
  - `MainActivity` does not pass `SEARCHED_MESSAGE_ID` when clicking a reminder.
  - `ThreadActivity` completely ignores `SEARCHED_MESSAGE_ID` (doesn't scroll or highlight even for search results).
  - `isCompleted` column exists in `Reminder` but is completely unused.

## 3. Design

### Affected Files & Symbols
| File | Change | Summary |
| :--- | :--- | :--- |
| `app/src/main/kotlin/org/fossify/messages/helpers/ReminderHelper.kt` | Modify | Add credit card, internet/broadband, mobile/recharge, and utility bill parsers; intent gating & paid-SMS exclusion; strict multi-format date parser with 9:00 AM default; provider/amount/card extraction; `smsId` dedup. |
| `app/src/main/kotlin/org/fossify/messages/receivers/SmsReceiver.kt` | Modify | Pass `address` and `senderName` into `ReminderHelper.parseAndSaveReminder(...)`. |
| `app/src/main/kotlin/org/fossify/messages/interfaces/RemindersDao.kt` | Modify | Sort active first (`ORDER BY is_completed ASC, due_date ASC`); add `updateCompleted(id: Long, isCompleted: Boolean)`. |
| `app/src/main/kotlin/org/fossify/messages/activities/MainActivity.kt` | Modify | Redesign `ReminderListItem` into `ReminderCard` with category icon, due-status chip, Auto badge, source SMS link/sender, complete toggle, and delete action; refresh reminders on incoming SMS / resume; pass `SEARCHED_MESSAGE_ID` on click; safe `LazyColumn` key. |
| `app/src/main/kotlin/org/fossify/messages/activities/ThreadActivity.kt` | Modify | Read `SEARCHED_MESSAGE_ID`, ensure target message is loaded if older than `MESSAGES_LIMIT`, scroll to it in `LazyColumn`, and briefly highlight its `ChatBubble`. |

### Data & State Design
- No schema changes to `Reminder` (`version` remains `11`).
- `RemindersDao.getAllReminders()` returns `ORDER BY is_completed ASC, due_date ASC`.
- `RemindersDao.updateCompleted(id: Long, isCompleted: Boolean)` updates completion state directly in Room.
- `MainActivity`:
  - Adds a `remindersRefreshTrigger = mutableIntStateOf(0)` incremented on `Events.RefreshConversations` and `onResume` so `LaunchedEffect(currentTab, remindersRefreshTrigger.intValue)` refreshes the list cleanly off the main thread.
  - Safe `LazyColumn` key: `key = { it.id ?: "${it.title}_${it.dueDate}_${it.smsId}" }`.
  - When launching `ThreadActivity` from a reminder: sets `THREAD_ID`, `THREAD_TITLE`, and (if `reminder.smsId != null && reminder.smsId > 0`) `SEARCHED_MESSAGE_ID = reminder.smsId`.
- `ThreadActivity`:
  - `private var targetMessageId: Long = 0L` read from `intent.getLongExtra(SEARCHED_MESSAGE_ID, 0L)`.
  - `private var highlightedMessageId = mutableStateOf<Long?>(null)`.
  - `private var hasScrolledToTarget = false`.
  - Once `threadItemsList` contains `targetMessageId`, scroll via `scrollState.animateScrollToItem(index)`, set `highlightedMessageId.value = targetMessageId`, wait `2500ms`, then clear `highlightedMessageId.value = null`.

### UI / UX Design
- **`ReminderCard`** (Material 3 `ElevatedCard`, `RoundedCornerShape(16.dp)`, `padding(horizontal = 16.dp, vertical = 6.dp)`):
  - **Top row**: Tonal circular category icon (40dp) + Title (`titleMedium`, `FontWeight.SemiBold`, max 2 lines) + Delete icon button (subtle `onSurfaceVariant`).
  - **Middle row**: Formatted date & time (`dd MMM yyyy, h:mm a`) with small calendar/schedule icon + due-status chip:
    - `Completed` → muted `surfaceVariant` / `onSurfaceVariant`
    - `Overdue` → `errorContainer` / `onErrorContainer`
    - `Today` → `tertiaryContainer` / `onTertiaryContainer` (or `primaryContainer` / `onPrimaryContainer`)
    - `Tomorrow` → `secondaryContainer` / `onSecondaryContainer`
    - `Upcoming` → `surfaceVariant` / `onSurfaceVariant`
  - **Bottom row**:
    - Left: Source SMS chip/label (e.g., sender name + `"View SMS"` with chevron/link icon) if `smsThreadId != null`, plus compact `"Auto"` badge if `isAutoGenerated`.
    - Right: Mark-done / Undo toggle (`CheckCircle` / `RadioButtonUnchecked` with clear content description).
  - Completed cards use reduced alpha (`0.72f`) and strikethrough on the title.
  - Both light and dark themes rely exclusively on `MaterialTheme.colorScheme` tokens so contrast stays crisp in both modes.
- **Highlighted `ChatBubble` in `ThreadActivity`**:
  - Animated border (`2.dp`, `MaterialTheme.colorScheme.primary`) and soft container overlay while `highlightedMessageId.value == message.id`, fading smoothly after ~2.5s.
- **Empty state**: Clean centered icon + `"No reminders yet"` + short helper text explaining that bill, ticket, and card reminders are added automatically from new SMS.

### Edge Cases & Error Handling
- **Non-bill / already-paid SMS**: Messages matching `"thank you for your payment"`, `"payment received"`, `"bill paid"`, `"debited successfully"` (without a *future* due-date phrase like `"next due"` / `"due on"`) are skipped so no bogus reminders are created.
- **Invalid or malformed dates**: `SimpleDateFormat.isLenient = false` ensures dates like `32/13/2026` return `null` instead of overflowing.
- **Ambiguous numeric dates**: Prioritize `dd-MM-yyyy` / `dd/MM/yyyy` (standard Indian bank/telecom format); handle `yyyy-MM-dd` separately.
- **Missing year**: For `dd MMM` / `dd MMMM` without a year, use current year unless the resulting date is >30 days in the past, in which case roll to next year.
- **2-digit year**: Parse strictly as `yy` (20xx) via `SimpleDateFormat`.
- **Multiple regex matches in one SMS**: Avoid creating duplicate bill reminders for the same SMS (at most one bill reminder per SMS, deduplicated via `getReminderBySmsId(smsId)`).
- **Deleted or missing source SMS**: If a reminder references a deleted `smsThreadId`, opening the thread still works gracefully without crashing (empty/fallback state); if `smsId` isn't found in the thread, no crash and no scroll jump.
- **Lifecycle safety**: Guard all `runOnUiThread` callbacks with `if (!isFinishing && !isDestroyed)`.

## 4. Implementation Plan

Ordered checklist for execution after approval:
1. [ ] Fetch `origin` and create branch `feat/robust-reminders` from latest `origin/main`.
2. [ ] Update `app/src/main/kotlin/org/fossify/messages/interfaces/RemindersDao.kt` (`ORDER BY is_completed ASC, due_date ASC` and `updateCompleted`).
3. [ ] Refactor and expand `app/src/main/kotlin/org/fossify/messages/helpers/ReminderHelper.kt` with strict multi-format date parsing (9:00 AM default), credit card/internet/mobile/utility bill patterns, paid-SMS exclusion, provider/amount/card title extraction, hardened travel/movie parsers, and `smsId` dedup.
4. [ ] Update `app/src/main/kotlin/org/fossify/messages/receivers/SmsReceiver.kt` to pass `address` and `senderName` to `ReminderHelper.parseAndSaveReminder(...)`.
5. [ ] Redesign `ReminderListItem` → `ReminderCard` in `app/src/main/kotlin/org/fossify/messages/activities/MainActivity.kt` with category icons, due-status chips, `"Auto"` badge, source SMS link, complete/delete actions, safe `LazyColumn` keys, live refresh on `Events.RefreshConversations` / `onResume`, and `SEARCHED_MESSAGE_ID` intent extra.
6. [ ] Update `app/src/main/kotlin/org/fossify/messages/activities/ThreadActivity.kt` to read `SEARCHED_MESSAGE_ID`, ensure the message is loaded, scroll to it, and briefly highlight the bubble.
7. [ ] Build (`.\gradlew.bat :app:assembleFossDebug`) and run static checks (`:app:detekt`, `:app:lintFossDebug`).
8. [ ] Review full `git diff`, fix any issues uncovered.
9. [ ] Live-test on connected emulator (`emulator-5554`): simulate incoming credit card, internet bill, mobile bill, utility bill, paid-SMS (negative test), and travel SMS via `adb emu sms send`; verify Reminders tab UI in light & dark mode, complete toggle, delete action, and tap-to-scroll/highlight in `ThreadActivity`; inspect `logcat`.
10. [ ] Update `mychanges.md` at the top with `### dec 26 - v1.13` and short bullets.
11. [ ] Commit cleanly, push to `origin`, and open a PR (or provide the PR link).

## 5. Test Plan

### Automated / Build & Static Checks
- `.\gradlew.bat :app:assembleFossDebug`
- `.\gradlew.bat :app:detekt`
- `.\gradlew.bat :app:lintFossDebug`

### Manual & Edge-Case Scenarios
| # | Scenario | Expected Result |
| :- | :--- | :--- |
| 1 | Credit card SMS: `"HDFC Bank: Total due for Credit Card XX1234 is Rs. 12,450.00. Min due Rs. 625.00. Pay by 05 Jan 2027 to avoid late fee."` | Auto-creates reminder: title mentions HDFC Credit Card / XX1234 / Rs. 12,450, due `05 Jan 2027, 9:00 AM`. |
| 2 | Internet/broadband SMS: `"Your Airtel Xstream Fiber bill of Rs.999 is due on 10-01-2027. Pay now to enjoy uninterrupted WiFi."` | Auto-creates reminder with Internet icon, Airtel Broadband / Rs.999 title, due `10 Jan 2027, 9:00 AM`. |
| 3 | Mobile postpaid/recharge SMS: `"Dear Customer, your Jio plan expires on 28/12/2026. Recharge Rs.299 to continue services."` | Auto-creates reminder with Mobile icon, Jio / Rs.299 title, due `28 Dec 2026, 9:00 AM`. |
| 4 | Utility SMS: `"Electricity bill of Rs.1,850 for consumer 123456 is due by 15-Jan-2027."` | Auto-creates reminder with Utility icon, Electricity Bill / Rs.1,850 title, due `15 Jan 2027, 9:00 AM`. |
| 5 | Negative test (already paid): `"Thank you for your payment of Rs.5,000 towards your HDFC Credit Card XX1234 on 26 Dec 2026."` | **No** reminder created. |
| 6 | Travel SMS (KSRTC/IRCTC) with explicit time | Auto-creates reminder preserving explicit departure time (not overwritten to 9:00 AM). |
| 7 | Duplicate safety | Re-running parser on same `smsId` does not insert a second reminder. |
| 8 | Mark reminder as done / undo | Card dims with strikethrough and `Completed` chip, moves below active reminders, persists after app restart. |
| 9 | Delete reminder | Card is removed immediately and stays deleted after restart. |
| 10 | Tap reminder / `"View SMS"` | Opens `ThreadActivity` for the source thread, scrolls to the exact source SMS, and briefly highlights the bubble. |
| 11 | Light & dark mode visual check | All cards, chips, badges, icons, and highlighted bubble are crisp and readable in both themes. |

### Regression Checks
- Personal, Financial, and Others tabs and unread indicator dots still behave normally.
- Manual `"Add Reminder"` dialog still creates custom reminders (with or without linked thread).
- Search results opening `ThreadActivity` also benefit from `SEARCHED_MESSAGE_ID` scrolling/highlighting without breaking normal thread opening.

## 6. Validation Plan

### Acceptance Criteria
- [ ] AC-1: Credit card, internet/broadband, mobile/recharge, and utility bill SMS automatically create reminders with accurate due dates and 9:00 AM default time.
- [ ] AC-2: Existing KSRTC, IRCTC, and movie parsers continue to work and preserve explicit times.
- [ ] AC-3: Already-paid/confirmation SMS do not create false-positive reminders.
- [ ] AC-4: Reminder cards show category icon, title, date/time, due-status chip, source sender/`View SMS` link, Auto badge, complete toggle, and delete action in both light and dark modes.
- [ ] AC-5: Tapping a reminder opens the exact source thread, scrolls to the source SMS, and briefly highlights it.
- [ ] AC-6: No crashes or errors in `logcat`, and build/lint/detekt pass without new issues.

### Live Device / Emulator Verification
- Install debug APK on `emulator-5554`.
- Send test SMS messages covering credit card, broadband, mobile, utility, paid confirmation, and travel scenarios.
- Capture and inspect UI state/screenshots of the Reminders tab (light & dark modes), completion/delete states, and `ThreadActivity` highlight state.
- Check `logcat` for exceptions or Compose/Room errors.

### Delivery Checklist
- [ ] Full `git diff` reviewed.
- [ ] Defects fixed and re-verified.
- [ ] `mychanges.md` updated using heading `### dec 26 - v1.13` and short bullets.
- [ ] Committed cleanly, pushed to `origin`, and PR created (or link provided).
