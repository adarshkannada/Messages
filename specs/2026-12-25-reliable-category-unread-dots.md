# Spec: Reliable Category Unread Dots

- **Status:** Draft (Pending User Approval)
- **Date:** 2026-12-25
- **Branch:** `fix/reliable-category-unread-dots`

## 1. Requirement

### Problem Statement
The unread indicator dot shown on category tabs (`Personal`, `Financial`, `Others`, and `Reminders`) is unreliable and can remain visible even after all messages in that category have been read.

### Functional Requirements
- [ ] FR-1: When a thread is marked read (`ConversationsDao.markRead`), both `read` and `unread_count` must be updated (`read = 1, unread_count = 0`).
- [ ] FR-2: During Telephony sync (`Context.getConversations`), a conversation with `0` unread inbox SMS/MMS messages must be treated as read (`read = true, unreadCount = 0`), even if `Threads.READ` is still `0`.
- [ ] FR-3: All category tab unread dots (`Personal`, `Financial`, `Others`, `Reminders`), the `Unread` filter chip, and conversation row unread indicators (badge count and timestamp highlight) in `MainActivity` must use a single consistent unread predicate: `!conversation.read && conversation.unreadCount > 0`.
- [ ] FR-4: The unread dot for a category tab must clear immediately when all conversations in that category are read, and reappear when a genuinely unread message arrives.

### Non-Functional Requirements
- Light and dark theme support preserved (no visual/color changes to `Badge` or row styling).
- Thread safety and lifecycle guards (`!isFinishing && !isDestroyed`) preserved.
- Minimal, scoped changes consistent with the existing Compose / Material 3 and Room architecture.

### Out of Scope / Non-Goals
- Changing the visual appearance/size/position of `CategoryTabIcon` or `Badge`.
- Modifying legacy unused XML layouts (`BaseConversationsAdapter.kt`, `item_message.xml`, `ThreadAdapter.kt`).
- Adding new `src/test` or `src/androidTest` frameworks to `:app`.
- Changing `isPersonal()` / `isFinancial()` category classification rules.

## 2. Solution

### Proposed Approach
Fix the bug at both the data layer and the UI predicate layer so stale state cannot leak into unread dots:

1. **Reset `unread_count` on mark-read in Room** — Update `ConversationsDao.markRead(threadId)` SQL from `UPDATE conversations SET read = 1 WHERE thread_id = :threadId` to `UPDATE conversations SET read = 1, unread_count = 0 WHERE thread_id = :threadId`.
2. **Normalize `read` against actual unread inbox count during sync** — In `Context.getConversations()`, compute:
   ```kotlin
   val providerRead = cursor.getIntValue(Threads.READ) == 1
   val unreadCount = if (!providerRead) unreadMap[id] ?: 0 else 0
   val read = providerRead || unreadCount == 0
   ```
   This prevents a stale Telephony `Threads.READ = 0` flag (with zero unread inbox SMS/MMS messages) from keeping a conversation marked unread.
3. **Unify the unread predicate in `MainActivity`** — Add a helper:
   ```kotlin
   private fun isConversationUnread(conversation: Conversation): Boolean =
       !conversation.read && conversation.unreadCount > 0
   ```
   Use it consistently across:
   - `ConversationFilter.UNREAD`
   - `hasUnreadPersonal`
   - `hasUnreadFinancial`
   - `hasUnreadOthers`
   - `hasUnreadReminders`
   - `ConversationListItem` (timestamp color and unread count badge)

### Alternatives Considered
- **Only reset `unread_count = 0` in `markRead()`** — Rejected because it still leaves the category dot stuck ON if the Telephony provider returns `Threads.READ = 0` with `0` unread inbox messages, or if an existing Room row already has `read = true` and stale `unread_count > 0`.
- **Check `unreadCount > 0` only in UI (ignoring `read`)** — Rejected because existing cached Room rows created before this fix can have `read = true` and stale `unread_count > 0` until the next full sync; checking `!read && unreadCount > 0` avoids flashing stale dots on cold start.

