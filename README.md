# ChopChop Search

ChopChop Search is a high-performance native Android utility delivering the speed, elegance, and keyboard-centric minimalism of macOS Spotlight to mobile devices. Styled strictly according to Material Design 3 (Material You), the app surfaces an instant search overlay triggered hands-free via physical motion gestures (such as Motorola's iconic double-chop).

ChopChop Search operates **100% on-device** with **zero `INTERNET` permission** declared in the manifest.

For complete architectural details, performance budgets, and design decisions, see [SPEC.md](SPEC.md).

---

## Prerequisites

- **Java Development Kit (JDK):** JDK 17 (e.g. OpenJDK 17)
  ```bash
  export JAVA_HOME="/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home"
  ```
- **Android SDK:**
  - Android SDK Platform API 35 (Android 15)
  - Android SDK Build-Tools 35.0.0
  - `minSdk 29` (Android 10) / `targetSdk 35`
  - Environment variable:
    ```bash
    export ANDROID_HOME="$HOME/Library/Android/sdk"
    export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH"
    ```
- **Android Studio:** Ladybug / Koala or newer recommended.
- **Local SDK Configuration:** Ensure `local.properties` exists in the repository root (gitignored):
  ```properties
  sdk.dir=/Users/<username>/Library/Android/sdk
  ```

---

## Running on a Physical Device

A physical device running Android 10+ is recommended to test hardware motion sensors.

1. **Enable Developer Options:**
   - Go to **Settings** > **About Phone**.
   - Tap **Build Number** 7 times until you see "You are now a developer!".
2. **Enable USB Debugging:**
   - Go to **Settings** > **System** > **Developer Options**.
   - Enable **USB Debugging** (or **Wireless Debugging**).
3. **Verify Device Connection:**
   ```bash
   adb devices
   ```
   Confirm that your device is listed with the status `device` (not `unauthorized`).
4. **Build and Install Debug APK:**
   ```bash
   export JAVA_HOME="/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home"
   ./gradlew installDebug
   ```
5. **Launch the App:**
   Tap the **ChopChop** launcher icon on your phone or launch via `adb`:
   ```bash
   adb shell am start -n dev.chopchop.search/.MainActivity
   ```

---

## Running from Android Studio

1. Open Android Studio.
2. Select **File** > **Open...** and choose the `chopchop-search` folder.
3. Allow Gradle to sync dependencies.
4. Select the `app` run configuration in the top toolbar.
5. Choose your connected physical device or emulator from the device dropdown.
6. Click **Run** (`^R` or `Shift` + `F10`).

---

## Common Gradle Commands (with npm Analogies)

For developers coming from React, React Native, or web tooling:

| Gradle Command | npm / Web Analogy | Description |
| :--- | :--- | :--- |
| `./gradlew assembleDebug` | `npm run build:dev` | Compiles the debug APK (`app/build/outputs/apk/debug/`) |
| `./gradlew assembleRelease` | `npm run build` | Compiles optimized release APK with R8 minification and resource shrinking |
| `./gradlew installDebug` | `npm run start` / deploy | Builds and installs debug APK to connected device |
| `./gradlew test` | `npm test` | Runs local JVM unit tests (JUnit 4/5) |
| `./gradlew ktlintCheck` | `npm run lint` | Runs ktlint static analysis and code style check |
| `./gradlew ktlintFormat` | `npm run format` / `prettier --write` | Automatically fixes Kotlin code formatting |
| `./gradlew clean` | `rm -rf dist node_modules/.cache` | Cleans build artifacts and caches |

---

## Project Structure Overview

```
chopchop-search/
├── gradle/
│   ├── libs.versions.toml             # Centralized version catalog (≈ package.json dependencies)
│   └── wrapper/                       # Gradle wrapper binaries (v8.10.2)
├── app/
│   ├── build.gradle.kts               # App module build definition and plugins
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml    # App manifest (Zero INTERNET permission)
│       │   ├── java/dev/chopchop/search/
│       │   │   ├── MainActivity.kt    # Root launcher activity
│       │   │   ├── data/              # Data layer: DataStore preferences and repositories
│       │   │   │   ├── UserSettings.kt
│       │   │   │   └── SettingsRepository.kt
│       │   │   ├── settings/          # Presentation: Settings screen and ViewModel
│       │   │   │   ├── SettingsScreen.kt
│       │   │   │   └── SettingsViewModel.kt
│       │   │   └── theme/             # Material 3 dynamic theme and typography
│       │   │       ├── Color.kt
│       │   │       ├── Theme.kt
│       │   │       └── Type.kt
│       │   └── res/                   # Drawables, mipmaps, strings, and themes
│       └── test/                      # JVM Unit Tests
│           └── java/dev/chopchop/search/
│               ├── data/DataStoreSettingsRepositoryTest.kt
│               └── settings/SettingsViewModelTest.kt
├── build.gradle.kts                   # Root project Gradle configuration
├── settings.gradle.kts                # Module inclusion and plugin repositories
└── SPEC.md                            # Complete architectural specification
```

---

## Optional: Android Emulator

> [!NOTE]
> Physical hardware is required to test realistic accelerometer/gyroscope physical gestures. An emulator is useful for Compose UI verification and layout testing.

### Launching the Pre-Configured AVD
If an AVD named `chopchop_api35` is already provisioned on your machine:
```bash
$ANDROID_HOME/emulator/emulator -avd chopchop_api35
```
Or launch it directly from Android Studio: **Tools** > **Device Manager**.

### Setting Up an Emulator from Scratch (~1.5–2 GB)
If you need to install the emulator and create an arm64 AVD manually:
```bash
# 1. Install emulator package and system image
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

- **Device Unauthorized (`adb devices` shows `unauthorized`):**
  - Unlock your Android phone screen.
  - Look for the "Allow USB debugging?" dialog and check "Always allow from this computer", then tap **Allow**.
  - If the prompt does not appear, restart the adb server:
    ```bash
    adb kill-server && adb start-server
    ```
- **JAVA_HOME Misconfigured:**
  - Verify that `JAVA_HOME` points to JDK 17:
    ```bash
    export JAVA_HOME="/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home"
    $JAVA_HOME/bin/java -version
    ```
- **Android SDK Not Found:**
  - Ensure `local.properties` exists in the repository root:
    ```properties
    sdk.dir=/Users/<username>/Library/Android/sdk
    ```
  - Verify `ANDROID_HOME` is set:
    ```bash
    export ANDROID_HOME="$HOME/Library/Android/sdk"
    ```
- **Port / Lock Conflicts:**
  - If `sdkmanager` reports a file lock conflict, ensure no other background installer is running and retry.
