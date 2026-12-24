# ChopChop Search

<p align="center">
  <img src="app_icon.svg" width="108" height="108" alt="ChopChop Search Icon" />
</p>

<p align="center">
  <strong>Instant, keyboard-first Spotlight search for Android triggered by physical motion gestures.</strong><br />
  100% on-device. Zero network permission.
</p>

<p align="center">
  <a href="https://github.com/SrcsticSamy/chopchop-search/actions/workflows/release.yml">
    <img src="https://github.com/SrcsticSamy/chopchop-search/actions/workflows/release.yml/badge.svg" alt="Build and Release" />
  </a>
  <a href="https://github.com/SrcsticSamy/chopchop-search/releases">
    <img src="https://img.shields.io/github/v/release/SrcsticSamy/chopchop-search?label=Release&color=blue" alt="Latest Release" />
  </a>
  <a href="LICENSE">
    <img src="https://img.shields.io/badge/License-GPL--3.0--or--later-blue.svg" alt="License: GPL-3.0-or-later" />
  </a>
  <a href="https://developer.android.com">
    <img src="https://img.shields.io/badge/Platform-Android%2010%2B-3DDC84?logo=android&logoColor=white" alt="Platform" />
  </a>
  <img src="https://img.shields.io/badge/Privacy-100%25%20On--Device%20(Zero%20Network)-success" alt="Privacy Guarantee" />
</p>

---

## Installation (FOSS & Obtainium)