### Static Analysis Findings
- **Files inspected:**
  - `app/src/main/kotlin/org/fossify/messages/interfaces/ConversationsDao.kt` (`markRead`, `markUnread`)
  - `app/src/main/kotlin/org/fossify/messages/extensions/Context.kt` (`getUnreadCountsByThread`, `getConversations`, `markThreadMessagesRead`, `markThreadMessagesUnread`, `insertOrUpdateConversation`)
  - `app/src/main/kotlin/org/fossify/messages/activities/MainActivity.kt` (`getCachedConversations`, `getNewConversations`, `refreshConversations`, `MainScreen`, `CategoryTabIcon`, `ConversationListItem`)
  - `app/src/main/kotlin/org/fossify/messages/activities/ThreadActivity.kt` (`onCreate`/`loadMessages`, `onPause`, `markThreadMessagesRead`, `conversationsDB.markRead`)
  - `app/src/main/kotlin/org/fossify/messages/models/Conversation.kt` (`areContentsTheSame`)
- **Reusable helpers/components:** `getUnreadCountsByThread()`, `markThreadMessagesRead()`, `CategoryTabIcon()`.
- **Risks & gaps:**
  - `markThreadMessagesRead()` is called from `ThreadActivity`, `MarkAsReadReceiver`, `CopyOtpReceiver`, `DirectReplyReceiver`, and `ConversationsAdapter`. Fixing `ConversationsDao.markRead()` fixes all of these call sites in one place.
  - Because `Conversation.areContentsTheSame()` already checks both `old.read == new.read` and `old.unreadCount == new.unreadCount`, normalizing `read` in `getConversations()` will automatically trigger `insertOrUpdateConversation(conv)` to heal any stale Room rows on the next sync.

## 3. Design

### Affected Files & Symbols
| File | Change | Summary |
| :--- | :--- | :--- |
| `app/src/main/kotlin/org/fossify/messages/interfaces/ConversationsDao.kt` | Modify | Update `markRead(threadId)` query to set `read = 1, unread_count = 0`. |
| `app/src/main/kotlin/org/fossify/messages/extensions/Context.kt` | Modify | In `getConversations()`, derive `read = providerRead || unreadCount == 0` so threads with no unread inbox messages are not persisted as unread. |
| `app/src/main/kotlin/org/fossify/messages/activities/MainActivity.kt` | Modify | Add `isConversationUnread(conversation)` helper and use it for `ConversationFilter.UNREAD`, `hasUnreadPersonal`, `hasUnreadFinancial`, `hasUnreadOthers`, `hasUnreadReminders`, and `ConversationListItem` badge/timestamp styling. |
| `mychanges.md` | Modify | Add top entry `### dec 25 - v1.12` summarizing the fix. |

### Data & State Design
- No Room schema migration required (`read` and `unread_count` columns already exist in `conversations`).
- `conversationsStateList` and `remindersStateList` remain the single source of truth in `MainActivity`.
- `derivedStateOf` blocks in `MainScreen()` automatically recompute when `conversationsStateList` or `remindersStateList` updates.

### UI / UX Design
- Unchanged visual design: Material 3 `Badge(containerColor = MaterialTheme.colorScheme.primary)` on `CategoryTabIcon`, primary-colored timestamp, and circular unread count badge in `ConversationListItem`.
- Both light and dark themes remain unchanged and consistent with `MaterialTheme.colorScheme`.

### Edge Cases & Error Handling
- **Thread opened and read in `ThreadActivity`**: `markThreadMessagesRead()` updates Telephony SMS/MMS + Room `read = 1, unread_count = 0`; `ThreadActivity.onPause()` posts `Events.RefreshConversations()`, and `MainActivity` refreshes from Room (now already clean!) and then syncs with Telephony.
- **Marked read from notification (`MarkAsReadReceiver`, `CopyOtpReceiver`, `DirectReplyReceiver`)**: Calls `markThreadMessagesRead()` + `conversationsDB.markRead()`, which now clears `unread_count = 0` immediately even if `MainActivity` is not running.
- **Stale `Threads.READ = 0` in Telephony with 0 unread inbox messages**: `getConversations()` normalizes `read = true` and `unreadCount = 0`, healing the Room row on sync.
- **Pre-existing stale Room row (`read = true, unread_count > 0` or `read = false, unread_count = 0`)**: `isConversationUnread()` immediately returns `false`, preventing false-positive dots before sync completes.
- **Reminders tab**: Uses the same `isConversationUnread()` helper against `reminderThreadIds` so reminder dots stay accurate.
- **Empty conversation / reminders list**: `any { ... }` returns `false`, dot is hidden.

