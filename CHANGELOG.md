# Changelog

All notable changes to ChopChop Search are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [1.0.4] - 2026-12-24

### Changed
- Moved the overlay dismiss handle to the bottom of the card below the category tab bar and flipped the gesture to drag upward to close, gliding upward cleanly on exit.
- Restyled `README.md` Under the Hood into a 3-column summary table, added `featureGraphic.png`, and added GitHub issue forms, `SECURITY.md`, `CONTRIBUTING.md`, and monthly Dependabot config.

### Fixed
- Eliminated launcher zoom animations on widget, shortcut, Quick Settings tile, and in-app overlay launches via `WidgetSearchTrampolineActivity` (`Theme.NoDisplay`) and zero-animation `ActivityOptions`.
- Eliminated the keyboard close flash on overlay dismissal by switching to `adjustNothing`, clearing focus cleanly, removing duplicate IME hide/relayout calls, and waiting for the IME hide animation before tearing down `OverlayActivity`.

## [1.0.3] - 2026-12-24

### Added
- Swipe-down-to-dismiss gesture on the overlay drag handle, search bar, and tab bar chrome with velocity fling detection and spring recovery.
- Android 13+ Predictive Back gesture tracking with live card scale, edge nudge, vertical shift, and backdrop scrim/blur attenuation.
- Scale-up activity launch animations anchored to the overlay card bounds, plus pre-warmed adjacent pager tabs and continuous tab pill color/border interpolation.

### Changed
- Replaced overlay open/close tweens with spring physics (`0.86`/`520` enter, `1.0`/`700` exit), quantized live cross-window blur (`0..32` px), and persistent portrait/landscape keyboard height with frame-by-frame IME animation tracking.
- Streamlined README and Fastlane screenshots to highlight Overlay Search and Control Center.

### Fixed
- Made `OverlayActivity` directly launchable from the home-screen widget with unique widget `PendingIntent` request codes, API 35+ creator background launch options, ripple feedback, and 3-tier `SizeF` responsive widget layouts (`1x1`, `2x1`, `3x1+`).
- Released overlay touchability immediately on dismiss and moved query reset out of `onStop()` to prevent zero-state flashes when closing.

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
