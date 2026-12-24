# Privacy Policy — ChopChop Search

**Effective Date:** December 24, 2026

ChopChop Search is built around a strict on-device privacy model. Your queries, installed apps, contacts, files, and motion sensor readings never leave your device.

## 1. Zero Network Access

- **No `INTERNET` Permission:** ChopChop Search does not declare `android.permission.INTERNET` or `ACCESS_NETWORK_STATE` in `AndroidManifest.xml`. It is technically incapable of making network requests.
- **No Analytics, Telemetry, or Ads:** The app contains zero third-party analytics SDKs, crash reporters, trackers, or advertising libraries.

## 2. On-Device Data & Indexing

All search indexing and ranking run strictly in local memory and local Android `DataStore` Preferences:

- **Installed Apps:** Discovered locally via Android `LauncherApps` and scoped `<queries>` intents (without `QUERY_ALL_PACKAGES`).
- **System Settings:** Resolved locally against standard Android `Settings` actions and exported settings activities, cached in app-private storage.
- **Contacts (Optional):** Indexed locally in memory only when `READ_CONTACTS` is granted. Tapping Call or SMS hands off to your default dialer or messaging app via standard Android intents.
- **Files (Optional):** Indexed locally via `MediaStore` or `MANAGE_EXTERNAL_STORAGE` (when granted). Tapping an `.apk` file hands off locally to Android's `PackageInstaller` via `REQUEST_INSTALL_PACKAGES` (or falls back to your Downloads / file manager).
- **Usage & Preferences:** App, setting, and contact usage counts (capped at 100 entries each), hidden apps, and gesture settings are stored locally via Jetpack DataStore. You can reset usage history anytime in **Settings > Clear History** or hide individual apps.
- **Backups Disabled:** `android:allowBackup="false"` prevents automatic cloud backup of local app preferences and caches.

## 3. Motion Sensors & User-Initiated Exports

- **Motion Sensors:** Accelerometer and gyroscope streams are processed transiently in memory to detect Double Chop or Double Wrist Twist gestures while the screen is unlocked. Sensor data is never logged or saved unless you manually start a recording in **Developer Lab**.
- **User-Initiated Local Export:** CSV sensor traces and local diagnostic logs are written to app-private cache/files only on demand and shared solely when you explicitly invoke the Android share sheet.

## 4. Contact & Source Code

ChopChop Search is free and open-source software (`GPL-3.0-or-later`). You can audit the full source code and reproducible build configuration in this repository.
