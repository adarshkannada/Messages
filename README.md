# sms keeper

A clean, offline Android SMS app that keeps your inbox organized.

> Not on Google Play or F-Droid yet — install from GitHub Releases or build locally.

## Features

- **Smart Categories** — Sorts messages into **Personal**, **Financial**, **Others**, and **Reminders**, with unread dots on each tab and quick filters (**All**, **Unread**, **Favourites**, **Groups**).
- **OTP Notifications** — Highlights one-time passwords in incoming notifications with a one-tap **Copy** button that keeps the code private and marks the thread read.
- **SMS Reminders** — Automatically detects or lets you manually create reminders linked to your messages.

## Design & UI

- **Jetpack Compose & Material 3** with a clean, WhatsApp-inspired layout.
- **Light & Dark themes**.
- **Adaptive launcher icon** with monochrome support for Material You and third-party icon packs.

## Privacy

100% offline — no internet permission, no ads, no tracking.

## Build

```powershell
# Debug APK
.\gradlew.bat :app:assembleFossDebug

# Install on device/emulator
.\gradlew.bat :app:installFossDebug

# Signed release APK
.\scripts\build-signed-apk.ps1
```

## Release Tagging

```powershell
# Create an annotated tag
git tag -a v1.13 -m "comment"

# Push the tag to origin
git push origin v1.13
```

## Changelog

See [mychanges.md](mychanges.md).

## Credits

Forked from [Fossify Messages](https://github.com/FossifyOrg/Messages).
