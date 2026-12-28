# Spec: Swipe Navigation Between Category Tabs

- **Status:** Approved & Implemented
- **Date:** 2026-12-28
- **Branch:** `feat/swipe-category-navigation`

## 1. Requirement

### Problem Statement
Users can currently switch between the four main category tabs (`Personal`, `Financial`, `Others`, and `Reminders`) only by tapping items in the bottom `NavigationBar`. Users expect to swipe left and right across the message/reminder area to navigate smoothly between categories.

### Functional Requirements
- [ ] FR-1: Users can swipe left and right across the main content area to navigate between `Personal`, `Financial`, `Others`, and `Reminders` using an interactive `HorizontalPager` (pages follow the finger during drag and snap cleanly on release).
- [ ] FR-2: Tapping a category tab in the bottom `NavigationBar` smoothly animates the `HorizontalPager` to that tab, keeping the selected tab indicator, bold label, unread dot, and FAB in sync.
- [ ] FR-3: Navigation stops at the edges (`Personal` on the left, `Reminders` on the right) with no wrap-around.
- [ ] FR-4: Preserve the existing filter reset rule: when leaving `Personal`, if `currentFilter` is `FAVOURITES` or `GROUP`, reset it to `ALL`. Preserve each tab's `LazyColumn` scroll position when switching between tabs.
- [ ] FR-5: Disable horizontal paging while in multi-select mode (`selectedThreadIds.isNotEmpty()`) or while the initial conversation list is loading (`isProgressLoading.value`).
- [ ] FR-6: The 5th bottom navigation item (`Menu`) remains a modal bottom sheet trigger and is excluded from the pager.

### Non-Functional Requirements
- Light and dark theme support consistent with existing Material 3 surfaces and colors.
- Thread safety and lifecycle guards (`!isFinishing && !isDestroyed`) preserved on all background loads (including Reminders).
- State restoration across configuration changes (rotation, dark-mode toggle) via `rememberPagerState`.
- Minimal, scoped changes confined to `MainActivity.kt` (no database, manifest, or dependency changes).

### Out of Scope / Non-Goals
- Adding horizontal swipe-to-dismiss/archive actions on individual conversation or reminder rows.
- Wrapping around from `Reminders` back to `Personal` or vice versa.
- Independent per-tab filter chip states (user selected keeping the current filter reset rule).
- Changing category classification rules (`isPersonal`, `isFinancial`).

## 2. Solution

