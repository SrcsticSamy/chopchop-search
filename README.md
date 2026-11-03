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
    <img src="https://github.com/SrcsticSamy/chopchop-search/actions/workflows/release.yml/badge.svg" alt="Build and Release Debug APK" />
  </a>
  <a href="https://github.com/SrcsticSamy/chopchop-search/releases">
    <img src="https://img.shields.io/github/v/release/SrcsticSamy/chopchop-search?include_prereleases&label=Release&color=blue" alt="Latest Release" />
  </a>
  <a href="https://developer.android.com">
    <img src="https://img.shields.io/badge/Platform-Android%2010%2B-3DDC84?logo=android&logoColor=white" alt="Platform" />
  </a>
  <img src="https://img.shields.io/badge/Privacy-100%25%20On--Device%20(Zero%20Network)-success" alt="Privacy Guarantee" />
</p>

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
