# ChopChop Search

<p align="center">
  <img src="app_icon.svg" width="108" height="108" alt="ChopChop Search Icon" />
</p>

<p align="center">
  <strong>Instant, keyboard-first Spotlight search for Android triggered by physical motion gestures.</strong><br />
  100% on-device. Zero network permission. Sub-16ms response.
</p>

<p align="center">
  <a href="https://github.com/SrcsticSamy/chopchop-search/actions/workflows/release.yml">
    <img src="https://github.com/SrcsticSamy/chopchop-search/actions/workflows/release.yml/badge.svg" alt="Build and Release Debug APK" />
  </a>
  <a href="https://github.com/SrcsticSamy/chopchop-search/releases">
    <img src="https://img.shields.io/github/v/release/SrcsticSamy/chopchop-search?include_prereleases&label=Release&color=blue" alt="Latest Release (v1.0.0.2)" />
  </a>
  <a href="https://developer.android.com">
    <img src="https://img.shields.io/badge/Platform-Android%2010%2B%20%7C%20API%2029%2B-3DDC84?logo=android&logoColor=white" alt="Platform" />
  </a>
  <a href="https://kotlinlang.org">
    <img src="https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin" />
  </a>
  <a href="https://developer.android.com/jetpack/compose">
    <img src="https://img.shields.io/badge/Compose-BOM%202024.10.01-4285F4?logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
  </a>
  <img src="https://img.shields.io/badge/Privacy-100%25%20On--Device%20(Zero%20Network)-success" alt="Privacy Guarantee" />
  <a href="#build--test-commands">
    <img src="https://img.shields.io/badge/Unit%20Tests-103%20Passing-brightgreen" alt="Unit Tests" />
  </a>
  <a href="https://pinterest.github.io/ktlint/">
    <img src="https://img.shields.io/badge/Code%20Style-ktlint%201.3.1-orange" alt="ktlint" />
  </a>
</p>

---

## Overview