- **GitHub Releases:** Download the signed `chopchop-search-vX.Y.Z.apk` and verify its checksum against `chopchop-search-vX.Y.Z.apk.sha256` from [GitHub Releases](https://github.com/SrcsticSamy/chopchop-search/releases).
- **Obtainium:** Import [`obtainium.json`](obtainium.json) directly into [Obtainium](https://obtainium.imranr.dev/) (or add `https://github.com/SrcsticSamy/chopchop-search` with APK regex `^chopchop-search-v.*\.apk$`) to track signed releases automatically.
- **Fastlane Metadata:** Store listing metadata and graphics live under [`fastlane/metadata/android/en-US/`](fastlane/metadata/android/en-US/).

---

## Features

- **Hands-Free Motion Launch:** Trigger the floating search overlay from anywhere on an unlocked device using physical motion gestures.
- **Unified Local Search:** Search installed apps, system settings, contacts, and local files from a single keyboard-first bar.
- **Fuzzy & Usage-Ranked Matching:** Handles prefixes, acronyms, typos, and multi-word queries, prioritized by recency and usage.
- **100% On-Device Privacy:** Declares zero `INTERNET` permission; all indexing and queries stay strictly on the device.
- **Guided Setup & Persistence:** Built-in permission onboarding and OEM battery-optimization guides keep background detection reliable.

---

## Prerequisites

- **Java Development Kit (JDK):** JDK 17 (OpenJDK 17 or Eclipse Temurin 17).
  ```bash
  export JAVA_HOME="/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home"
  ```
- **Android SDK:** Configured per `compileSdk` / `minSdk` in [`app/build.gradle.kts`](app/build.gradle.kts).
  ```bash
  export ANDROID_HOME="$HOME/Library/Android/sdk"
  export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH"
  ```
- **Local SDK Configuration:** Create `local.properties` in the repository root:
  ```properties
  sdk.dir=/Users/<username>/Library/Android/sdk
  ```
- **Android Studio (Optional):** Current stable release with Compose support.

---

## Build & Test Commands

Build configuration lives in [`app/build.gradle.kts`](app/build.gradle.kts) and [`gradle/libs.versions.toml`](gradle/libs.versions.toml).

| Gradle Command | Target / Output | Description |
| :--- | :--- | :--- |
| `./gradlew assembleDebug` | `app/build/outputs/apk/debug/app-debug.apk` | Compiles the debug APK |
| `./gradlew assembleRelease` | `app/build/outputs/apk/release/app-release-unsigned.apk` | Compiles the R8-minified release APK |
| `./gradlew installDebug` | Connected device or emulator | Builds and installs the debug APK via ADB |
| `./gradlew test` | `app/build/reports/tests/testDebugUnitTest/` | Runs the local JVM unit test suite |
| `./gradlew ktlintCheck` | Console report | Validates Kotlin code style with ktlint |
| `./gradlew ktlintFormat` | In-place source files | Formats Kotlin sources to match ktlint rules |
| `./gradlew clean` | `app/build/` | Deletes build outputs |

---

## Running on a Physical Device

A physical Android device is recommended to test hardware motion sensors.

1. **Enable Developer Options:**
   - Open **Settings** > **About Phone** and tap **Build Number** 7 times.

2. **Enable Debugging:**
   - Open **Settings** > **System** > **Developer Options** and enable **USB Debugging** or **Wireless Debugging**.

3. **Verify Device Connection:**
   ```bash
   adb devices
   ```
   Confirm the device appears with state `device`.

4. **Build and Install Debug APK:**
   ```bash
   ./gradlew installDebug
   ```

5. **Launch MainActivity:**
   Tap the **ChopChop** launcher icon or run:
   ```bash
   adb shell am start -n dev.chopchop.search.debug/dev.chopchop.search.MainActivity
   ```

6. **Grant Permissions:**
   - **Display over other apps (`SYSTEM_ALERT_WINDOW`):** Required to launch the floating search overlay from the background.
   - **Post Notifications (`POST_NOTIFICATIONS`):** Required for the foreground motion service on Android 13+.
   - **Contacts & All Files Access (Optional):** Enables contact and local file search.

---

## Optional: Android Emulator

Hardware motion gestures require a physical phone, but the UI, search filters, and settings screens can run on an emulator:

```bash
# 1. Install emulator tools and a system image matching compileSdk
$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager --install "emulator" "system-images;android-35;google_apis;arm64-v8a"

# 2. Create the AVD instance
$ANDROID_HOME/cmdline-tools/latest/bin/avdmanager create avd \
  --name chopchop_dev \
  --package "system-images;android-35;google_apis;arm64-v8a" \
  --device "pixel_8"

# 3. Start the emulator
$ANDROID_HOME/emulator/emulator -avd chopchop_dev
```

---

## Troubleshooting

- **Device Unauthorized (`adb devices` lists `unauthorized`):**
  - Unlock the phone, accept the debugging prompt, or restart ADB:
    ```bash
    adb kill-server && adb start-server
    ```

- **`JAVA_HOME` Misconfigured:**
  - Point `JAVA_HOME` to a JDK 17 installation:
    ```bash
    export JAVA_HOME="/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home"
    $JAVA_HOME/bin/java -version
    ```

- **Android SDK Location Missing:**
  - Verify `local.properties` in the repository root sets `sdk.dir` and `ANDROID_HOME` is exported.

- **Background Launch Restrictions (Gesture Doesn't Open Search):**
  - Android 10+ blocks background activity starts unless **Display over other apps** (`SYSTEM_ALERT_WINDOW`) is granted to ChopChop Search.

---

## Permission Justification (F-Droid / IzzyOnDroid Review)

ChopChop Search is **100% offline**: it declares **no `INTERNET` permission**, embeds **no analytics or ad SDKs**, and uses scoped `<queries>` intents instead of `QUERY_ALL_PACKAGES`.

| Permission | Scope | Justification |
| :--- | :--- | :--- |
| `SYSTEM_ALERT_WINDOW` | Required | Launches and displays the floating Spotlight search overlay above other apps when a physical motion gesture fires. |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_SPECIAL_USE` | Required | Keeps hardware accelerometer/gyroscope gesture listening active while the device is unlocked (`specialUse` subtype documented in `AndroidManifest.xml`). |
| `POST_NOTIFICATIONS` | Required (Android 13+) | Displays the persistent motion-listener status notification with quick **Search** and **Pause 1h** actions. |
| `VIBRATE` | Optional (system) | Triggers brief haptic feedback when a Double Chop or Double Wrist Twist gesture activates the overlay. |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Optional | Guides users to exempt the motion service from aggressive OEM task killers so gestures remain responsive. |
| `READ_CONTACTS` | Optional | Indexes device contacts locally for name/number search and one-tap Call/SMS actions; category is hidden if skipped. |
| `MANAGE_EXTERNAL_STORAGE` / `READ_EXTERNAL_STORAGE` (`maxSdkVersion="32"`) | Optional | Indexes local documents and downloads on-device; falls back to `MediaStore` media if skipped. |
| `PACKAGE_USAGE_STATS` | Optional | Surfaces recently opened apps in the quick switcher and improves local app result ranking; disabled cleanly if not granted. |

---

## Reproducible Release Builds & CI Workflow

[`app/build.gradle.kts`](app/build.gradle.kts) is configured for deterministic FOSS builds:

- **No Google Dependency Metadata:** `dependenciesInfo { includeInApk = false; includeInBundle = false }` removes the encrypted Google Play `DEPENDENCY_INFO_BLOCK` (`0x504b4453`) from release APKs.
- **No VCS Metadata:** `vcsInfo.include = false` omits `META-INF/version-control-info.textproto`.
- **Deterministic Versioning:** `appVersionCode` is derived directly from `appVersionName` (`major * 10_000 + minor * 100 + patch`, e.g., `1.0.0` -> `10000`).
- **Environment-Backed Release Signing:** Release signing is configured only when `SIGNING_STORE_FILE` (plus `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD`) is provided; local builds without signing env vars produce a clean `app-release-unsigned.apk`.

### Verify Unsigned Release Reproducibility Locally

```bash
./gradlew assembleRelease
unzip -l app/build/outputs/apk/release/app-release-unsigned.apk | grep -E "version-control-info|DEPENDENCY_INFO" || echo "Clean"
```

### Automated CI Release Pipeline

[`.github/workflows/release.yml`](.github/workflows/release.yml) uses commit-SHA-pinned GitHub Actions (`actions/checkout`, `actions/setup-java`, `gradle/actions/setup-gradle`, `actions/upload-artifact`) and splits into two jobs:

1. **`verify`:** Runs on pushes to `main` / `production`, pull requests, SemVer tags (`vX.Y.Z`), and `workflow_dispatch`. Executes `ktlintCheck`, `lintDebug`, `testDebugUnitTest`, `assembleDebug`, and `assembleRelease`.
2. **`release`:** Runs after `verify` on `vX.Y.Z` SemVer tags (or `workflow_dispatch`). Verifies the tag matches `appVersionName` in `app/build.gradle.kts`, decodes the release keystore from repository secrets (`SIGNING_KEYSTORE_BASE64`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD`), builds and verifies the signed APK with `apksigner`, generates a `.sha256` checksum, and publishes `chopchop-search-vX.Y.Z.apk` and `chopchop-search-vX.Y.Z.apk.sha256` to GitHub Releases.

---

## License

ChopChop Search is licensed under the **GNU General Public License v3.0 or later** (`GPL-3.0-or-later`). See [`LICENSE`](LICENSE) for the full license text.