## 4. Implementation Plan

1. [ ] Fetch `origin` and check out new branch `fix/reliable-category-unread-dots` from latest `origin/main`.
2. [ ] Update `markRead(threadId: Long)` in `app/src/main/kotlin/org/fossify/messages/interfaces/ConversationsDao.kt` to set `read = 1, unread_count = 0`.
3. [ ] Update `getConversations()` in `app/src/main/kotlin/org/fossify/messages/extensions/Context.kt` to normalize `read = providerRead || unreadCount == 0`.
4. [ ] Add `isConversationUnread(conversation: Conversation): Boolean` in `app/src/main/kotlin/org/fossify/messages/activities/MainActivity.kt` and replace all inline `(!it.read || it.unreadCount > 0)` and `conversation.unreadCount > 0` checks in `MainScreen()` and `ConversationListItem()`.
5. [ ] Build and run static checks (`:app:assembleFossDebug`, `:app:detekt`, `:app:lintFossDebug`).
6. [ ] Review full `git diff` for thread safety, lifecycle guards, Compose state correctness, and minimal scope.
7. [ ] Install and live-test on the connected emulator/device (all scenarios in Test Plan + `logcat` check).
8. [ ] Update `mychanges.md` at the top with heading `### dec 25 - v1.12` and short bullets.
9. [ ] Commit cleanly, push to `origin`, and open a PR (or provide the PR link).

## 5. Test Plan

### Automated / Build & Static Checks
- `.\gradlew.bat :app:assembleFossDebug`
- `.\gradlew.bat :app:detekt` (check for new issues in modified files)
- `.\gradlew.bat :app:lintFossDebug`

### Manual & Edge-Case Scenarios
| # | Scenario | Expected Result |
| :- | :--- | :--- |
| 1 | Category has unread incoming SMS (Personal / Financial / Others) | Dot appears on that category tab; conversation shows unread count badge and highlighted timestamp; conversation appears under `Unread` filter. |
| 2 | Open the unread conversation in `ThreadActivity` and return to `MainActivity` | Unread count badge clears, timestamp returns to default color, conversation leaves `Unread` filter, and category tab dot clears immediately if no other unread conversations remain in that category. |
| 3 | Category has 2 unread conversations; read 1 and return | Category dot remains ON; reading the 2nd clears the dot. |
| 4 | Receive new SMS while app is in background, mark as read from notification action | Opening app shows no unread dot and no stale unread count badge. |
| 5 | Thread linked to a Reminder has an unread message; open and read it | `Reminders` tab dot clears along with its message category dot. |
| 6 | Force-stop and relaunch app after all messages are read | No false-positive unread dots appear on cold start. |
| 7 | Check light and dark themes | Unread dot, badge, and timestamp colors render cleanly in both themes. |

### Regression Checks
- Search bar and search results still work.
- Switching between `Personal`, `Financial`, `Others`, and `Reminders` tabs preserves filtering.
- `All`, `Unread`, `Favourites`, and `Group` filter chips continue to filter accurately.

## 6. Validation Plan

### Acceptance Criteria
- [ ] AC-1: `ConversationsDao.markRead()` sets both `read = 1` and `unread_count = 0`.
- [ ] AC-2: `Context.getConversations()` sets `read = true` when `unreadMap` has 0 unread inbox messages for a thread.
- [ ] AC-3: `MainActivity` uses `isConversationUnread()` consistently for all 4 category tab dots, `Unread` filter, and `ConversationListItem`.
- [ ] AC-4: Category unread dots reliably clear when all messages in a category are read (verified live on emulator/device).
- [ ] AC-5: No crashes or new errors in `logcat`.

### Live Device / Emulator Verification
- Deploy to connected emulator/device (e.g., `emulator-5554`).
- Inspect UI state and screenshots before and after reading unread messages across categories.
- Verify both light and dark modes (or confirm no regressions).
- Check `logcat` for crashes, exceptions, or unexpected warnings.

### Delivery Checklist
- [ ] Full `git diff` reviewed.
- [ ] Defects fixed and re-verified.
- [ ] `mychanges.md` updated using heading `### dec 25 - v1.12` and short bullets.
- [ ] Committed cleanly, pushed to `origin`, and PR created (or link provided).
