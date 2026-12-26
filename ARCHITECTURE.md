# Architecture Overview

Quick reference for humans and agents so you do not have to scan the entire repository for every change.

> Keep this file concise and grounded in the actual codebase. Update it only when adding, removing, or moving major components, packages, or build steps.

## App Identity & Build Config

- **Launcher name:** `sms keeper` (via `resValue("string", "app_launcher_name", "sms keeper")` in `app/build.gradle.kts` and `strings.xml`).
- **Application ID / Namespace:** `APP_ID=com.smskeeper` (`gradle.properties`), debug suffix `.debug`; Kotlin namespace `org.fossify.messages` (`app/build.gradle.kts`).
- **Version:** `VERSION_NAME=1.13`, `VERSION_CODE=1` (`gradle.properties`).
- **Single Gradle module:** `:app` (`settings.gradle.kts`).
- **Product flavors** (`flavorDimensions = ["variants"]`): `core`, `foss`, `gplay`.
- **SDK & toolchain** (`gradle/libs.versions.toml` & `app/build.gradle.kts`):
  - `minSdk = 26`, `compileSdk = 36`, `targetSdk = 36`
  - Java / Kotlin JVM target: `21` (`jvmToolchain(21)`)
  - Kotlin `2.3.21`, AGP `9.0.1`, KSP `2.3.7`, Room `2.8.4`, Compose BOM `2026.05.01`, Detekt `1.23.8` (with `compose-detekt`).
- **Enabled build features:** `viewBinding`, `buildConfig`, `resValues`, `compose`.
- **Static analysis configs:** `detekt.yml`, `app/detekt-baseline.xml`, `lint.xml`, `app/lint-baseline.xml`.
- **Signed APK helper script:** `scripts/build-signed-apk.ps1` (release signing reads `keystore.properties` or `SIGNING_*` env vars).

## Build & Test Commands

See also `how-to-build.md` for setting `JAVA_HOME` to Android Studio's `jbr`.

```powershell
# Compile Kotlin (fast check)
.\gradlew.bat :app:compileFossDebugKotlin

# Build debug APK
.\gradlew.bat :app:assembleFossDebug

# Run JVM unit tests
.\gradlew.bat :app:testFossDebugUnitTest
```

- **Unit tests:** `app/src/test/kotlin/org/fossify/messages/helpers/` (`OtpHelperTest.kt`, `ReminderHelperTest.kt`).
- **Instrumented tests:** None (`app/src/androidTest/` does not exist).

## Directory Layout

```text
.
├── app/
│   ├── build.gradle.kts
│   ├── schemas/org.fossify.messages.databases.MessagesDatabase/11.json
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── kotlin/org/fossify/messages/
│       │   └── res/
│       ├── foss/res/
│       ├── gplay/res/
│       ├── debug/res/
│       └── test/kotlin/org/fossify/messages/helpers/
├── gradle/libs.versions.toml
├── scripts/build-signed-apk.ps1
├── specs/                    # Spec-driven change documents
├── AGENTS.md                 # Mandatory agent workflow & rules
├── mychanges.md              # Feature/bug-fix changelog
└── ARCHITECTURE.md           # This file
```

## UI Layer: Compose vs. XML Views

Verified from `setContent` vs `setContentView(binding.root)` calls in `activities/`:

- **Jetpack Compose (Material 3):**
  - `MainActivity.kt` (1859 lines)
  - `ThreadActivity.kt` (1595 lines)
  - `SettingsActivity.kt` (506 lines)
- **ViewBinding / XML Views:**
  - `ArchivedConversationsActivity.kt`
  - `ConversationDetailsActivity.kt`
  - `ManageBlockedKeywordsActivity.kt`
  - `NewConversationActivity.kt`
  - `RecycleBinConversationsActivity.kt`
  - `VCardViewerActivity.kt`
- **Launch / Base Activities:**
  - `SplashActivity.kt` (`BaseSplashActivity` -> starts `MainActivity` and finishes)
  - `SimpleActivity.kt` (`BaseSimpleActivity` with app icon IDs, launcher name, and repo name)