### Proposed Approach
Replace the direct `when (currentTab)` content switch inside `MainScreen()` in [MainActivity.kt](file:///C:/Users/freedom/Documents/github/Messages/app/src/main/kotlin/org/fossify/messages/activities/MainActivity.kt) with Jetpack Compose's `androidx.compose.foundation.pager.HorizontalPager` driven by `rememberPagerState`:

1. Make `pagerState` the single source of truth for the active tab (`initialPage = Tab.PERSONAL.ordinal`, `pageCount = { Tab.entries.size }`). Derive `currentTab` from `pagerState.currentPage`.
2. Render each page based on `val pageTab = Tab.entries[page]` so peeking adjacent pages during a drag always display their own conversations or reminders rather than duplicating the current tab's content.
3. Place `CategoryFilterRow` inside each non-`REMINDERS` page so the chip row slides naturally with its category and disappears cleanly when swiping into `Reminders`.
4. Maintain a `LazyListState` per `Tab` so scroll position is preserved across all four tabs even when pages are recycled offscreen.
5. Guard mid-swipe filter rendering: when computing the conversation list for `pageTab != Tab.PERSONAL`, treat `FAVOURITES` / `GROUP` as `ALL` so the peeking `Financial` or `Others` page never flashes empty before `LaunchedEffect(currentTab)` resets `currentFilter`.
6. Use `userScrollEnabled = selectedThreadIds.isEmpty() && !isProgressLoading.value` to prevent accidental tab switching during multi-select or initial load.
7. Wire bottom `NavigationBarItem` clicks to `coroutineScope.launch { pagerState.animateScrollToPage(tab.ordinal) }` (skipping when already on that tab).

### Alternatives Considered
- **Option A — Custom `pointerInput` / `detectHorizontalDragGestures`:** Rejected because it provides no interactive drag preview of the adjacent tab and is more error-prone around vertical scrolling inside `LazyColumn` and horizontal scrolling inside `CategoryFilterRow`.
- **Option B — Wrapping pager (`Int.MAX_VALUE` virtual pages):** Rejected per user preference to stop at `Personal` and `Reminders`.

### Static Analysis Findings
- **Files inspected:**
  - `app/src/main/kotlin/org/fossify/messages/activities/MainActivity.kt` (imports L1–65, `Tab` / `ConversationFilter` enums L70–115, `MainScreen` L580–980, `CategoryFilterRow` L1330–1370).
  - `ARCHITECTURE.md` (Compose BOM `2026.05.01`, single `:app` module, `MainActivity.kt` is Compose M3).
- **Reusable helpers/components:**
  - `isPersonal(conversation)`, `isFinancial(conversation)`, `isConversationUnread(conversation)`
  - `CategoryFilterRow`, `ConversationListItem`, `ReminderCard`, `CategoryTabIcon`
  - `androidx.compose.foundation.pager.HorizontalPager` and `rememberPagerState` (included in Compose Foundation, no new Gradle dependency needed).
- **Risks & gaps:**
  - Current code only resets `currentFilter` inside `FINANCIAL` and `OTHERS` `NavigationBarItem` `onClick` lambdas — swiping would bypass that unless moved into a `LaunchedEffect(currentTab)`.
  - `CategoryFilterRow` is a horizontal `LazyRow`; inside `HorizontalPager`, Compose's nested scroll arbitration lets the user scroll the chip row horizontally without hijacking the pager until the row reaches its edge.
  - Default `HorizontalPager` does not guarantee retaining `LazyColumn` scroll state for pages more than 1 step away without hoisting `LazyListState` per tab.
  - No existing horizontal swipe gestures exist on `ConversationListItem` or `ReminderCard`, so there is no row-level gesture conflict.

## 3. Design

### Affected Files & Symbols
| File | Change | Summary |
| :--- | :--- | :--- |
| `app/src/main/kotlin/org/fossify/messages/activities/MainActivity.kt` | Modify | Add `pager` imports; replace `currentTab` `rememberSaveable` with `rememberPagerState`; centralize filter reset in `LaunchedEffect(currentTab)`; hoist per-tab `LazyListState`; render per-page content inside `HorizontalPager`; animate bottom bar clicks. |
| `mychanges.md` | Modify | Add concise changelog entry after implementation & live testing (`### dec 28 - v1.14`). |

### Data & State Design
- `val coroutineScope = rememberCoroutineScope()`
- `val pagerState = rememberPagerState(initialPage = Tab.PERSONAL.ordinal, pageCount = { Tab.entries.size })`
- `val currentTab by remember { derivedStateOf { Tab.entries[pagerState.currentPage] } }`
- `val tabListStates = remember { Tab.entries.associateWith { LazyListState() } }` (wait: `rememberLazyListState()` inside a `Tab.entries.associateWith` loop keeps each state saveable across config changes).
- `val effectiveFilter = if (pageTab == Tab.PERSONAL) currentFilter else if (currentFilter == ConversationFilter.FAVOURITES || currentFilter == ConversationFilter.GROUP) ConversationFilter.ALL else currentFilter`
- `LaunchedEffect(currentTab)`: if `currentTab != Tab.PERSONAL && (currentFilter == ConversationFilter.FAVOURITES || currentFilter == ConversationFilter.GROUP)` then `currentFilter = ConversationFilter.ALL`.
- `LaunchedEffect(currentTab, remindersRefreshTrigger.intValue)`: unchanged DB load for reminders (with existing `!isFinishing && !isDestroyed` guard).
- Bottom nav helper lambda inside `MainScreen()`:
  ```kotlin
  val navigateToTab: (Tab) -> Unit = { tab ->
      if (pagerState.currentPage != tab.ordinal) {
          coroutineScope.launch {
              pagerState.animateScrollToPage(tab.ordinal)
          }
      }
  }
  ```

### UI / UX Design
- **Order of pages:** `0: Personal` ↔ `1: Financial` ↔ `2: Others` ↔ `3: Reminders` (matches bottom `NavigationBar` order left-to-right).
- **Filter chips:** Rendered at the top of pages `0`, `1`, and `2` only (omitted on page `3: Reminders`).
- **Loading state:** When `isProgressLoading.value` is `true`, render the existing centered `CircularProgressIndicator` instead of blank paged content (and disable swiping).
- **Empty states:** Each page retains its existing empty state (`No conversations found` + `Start conversation` button, or `No reminders yet` placeholder on `Reminders`).
- **Bottom bar & FAB:** Stay fixed outside the pager; active tab highlight updates with `currentTab`, and FAB switches between `New Conversation` and `Add Reminder`.
- **Light & dark themes / Accessibility:** Reuses all existing theme colors, icons, labels, and `contentDescription`s. No new hardcoded colors.

### Edge Cases & Error Handling
- **Dragging from `Personal` with `Favourites` or `Groups` active:** Peeking `Financial` page uses `effectiveFilter = ALL` so it never flashes an empty list mid-drag; `currentFilter` resets to `ALL` once `currentTab` settles on `Financial`.
- **Dragging past edges:** Swiping right on `Personal` or left on `Reminders` stops at the boundary with no wrap-around or crash.
- **Multi-select active:** `userScrollEnabled = false` prevents accidental tab switches while selecting conversations to delete/archive.
- **Initial loading:** `userScrollEnabled = false` while `isProgressLoading.value` is `true`.
- **Reminders empty / populated:** `Reminders` page reads `remindersStateList` and preserves all existing card click, toggle-completed, and delete actions.
- **Configuration change (rotation / dark mode):** `rememberPagerState` restores the active tab automatically; `LazyListState` instances restore scroll positions.
- **Horizontal scroll on `CategoryFilterRow`:** Nested inside each conversation page so swiping the chip row scrolls chips first rather than unexpectedly jumping tabs.

## 4. Implementation Plan

Ordered checklist for execution after approval:
1. [ ] Fetch `origin` and create branch `feat/swipe-category-navigation` from `origin/main`.
2. [ ] In [MainActivity.kt](file:///C:/Users/freedom/Documents/github/Messages/app/src/main/kotlin/org/fossify/messages/activities/MainActivity.kt), add imports for `androidx.compose.foundation.lazy.LazyListState`, `androidx.compose.foundation.lazy.rememberLazyListState`, `androidx.compose.foundation.pager.HorizontalPager`, `androidx.compose.foundation.pager.rememberPagerState`, and `kotlinx.coroutines.launch` (if not already imported).
3. [ ] Replace `var currentTab by rememberSaveable { ... }` with `pagerState`, `currentTab` derived state, `coroutineScope`, and per-tab `tabListStates`.
4. [ ] Add `LaunchedEffect(currentTab)` to centralize the `FAVOURITES`/`GROUP` filter reset rule when leaving `Personal`.
5. [ ] Update the four `NavigationBarItem` `onClick` handlers to animate the pager via `navigateToTab`.
6. [ ] Replace the `Scaffold` content area with `HorizontalPager(state = pagerState, userScrollEnabled = selectedThreadIds.isEmpty() && !isProgressLoading.value, modifier = Modifier.fillMaxSize())` rendering each tab's `CategoryFilterRow` (for non-`REMINDERS`), empty state, or `LazyColumn` with its hoisted `LazyListState` (and `Reminders` list/empty state on page `3`). Keep `isProgressLoading` overlay clean.
7. [ ] Compile and run unit tests (`.\gradlew.bat :app:assembleFossDebug` and `.\gradlew.bat :app:testFossDebugUnitTest`).
8. [ ] Run `studio_analyze_file` on `MainActivity.kt` and review the full `git --no-pager diff` line by line.
9. [ ] **Independent code review & defect resolution:** Conduct an independent reviewer pass over the full diff (e.g., via a separate review subagent or fresh critical audit) specifically looking for regressions, defects, edge cases (mid-drag filter state, nested scroll conflicts, multi-select lock, config changes, stale state keys, unused imports, lifecycle guards), and UX issues. Fix every identified issue, then rebuild and re-run unit tests.
10. [ ] Install and live-test on the connected emulator/device (light & dark mode, rotation, edge cases, multi-select, `logcat`), and re-verify after any fix.
11. [ ] Update `mychanges.md` at the top with `### dec 28 - v1.14` and short bullet(s).
12. [ ] Commit cleanly, push to `origin`, and open a PR (or provide the PR link).

## 5. Test Plan

### Automated / Build & Static Checks
- `.\gradlew.bat :app:assembleFossDebug`
- `.\gradlew.bat :app:testFossDebugUnitTest`
- `studio_analyze_file` on `app/src/main/kotlin/org/fossify/messages/activities/MainActivity.kt`

### Manual & Edge-Case Scenarios
| # | Scenario | Expected Result |
| :- | :--- | :--- |
| 1 | Swipe left sequentially: `Personal` → `Financial` → `Others` → `Reminders` | Pages slide smoothly with finger drag; bottom bar highlight, bold label, and FAB update for each tab. |
| 2 | Swipe right sequentially: `Reminders` → `Others` → `Financial` → `Personal` | Pages slide smoothly back; filter chips reappear cleanly on conversation tabs. |
| 3 | Edge boundary: swipe right on `Personal`, swipe left on `Reminders` | Stops cleanly at first/last tab with no wrap-around or crash. |
| 4 | Tap bottom bar tabs (adjacent and non-adjacent, e.g., `Personal` → `Reminders`) | Smoothly animates pager to tapped tab; `Menu` opens modal bottom sheet without changing tab. |
| 5 | Select `Favourites` or `Groups` on `Personal`, then swipe left to `Financial` | `Financial` peeking page shows all financial conversations (not empty); filter resets to `All` after settling. |
| 6 | Scroll down in `Personal`, swipe to `Financial` and back to `Personal` | `Personal` preserves its previous scroll position. |
| 7 | Long-press a conversation to enter multi-select mode, attempt horizontal swipe | Pager does not swipe; selection remains intact. |
| 8 | Rotate device or toggle dark mode while on `Financial` / `Reminders` | Same tab remains selected; light/dark colors render cleanly with no visual glitches. |
| 9 | Tap a conversation or reminder, toggle reminder complete, delete reminder | Existing behaviors work identically with no regressions. |

### Regression Checks
- Search bar open/close & BackHandler behavior.
- Unread dots on all four category tabs.
- FAB (`New Conversation` on conversation tabs, `Add Reminder` on `Reminders`).
- Multi-select delete/archive actions.

## 6. Validation Plan

### Acceptance Criteria
- [ ] AC-1: Users can interactively swipe left and right between `Personal`, `Financial`, `Others`, and `Reminders`.
- [ ] AC-2: Bottom `NavigationBar` tabs stay synchronized with swipe navigation and animate the pager when tapped.
- [ ] AC-3: Pager stops at `Personal` and `Reminders` edges (no wrap-around).
- [ ] AC-4: Filter reset rule (`Favourites`/`Groups` → `All` when leaving `Personal`) and per-tab scroll positions work cleanly.
- [ ] AC-5: Swiping is disabled during multi-select mode and initial loading.
- [ ] AC-6: Build, unit tests, static analysis, and live device/emulator verification pass with zero new errors or crashes in `logcat`.

### Live Device / Emulator Verification
- Deploy `fossDebug` APK to connected emulator/device (e.g., `emulator-5554`).
- Exercise Scenarios 1–9 from the Test Plan using real swipe/tap inputs.
- Verify UI state and screenshots in both light and dark modes and after rotation.
- Inspect `logcat` for crashes, exceptions, or unexpected warnings.

### Delivery Checklist
- [ ] Full `git --no-pager diff` reviewed line by line.
- [ ] Independent code review completed; all identified regressions and defects fixed and re-tested.
- [ ] `studio_analyze_file` clean on modified files.
- [ ] Defects fixed and re-verified (unit + live tests).
- [ ] `mychanges.md` updated using heading `### dec 28 - v1.14` and short bullets.
- [ ] Committed cleanly on `feat/swipe-category-navigation`, pushed to `origin`, and PR created (or link provided).
