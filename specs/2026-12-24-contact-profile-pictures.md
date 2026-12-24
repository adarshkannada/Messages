# Spec: Contact Profile Pictures in Compose Avatars

- **Status:** Draft (Pending User Approval)
- **Date:** 2026-12-24
- **Branch:** `feat/contact-profile-pictures`

## 1. Requirement

### Problem Statement
The Compose conversation list (`ConversationListItem`) and search results (`SearchResultItem`) currently always render a colored circle with a fallback icon (`Icons.Default.Person` or `Icons.Default.MailOutline`), even when a contact has a profile photo set in the Android Contacts app.

### Functional Requirements
- [ ] FR-1: In `ConversationListItem`, display the contact's profile picture from the Contacts app when `conversation.photoUri` is non-blank and readable.
- [ ] FR-2: In `SearchResultItem`, display the contact's profile picture when `result.photoUri` is non-blank and readable (falling back to the matching conversation's `photoUri` if a message search result has a blank `senderPhotoUri`).
- [ ] FR-3: When no photo is available, permission is denied, or loading fails, fall back to the existing tonal colored circle with `Icons.Default.Person` (for individual conversations), `Icons.Default.Group` (for group conversations), or `Icons.Default.MailOutline` (for search results).
- [ ] FR-4: When the user returns to `MainActivity` (`onResume()`), if `PERMISSION_READ_CONTACTS` is granted, clear `MessagingCache.namePhoto` and bump a refresh key so updated/removed contact photos appear even when the `content://` URI string is unchanged.

### Non-Functional Requirements
- No new Gradle dependencies — reuse **Glide** (already bundled via `libs.fossify.commons`).
- Off-main-thread bitmap decoding with cancellation on disposal/scroll-out.
- Smooth scrolling (in-memory caching within a session; no repeated I/O on recomposition).
- Light and dark theme support via the existing `AvatarColorPair` fallback palette.
- Lifecycle-safe (`!isFinishing && !isDestroyed` guards where updating UI from background callbacks) and exception-safe (handle `SecurityException`, `FileNotFoundException`, and general Glide exceptions silently without crashing).

### Out of Scope / Non-Goals
- Adding an avatar to `ThreadActivity`'s top app bar.
- Replacing the fallback `Person` icon with letter initials.
- Modifying legacy XML adapters (`BaseConversationsAdapter.kt`, `SearchResultsAdapter.kt`).
- Adding new image-loading libraries (e.g., Coil).

## 2. Solution

### Proposed Approach
Create a small, reusable Compose composable `ContactAvatar` (in `helpers/ContactAvatar.kt`) that:
1. Renders the circular tonal background using the existing `getContactAvatarColor(avatarKey, isDarkTheme)`.
2. Uses `produceState<ImageBitmap?>(initialValue = null, key1 = photoUri, key2 = sizePx, key3 = refreshKey)` to asynchronously load and center-crop the photo via **Glide** on `Dispatchers.IO`, tagged with `ObjectKey(refreshKey)` so intra-session scrolling hits Glide's cache while `onResume()` refreshes stale photos.
3. If `imageBitmap != null`, renders `Image(bitmap, contentDescription = null, contentScale = ContentScale.Crop)` clipped to `CircleShape`.
4. Otherwise renders the fallback vector icon (`Icons.Default.Group` when `isGroup == true`, `fallbackIcon` otherwise) tinted with `avatarColor.content`.

In `MainActivity`:
- Add `private val avatarRefreshKey = mutableIntStateOf(0)`.
- In `onResume()`, when `hasPermission(PERMISSION_READ_CONTACTS)` is true, evict `MessagingCache.namePhoto`, increment `avatarRefreshKey`, and refresh conversations if already loaded (and re-run search if open, which `onResume()` already does).
- Replace the duplicated `Box { Icon(...) }` blocks in `ConversationListItem` and `SearchResultItem` with `ContactAvatar(...)`.

### Alternatives Considered
- **Adding Coil (`coil-compose`):** Rejected — adds a new dependency when Glide is already transitively available and used across `Context.kt` and legacy adapters.
- **Direct `ContentResolver.openInputStream` + `BitmapFactory`:** Rejected — requires manually re-implementing downsampling, EXIF rotation handling, and LRU caching that Glide already provides.

### Static Analysis Findings
- **Files inspected:**
  - `app/build.gradle.kts` — confirms Glide is bundled via `libs.fossify.commons` (used directly in `extensions/Context.kt:1110`).
  - `app/src/main/kotlin/org/fossify/messages/activities/MainActivity.kt` — `ConversationListItem` (L1321–1342), `SearchResultItem` (L1489–1506), `onResume()` (L110–120), `showSearchResults()` (L345–390).
  - `app/src/main/kotlin/org/fossify/messages/extensions/Context.kt` — `getNameAndPhotoFromPhoneNumber()` (L784–812) caches `NamePhoto` in `MessagingCache.namePhoto` and queries `PhoneLookup.PHOTO_URI`.
  - `app/src/main/kotlin/org/fossify/messages/helpers/Color.kt` — `getContactAvatarColor()` and `AvatarColorPair`.