- **Legacy XML still in repo (unused by Compose `ThreadActivity`):**
  - `adapters/ThreadAdapter.kt`, `res/layout/item_message.xml` (also note `res/layout/activity_main.xml`, `res/layout/activity_thread.xml`, and `res/layout/activity_settings.xml` remain on disk alongside the Compose activities).

## Kotlin Package Map (`app/src/main/kotlin/org/fossify/messages/`)

| Package | Purpose | Key Files |
|---|---|---|
| *(root)* | Application subclass | `App.kt` (registers `ContactsContract` `ContentObserver` to evict `MessagingCache`, reschedules scheduled messages on startup; `isAppLockFeatureAvailable = true`) |
| `activities/` | Screens | Compose: `MainActivity.kt`, `ThreadActivity.kt`, `SettingsActivity.kt`; Views: `NewConversationActivity.kt`, `ConversationDetailsActivity.kt`, `ArchivedConversationsActivity.kt`, `RecycleBinConversationsActivity.kt`, `ManageBlockedKeywordsActivity.kt`, `VCardViewerActivity.kt`; Base/Splash: `SimpleActivity.kt`, `SplashActivity.kt` |
| `helpers/` | Business logic, config, Compose theme | `ReminderHelper.kt`, `OtpHelper.kt`, `NotificationHelper.kt`, `ContactAvatar.kt`, `Config.kt`, `Constants.kt`, `Converters.kt`, `MessagesReader.kt`, `MessagesWriter.kt`, `MessagesImporter.kt`, `MessagingCache.kt`, `ShortcutHelper.kt`, `AttachmentUtils.kt`, `AttachmentPreviews.kt`, `ImageCompressor.kt`, `VCardParser.kt`, `SmsIntentParser.kt`, `BlockedKeywordsExporter.kt`, `BlockedKeywordsImporter.kt`, `ReceiverUtils.kt`, `Theme.kt`, `Color.kt`, `Typography.kt` |
| `databases/` | Room DB | `MessagesDatabase.kt` (version `11`, DB file `conversations.db`, migrations `1->2` through `10->11`, `fallbackToDestructiveMigration()`) |
| `interfaces/` | Room DAOs | `ConversationsDao.kt`, `MessagesDao.kt`, `DraftsDao.kt`, `RemindersDao.kt`, `AttachmentsDao.kt`, `MessageAttachmentsDao.kt` |
| `models/` | Entities, DTOs, backups | `Conversation.kt`, `Message.kt`, `Draft.kt`, `Reminder.kt`, `Attachment.kt`, `MessageAttachment.kt`, `RecycleBinMessage.kt`, `ArchivedConversation.kt`, `ConversationWithSnippetOverride.kt`, `ThreadItems.kt`, `SearchResult.kt`, `NamePhoto.kt`, `SIMCard.kt`, `VCard.kt`, `Events.kt`, `AttachmentSelection.kt`, `MmsAddress.kt`, `MmsPart.kt`, `SmsBackup.kt`, `MmsBackup.kt`, `MessagesBackup.kt`, `ExportedMessage.kt`, `BackupType.kt`, `ImportResult.kt` |
| `messaging/` | Outgoing SMS/MMS & scheduling | `Messaging.kt`, `SmsSender.kt`, `SmsManager.kt`, `SmsException.kt`, `MessagingUtils.kt`, `ScheduledMessage.kt` |
| `receivers/` | Broadcast receivers | `SmsReceiver.kt`, `MmsReceiver.kt` (`MmsReceivedReceiver`), `CopyOtpReceiver.kt`, `MarkAsReadReceiver.kt`, `DirectReplyReceiver.kt`, `DeleteSmsReceiver.kt`, `ScheduledMessageReceiver.kt`, `RescheduleAlarmsReceiver.kt`, `SendStatusReceiver.kt` (base), `MmsSentReceiver.kt`, `SmsStatusSentReceiver.kt`, `SmsStatusDeliveredReceiver.kt` |
| `services/` | Background service | `HeadlessSmsSendService.kt` |
| `adapters/` | RecyclerView adapters (View-based screens & legacy) | `ConversationsAdapter.kt`, `BaseConversationsAdapter.kt`, `ArchivedConversationsAdapter.kt`, `RecycleBinConversationsAdapter.kt`, `SearchResultsAdapter.kt`, `ContactsAdapter.kt`, `AutoCompleteTextViewAdapter.kt`, `AttachmentsAdapter.kt`, `VCardViewerAdapter.kt`, `ThreadAdapter.kt` |
| `dialogs/` | Dialog helpers & keyword adapter | `AddBlockedKeywordDialog.kt`, `DeleteConfirmationDialog.kt`, `ExportBlockedKeywordsDialog.kt`, `ExportMessagesDialog.kt`, `ImportMessagesDialog.kt`, `InvalidNumberDialog.kt`, `ManageBlockedKeywordsAdapter.kt`, `MessageDetailsDialog.kt`, `RenameConversationDialog.kt`, `ScheduleMessageDialog.kt`, `SelectTextDialog.kt` |
| `extensions/` | Kotlin extensions | `Context.kt` (1369 lines — read targeted ranges), `Activity.kt`, `Collections.kt`, `Cursor.kt`, `Bitmap.kt`, `Math.kt`, `RecyclerView.kt`, `SimpleContact.kt`, `String.kt`, `Temporal.kt`, `View.kt`, `gson/` |