**ChopChop Search** brings the speed, fluidity, and keyboard-centric efficiency of macOS Spotlight to mobile devices. Styled according to Material Design 3 (Material You) with Nothing OS–inspired dot-matrix visual accents, ChopChop surfaces an instant search overlay triggered hands-free via physical motion gestures (such as Motorola's iconic double-chop or camera wrist-twist).

Operating **100% on-device**, ChopChop Search does not declare `android.permission.INTERNET` in its manifest. All queries, application usage stats, contacts, files, and system settings are indexed and matched locally with sub-16ms latency.

---

## Core Features

- **Hands-Free Physical Motion Triggering:**
  - **Double-Chop:** Two consecutive sharp linear acceleration chops along the Z/Y axes.
  - **Wrist-Twist:** Rapid bi-directional angular roll about the device axis.
  - **Low-Power Foreground Service (`specialUse`):** Listens to hardware accelerometer and gyroscope sensors only while the screen is unlocked.
  - **Stillness & Gravity EMA Filtering:** Evaluates axial roll rate and isolates linear acceleration to suppress false positives during walking or handling.
  - **Practice Mode & Diagnostic Recording:** Real-time acceleration magnitude feedback and 7-tap gated CSV sensor trace recording for threshold calibration.

- **Multi-Domain Unified Local Search:**
  - **Applications:** High-priority launch matching, recency and usage frequency ranking, and instant keyboard "Go" launch for top hits.
  - **Contacts:** Dial and SMS shortcuts with direct `tel:` and `smsto:` schemes preserving international `+` country codes.
  - **Files:** Local document, download, and media querying via `MediaStore` and `StorageManager` with word-start and acronym acceleration.
  - **System Settings:** Direct deep-links to AOSP and OEM system settings pages (Wi-Fi, Bluetooth, Battery, Display, Dark Theme, Hotspot, etc.).

- **Multi-Tier Fuzzy Matcher:**
  - **Tier 1:** Exact case-insensitive match (Score: 15,000).
  - **Tier 2:** Acronym match (Score: 12,000).
  - **Tier 3:** In-order subsequence match (Score: 9,000).
  - **Tier 4:** Damerau-Levenshtein typo tolerance with edit-distance thresholds (Score: 6,000).
  - **Tier 5:** Multi-Token Support: Whitespace-delimited tokens match targets in any word order (Score: 3,000).

- **Uncompromising Privacy & Security:**
  - **Zero Network Permission:** Manifest declares strictly zero `INTERNET` permission. Data never leaves the device.
  - **Safe File Exposure:** Internal file sharing is gated strictly via AndroidX `FileProvider` with `<cache-path path="." />`.
  - **Overlay Isolation:** `OverlayActivity` is non-exported (`exported="false"`) and excluded from system recents (`excludeFromRecents="true"`).

- **First-Run Onboarding & OEM Optimization:**
  - Guided step-by-step permission setup flow.
  - Vendor-tailored background optimization guides for Samsung One UI, Xiaomi MIUI/HyperOS, OnePlus/Oppo ColorOS, Nothing OS, and Google Pixel.

---

## Prerequisites

Before building ChopChop Search, ensure the following tools are installed:

- **Java Development Kit (JDK):** JDK 17 (OpenJDK 17 or Eclipse Temurin 17 recommended).
  ```bash
  export JAVA_HOME="/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home"
  ```
- **Android SDK:**
  - Android SDK Platform API 35 (Android 15)
  - Android SDK Build-Tools 35.0.0
  - Configuration: `minSdk 29` (Android 10) / `targetSdk 35` / `compileSdk 35`
  - Environment variables:
    ```bash
    export ANDROID_HOME="$HOME/Library/Android/sdk"
    export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH"
    ```
- **Local SDK Configuration:**
  Ensure `local.properties` exists in the repository root:
  ```properties
  sdk.dir=/Users/<username>/Library/Android/sdk
  ```
- **Android Studio (Optional):** Android Studio Ladybug (2024.2.1) / Koala or newer.

---

## Build & Test Commands

ChopChop Search uses the Gradle build system with Kotlin DSL (`build.gradle.kts`) and the centralized version catalog (`gradle/libs.versions.toml`).

| Gradle Command | Target Task / Output | Description |
| :--- | :--- | :--- |
| `./gradlew assembleDebug` | `app/build/outputs/apk/debug/app-debug.apk` | Compiles the debug APK |
| `./gradlew assembleRelease` | `app/build/outputs/apk/release/app-release-unsigned.apk` | Compiles optimized release APK with R8 minification and resource shrinking |
| `./gradlew installDebug` | Connected device or emulator | Builds and installs the debug APK via ADB |
| `./gradlew test` | `app/build/reports/tests/testDebugUnitTest/` | Executes local JVM unit test suite (103 unit tests) |
| `./gradlew ktlintCheck` | Console report | Validates Kotlin code against ktlint coding conventions |
| `./gradlew ktlintFormat` | In-place source files | Automatically reformats Kotlin code to comply with ktlint |
| `./gradlew clean` | `app/build/` | Deletes build outputs and temporary caches |

---

## Running on a Physical Device

A physical device running Android 10 or newer (API 29+) is recommended to test hardware motion sensors.

1. **Enable Developer Options:**
   - Navigate to **Settings** > **About Phone**.
   - Tap **Build Number** 7 times until developer mode is unlocked.

2. **Enable USB Debugging:**
   - Navigate to **Settings** > **System** > **Developer Options**.
   - Turn on **USB Debugging** (or **Wireless Debugging**).

3. **Verify Device Connection:**
   ```bash
   adb devices
   ```
   Ensure the device appears with state `device` (not `unauthorized`).

4. **Build and Install Debug APK:**
   ```bash
   ./gradlew installDebug
   ```

5. **Launch MainActivity:**
   Tap the **ChopChop** launcher icon or execute:
   ```bash
   adb shell am start -n dev.chopchop.search/.MainActivity
   ```

6. **Grant Essential Permissions:**
   - **Display over other apps (`SYSTEM_ALERT_WINDOW`):** Required to display the floating search overlay over active apps.
   - **Post Notifications (`POST_NOTIFICATIONS`):** Required for the continuous motion detection foreground service on Android 13+.
   - **Contacts & Files (Optional):** Required to surface device contacts and local files in search results.

---

## Optional: Android Emulator

While hardware accelerometer and gyroscope gestures require physical hardware, the Compose UI, search filters, and settings screens can be verified on an Android emulator:

```bash
# 1. Install emulator tools and Android 35 system image
$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager --install "emulator" "system-images;android-35;google_apis;arm64-v8a"

# 2. Create the AVD instance
$ANDROID_HOME/cmdline-tools/latest/bin/avdmanager create avd \
  --name chopchop_api35 \
  --package "system-images;android-35;google_apis;arm64-v8a" \
  --device "pixel_8"

# 3. Start the emulator
$ANDROID_HOME/emulator/emulator -avd chopchop_api35
```

---

## Troubleshooting

- **Device Unauthorized (`adb devices` lists `unauthorized`):**
  - Unlock the device screen.
  - Accept the "Allow USB debugging?" dialog and check "Always allow from this computer".
  - If the prompt does not appear, restart the adb daemon:
    ```bash
    adb kill-server && adb start-server
    ```

- **`JAVA_HOME` Misconfigured:**
  - Verify that `JAVA_HOME` points to a valid JDK 17 installation:
    ```bash
    export JAVA_HOME="/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home"
    $JAVA_HOME/bin/java -version
    ```

- **Android SDK Location Missing:**
  - Ensure `local.properties` exists in the repository root with the correct SDK directory:
    ```properties
    sdk.dir=/Users/<username>/Library/Android/sdk
    ```
  - Verify the `ANDROID_HOME` environment variable is exported in your shell profile.

- **Background Launch Restrictions (Gesture Doesn't Open Search):**
  - Android 10+ restricts background services from launching activities directly.
  - Grant the **"Display over other apps"** (`SYSTEM_ALERT_WINDOW`) permission to ChopChop Search in Android Settings to enable background overlay launch.