- **Reusable helpers/components:**
  - `getContactAvatarColor()` / `AvatarColorPair` in `helpers/Color.kt`.
  - `MessagingCache.namePhoto` in `helpers/MessagingCache.kt`.
  - Glide (`com.bumptech.glide.Glide`, `RequestOptions`, `ObjectKey`, `DiskCacheStrategy`).
- **Risks & gaps identified:**
  - Android reuses the same `content://com.android.contacts/contacts/{id}/photo` URI string after a contact photo update — solved via Glide `ObjectKey(refreshKey)`.
  - Group conversations should display `Icons.Default.Group` instead of `Icons.Default.Person` when no photo is set.
  - Message search results (`messageId != -1L`) may have an empty `senderPhotoUri` even when the conversation has a `photoUri` — solved by looking up `allLoadedConversations.firstOrNull { it.threadId == result.threadId }?.photoUri` as a fallback.
  - Removing a photo in Contacts leaves a stale URI in Room until `getNewConversations()` runs — solved by refreshing conversations on `onResume()` when `READ_CONTACTS` is granted.

## 3. Design

### Affected Files & Symbols
| File | Change | Summary |
| :--- | :--- | :--- |
| `app/src/main/kotlin/org/fossify/messages/helpers/ContactAvatar.kt` | Add | Reusable `ContactAvatar` composable using Glide + `produceState` with tonal fallback icon. |
| `app/src/main/kotlin/org/fossify/messages/activities/MainActivity.kt` | Modify | Add `avatarRefreshKey`, refresh `MessagingCache.namePhoto` & conversations on `onResume()`, replace avatar `Box` in `ConversationListItem` and `SearchResultItem` with `ContactAvatar`. |
| `mychanges.md` | Modify | Bump version (`v1.10` → `v1.11`) with short bullet summary after implementation. |

### Data & State Design
- `avatarRefreshKey`: `private val avatarRefreshKey = mutableIntStateOf(0)` in `MainActivity`.
- `ContactAvatar` signature:
  ```kotlin
  @Composable
  fun ContactAvatar(
      photoUri: String,
      avatarKey: String,
      size: Dp = 52.dp,
      iconSize: Dp = 32.dp,
      isGroup: Boolean = false,
      refreshKey: Int = 0,
      fallbackIcon: ImageVector = Icons.Default.Person,
      modifier: Modifier = Modifier,
  )
  ```
- Glide loader runs in `withContext(Dispatchers.IO)`:
  - Skips loading immediately when `photoUri.isBlank()`.
  - Uses `Glide.with(context).asBitmap().load(photoUri).apply(RequestOptions().centerCrop().diskCacheStrategy(DiskCacheStrategy.AUTOMATIC).signature(ObjectKey(refreshKey))).submit(sizePx, sizePx)`.
  - Calls `Glide.with(context).clear(futureTarget)` in `finally` / cancellation to avoid leaking requests on rapid scrolling.
  - Converts decoded `Bitmap` to `ImageBitmap` via `.asImageBitmap()`.

### UI / UX Design
- **Shape:** `CircleShape` (`52.dp` in `ConversationListItem`, `48.dp` in `SearchResultItem`).
- **With photo:** Full-bleed circular cropped contact photo (`ContentScale.Crop`).
- **Without photo:** Existing `avatarColor.background` circle with `Icons.Default.Group` (if `isGroup`) or `fallbackIcon` tinted with `avatarColor.content`.
- **Light & dark themes:** Automatically follows `isSystemInDarkTheme()` via `getContactAvatarColor`.
- **Accessibility:** `contentDescription = null` (decorative; contact name is adjacent in the row).

### Edge Cases & Error Handling
- **Blank/empty `photoUri`:** Skips Glide call, immediately displays tonal fallback icon (no flicker).
- **Deleted or revoked photo URI (`SecurityException` / `FileNotFoundException` / `ExecutionException`):** Caught inside `produceState`, returns `null`, shows tonal fallback icon.
- **`READ_CONTACTS` not granted:** Does not crash or spam queries; shows fallback icons gracefully.
- **Activity finishing/destroyed during async load:** Uses `context.applicationContext` with Glide (or cancels cleanly via coroutine cancellation when composable leaves composition) so no destroyed-Activity Glide crashes occur.
- **Group conversations:** Show `Icons.Default.Group` inside the colored circle when `photoUri` is blank.
- **Search results:** If `result.photoUri` is blank, fall back to the matching `conversation.photoUri` for the same `threadId`.

