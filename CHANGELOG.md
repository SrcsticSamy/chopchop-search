# Changelog

All notable changes to ChopChop Search are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [1.0.2] - 2026-12-24

### Added
- Resizable monochrome home-screen search widget (`SearchWidgetProvider`, 4×1 default, horizontally resizable down to a compact 1×1 launcher pill).
- Local APK installer handoff (`REQUEST_INSTALL_PACKAGES`) with Downloads / file manager fallback and richer MIME type resolution for local files.
- `PRIVACY.md` and `CHANGELOG.md`.

### Changed
- Filtered non-standalone Settings activities, added keyboard settings deep-links, and bumped Settings activity cache to v2.
- Stripped `DebugProbesKt.bin` from release builds and aligned `baseline-prof.txt` ART profile rules with current startup and Frame-1 modules.
- Polished `README.md` with store screenshots, Ways to Summon table, and package architecture overview.

### Fixed
- Prevented search overlay freezes when an item launch fails and surfaced localized toast feedback instead.
- Eliminated 50Hz sensor hot-path `System.currentTimeMillis()` syscalls when not paused, added `@Volatile` fast-read fields in `MotionSession`, and fast-rejected resting `IDLE` sensor samples in `DoubleChopDetector` and `WristTwistDetector`.
- Deduplicated Jetpack DataStore usage parsing, attached zero-lock lazy `PreparedTarget` metadata to domain items, cached zero-state search snapshots, pre-warmed initial launcher icons, and seeded Frame-1 enabled categories in `OverlayViewModel`.

## [1.0.1] - 2026-12-24

### Changed
- Modularized search, motion, overlay, settings, onboarding, and diagnostics components with shared Bento UI primitives.
- Added lazy app icon caching, warm-start indexing, full accessibility semantics, and localized English UI strings.

### Fixed
- Coalesced overlapping contact and file refreshes so forced refreshes never drop.

## [1.0.0] - 2026-12-24

### Added
- Initial stable release of ChopChop Search (`GPL-3.0-or-later`).
- Hardware Double Chop and Double Wrist Twist gesture detection with Firm, Standard, and Gentle sensitivity and live Practice Meter.
- Keyboard-first Spotlight overlay across installed apps, system settings, contacts (one-tap Call and SMS), and local files.
- 100% offline architecture declaring zero `INTERNET` permission and scoped `<queries>` intents.
- Guided permission onboarding, OEM battery optimization guides, Quick Settings tile, app-icon shortcut, app hiding, and Developer Lab diagnostics with CSV trace export.