## Room Database (`MessagesDatabase.kt`, v11)

- **Entities:** `Conversation`, `Attachment`, `MessageAttachment`, `Message`, `RecycleBinMessage`, `Draft`, `Reminder`.
- **Schema exports:** KSP writes schemas to `app/schemas/` (currently `11.json`). Update migrations and check `app/schemas/` when changing any entity or bumping the DB version.
- **Note:** `MessagesDatabase.getInstance()` configures `.fallbackToDestructiveMigration()` in addition to explicit migrations `1->11`.

## Where to Look (Quick Index)

- **Reminders:** `helpers/ReminderHelper.kt`, `interfaces/RemindersDao.kt`, `models/Reminder.kt`, `helpers/ReminderHelperTest.kt`
- **OTP detection & copy action:** `helpers/OtpHelper.kt`, `receivers/CopyOtpReceiver.kt`, `helpers/OtpHelperTest.kt`
- **Contact avatars / caching:** `helpers/ContactAvatar.kt`, `helpers/MessagingCache.kt`, `App.kt`
- **Incoming SMS / MMS:** `receivers/SmsReceiver.kt`, `receivers/MmsReceiver.kt`, `helpers/MessagesReader.kt`, `helpers/NotificationHelper.kt`
- **Outgoing SMS / MMS & scheduling:** `messaging/Messaging.kt`, `messaging/SmsSender.kt`, `messaging/ScheduledMessage.kt`, `receivers/ScheduledMessageReceiver.kt`, `receivers/RescheduleAlarmsReceiver.kt`
- **Notifications & quick actions:** `helpers/NotificationHelper.kt`, `receivers/MarkAsReadReceiver.kt`, `receivers/DirectReplyReceiver.kt`, `receivers/DeleteSmsReceiver.kt`, `receivers/CopyOtpReceiver.kt`
- **Compose theme:** `helpers/Theme.kt`, `helpers/Color.kt`, `helpers/Typography.kt`
- **Preferences & constants:** `helpers/Config.kt`, `helpers/Constants.kt`
- **Backup / import / export:** `helpers/MessagesImporter.kt`, `helpers/MessagesWriter.kt`, `dialogs/ExportMessagesDialog.kt`, `dialogs/ImportMessagesDialog.kt`, `helpers/BlockedKeywordsExporter.kt`, `helpers/BlockedKeywordsImporter.kt`

## Large Files (Read Targeted Line Ranges)

- `app/src/main/kotlin/org/fossify/messages/activities/MainActivity.kt` (1859 lines)
- `app/src/main/kotlin/org/fossify/messages/activities/ThreadActivity.kt` (1595 lines)
- `app/src/main/kotlin/org/fossify/messages/extensions/Context.kt` (1369 lines)
- `app/src/main/kotlin/org/fossify/messages/adapters/ThreadAdapter.kt` (667 lines — legacy View adapter)
- `app/src/main/kotlin/org/fossify/messages/helpers/ReminderHelper.kt` (508 lines)
- `app/src/main/kotlin/org/fossify/messages/activities/SettingsActivity.kt` (506 lines)