## 4. Implementation Plan

1. [ ] Create branch `feat/contact-profile-pictures` from latest `origin/main` (note: clarify whether to stack on `feat/contact-avatar-colors` or merge it first, since this builds on `getContactAvatarColor()`).
2. [ ] Add `app/src/main/kotlin/org/fossify/messages/helpers/ContactAvatar.kt` with `ContactAvatar` composable and Glide async loader.
3. [ ] Update `MainActivity.kt`:
   - Add `avatarRefreshKey = mutableIntStateOf(0)`.
   - In `onResume()`, if `hasPermission(PERMISSION_READ_CONTACTS)`: evict `MessagingCache.namePhoto`, increment `avatarRefreshKey.intValue`, and refresh conversations if `allLoadedConversations.isNotEmpty()`.
   - Update `ConversationListItem` to use `ContactAvatar(photoUri = conversation.photoUri, avatarKey = ..., isGroup = conversation.isGroupConversation, refreshKey = avatarRefreshKey.intValue)`.
   - Update `SearchResultItem` to resolve `effectivePhotoUri = result.photoUri.ifBlank { ... }` and use `ContactAvatar(..., size = 48.dp, iconSize = 24.dp, fallbackIcon = Icons.Default.MailOutline, refreshKey = avatarRefreshKey.intValue)`.
4. [ ] Build (`.\gradlew.bat :app:assembleFossDebug`) and verify compilation and `:app:detekt` (no new issues in added/edited lines).
5. [ ] Review `git diff` for thread safety, lifecycle safety, cancellation, and code cleanliness.
6. [ ] Live-test on `emulator-5554` (light & dark themes, contact with photo, contact without photo, updated/removed photo on resume, group thread, search results, `logcat`).
7. [ ] Fix any defects uncovered and re-verify.
8. [ ] Update `mychanges.md` (`v1.10` → `v1.11`, short bullet list).
9. [ ] Commit, push, and create PR (or provide PR creation link).

## 5. Test Plan

### Automated / Build & Static Checks
- `.\gradlew.bat :app:assembleFossDebug`
- `.\gradlew.bat :app:detekt` (confirm zero new issues introduced in `ContactAvatar.kt` and touched lines of `MainActivity.kt`)
- `.\gradlew.bat :app:lintFossDebug`

### Manual & Edge-Case Scenarios
| # | Scenario | Expected Result |
| :- | :--- | :--- |
| 1 | Contact with a profile photo in Contacts app | Circular cropped photo appears in conversation list and search results. |
| 2 | Contact without a profile photo | Tonal colored circle with `Icons.Default.Person` (or `Icons.Default.MailOutline` in search). |
| 3 | Unknown phone number | Tonal colored circle with `Icons.Default.Person`. |
| 4 | Group conversation | Tonal colored circle with `Icons.Default.Group` (unless a photo URI exists). |
| 5 | Change contact's photo in Contacts app, return to app | Updated photo appears after `onResume()` without needing to restart the app. |
| 6 | Remove contact's photo in Contacts app, return to app | Reverts to tonal colored circle fallback icon after `onResume()`. |
| 7 | Dark mode & light mode | Photos render identically with clean circular crop; fallback icons keep crisp tonal contrast. |
| 8 | Search results for a contact with a photo | Matching circular photo appears in search results row. |
| 9 | Rapid scrolling through conversation list | No flickering, crashes, or Glide "destroyed activity" errors. |

### Regression Checks
- Conversation click, long-click selection highlight, unread badge, pinned star, search bar open/close/back handling, and category tab switching continue working unchanged.

## 6. Validation Plan

### Acceptance Criteria
- [ ] AC-1: Saved contacts with photos show their Contacts app profile picture in both the conversation list and search results.
- [ ] AC-2: Contacts without photos, unknown numbers, and group threads fall back cleanly to tonal colored circles with the appropriate icon (`Person`, `Group`, or `MailOutline`).
- [ ] AC-3: Changing or removing a contact photo in the Contacts app updates on returning to `MainActivity`.
- [ ] AC-4: No new dependencies added; Glide request leaks and exceptions are safely handled.

### Live Device / Emulator Verification
- Deploy `fossDebug` APK to `emulator-5554`.
- Add/attach a photo to a test contact in Contacts app and confirm it renders in `MainActivity` (both light and dark mode) and in search results.
- Change/remove the photo in Contacts app, switch back to `sms keeper`, and confirm the avatar updates cleanly.
- Capture screenshots and verify `logcat` is free of crashes or Glide/SecurityException stack traces.

### Delivery Checklist
- [ ] Full `git diff` reviewed.
- [ ] Any defects fixed and re-verified.
- [ ] `mychanges.md` updated to `v1.11`.
- [ ] Changes committed cleanly, pushed to `origin`, and PR created (or link provided).
