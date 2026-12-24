<p align="center"><img src="app_icon.svg" width="88" height="88" alt="ChopChop Search icon" /></p>

<h1 align="center">ChopChop Search</h1>

<p align="center">Instant, 100% offline universal search for Android — summoned by a double-chop, wrist-twist, or home-screen pill.</p>

<p align="center">
  <a href="https://github.com/SrcsticSamy/chopchop-search/releases/latest"><img src="https://img.shields.io/github/v/release/SrcsticSamy/chopchop-search?style=flat-square&label=release&labelColor=18181B&color=D71921" alt="Release" /></a>
  <a href="https://github.com/SrcsticSamy/chopchop-search/actions/workflows/release.yml"><img src="https://img.shields.io/github/actions/workflow/status/SrcsticSamy/chopchop-search/release.yml?branch=main&style=flat-square&label=build&labelColor=18181B&color=22C55E" alt="Build" /></a>
  <a href="https://developer.android.com"><img src="https://img.shields.io/badge/android-10%2B-3F3F46?style=flat-square&logo=android&logoColor=white&labelColor=18181B" alt="Android 10+" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-GPLv3%2B-3F3F46?style=flat-square&labelColor=18181B" alt="License: GPL-3.0-or-later" /></a>
</p>

<div align="center">

| Overlay Search | Control Center |
| :---: | :---: |
| <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1_overlay_search.png" width="270" alt="Overlay Search" /> | <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2_control_center.png" width="270" alt="Control Center" /> |

</div>

## Install

- **GitHub Releases:** Download `chopchop-search-vX.Y.Z.apk` and verify its checksum with `chopchop-search-vX.Y.Z.apk.sha256` from [GitHub Releases](https://github.com/SrcsticSamy/chopchop-search/releases/latest).
- **Obtainium:** Import [`https://raw.githubusercontent.com/SrcsticSamy/chopchop-search/main/obtainium.json`](https://raw.githubusercontent.com/SrcsticSamy/chopchop-search/main/obtainium.json) into [Obtainium](https://obtainium.imranr.dev/) for automatic signed updates.

> **Ways to summon:** Double-chop or wrist-twist your phone, tap the resizable home-screen widget (`1×1` icon up to `4×1` bar), use the Quick Settings tile, or long-press the app icon.

## Under the Hood

| Pocket-Proof Gesture Engine | Typo-Tolerant Parallel Search | OS-Enforced Offline Privacy |
| :--- | :--- | :--- |
| Separates gravity from hand motion, verifies chop angle and `< 450ms` recoil with a gyro twist lockout, and unregisters all sensors (`0 Hz`) the moment your screen locks or enters a call. | Ranks Apps, Settings, Contacts, and Files at once across prefixes, CamelCase (`tube` → *YouTube*), acronyms (`gc` → *Chrome*), and typos (`gmal` → *Gmail*). | Declares **zero `INTERNET` permission** so Android itself blocks network access. Cloud backup is disabled (`allowBackup="false"`), using narrow `<queries>` instead of full-device scanning. |

<details>
<summary><b>Permissions &amp; Privacy Model</b></summary>

ChopChop Search declares **no `INTERNET` permission** and uses scoped `<queries>` intents instead of `QUERY_ALL_PACKAGES`. See [PRIVACY.md](PRIVACY.md) for the full policy.

| Permission | Scope | Purpose |
| :--- | :--- | :--- |
| `SYSTEM_ALERT_WINDOW` | Required | Displays the floating Spotlight overlay above other apps. |
| `FOREGROUND_SERVICE_SPECIAL_USE` | Required | Keeps hardware motion listening active while unlocked. |
| `POST_NOTIFICATIONS` | Required (Android 13+) | Hosts the persistent motion status notification (`Search` / `Pause 1h`). |
| `VIBRATE` | Optional | Brief haptic confirmation when a gesture triggers. |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Optional | Prevents aggressive OEM task killers from stopping gesture detection. |
| `READ_CONTACTS` | Optional | Enables local contact search with one-tap Call and SMS actions. |
| `MANAGE_EXTERNAL_STORAGE` | Optional | Indexes local documents and downloads; falls back to `MediaStore` if skipped. |
| `PACKAGE_USAGE_STATS` | Optional | Powers the recent-apps switcher and improves local ranking. |
| `REQUEST_INSTALL_PACKAGES` | Optional | Hands off a user-tapped local `.apk` file to Android's `PackageInstaller`. |

</details>

<details>
<summary><b>Build from Source &amp; Architecture</b></summary>

Requires **JDK 17** and **Android SDK 35** (`minSdk` 29, `targetSdk` 35) configured via `ANDROID_HOME` or `local.properties` (`sdk.dir=...`).

```bash
./gradlew assembleDebug
./gradlew testDebugUnitTest
./gradlew ktlintCheck lintDebug
./gradlew assembleRelease
```

Release builds strip Google dependency metadata (`dependenciesInfo`), omit VCS info, exclude `DebugProbesKt.bin`, and derive deterministic `versionCode` from `appVersionName` (`1.0.2` → `10002`). Local release builds without `SIGNING_*` environment variables output a reproducible `app-release-unsigned.apk`.

All source packages live under `app/src/main/java/dev/chopchop/search/` with manual DI in `AppContainer`:

- `data/` — Jetpack DataStore `UserSettings` and usage stats persistence
- `gesture/` — `MotionSession`, `DoubleChopDetector`, `WristTwistDetector`, and CSV trace recording
- `search/` — `SearchEngine`, `SearchRanker`, `FuzzyMatcher`, `ZeroStateBuilder`, and `AppIconCache`
- `service/` — `ChopChopMotionService`, notification controls, and `SearchTileService`
- `overlay/` — Floating `OverlayActivity`, `OverlayViewModel`, and category pager
- `widget/` — `SearchWidgetProvider` resizable home-screen pill
- `settings/` — Control Center UI, live practice visualizer, and hidden-apps manager
- `onboarding/` — Readiness evaluation, guided setup, and OEM battery guides
- `diagnostics/` — `DiagnosticsLogger`, Developer Lab cards, and local CSV export
- `theme/` — Material 3 monochrome/dynamic color tokens, typography, and Bento primitives

See also [CHANGELOG.md](CHANGELOG.md), [GLOSSARY.md](GLOSSARY.md), and [LICENSE](LICENSE) (`GPL-3.0-or-later`).

</details>
