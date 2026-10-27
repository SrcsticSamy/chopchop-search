# ChopChop Search – Code Review Report (All Issues Resolved)

> **Status Update:**
> - **100% of Issues Resolved:** All 19 issues identified in this report are fully resolved across Milestones 1–4.
> - **Removed by Design:** All between-gesture cooldown items (`1.5s cooldown` in `DoubleChopDetector`, `WristTwistDetector`, and `ChopChopMotionService`) have been removed from this report and the spec. Cooldowns made rapid close-and-reopen interactions feel unresponsive.

---

## Issue Resolution Summary

### Priority 1: Security, Privacy & Crashes (Resolved)
- **#1** `OverlayActivity` marked `exported="false"` in `AndroidManifest.xml`.
- **#2** `file_paths.xml` restricted to `<cache-path path="." />`.
- **#3** File opening strictly uses safe `FileProvider.getUriForFile`.
- **#4** `ChopChopMotionService` registers screen broadcast receiver with `ContextCompat.RECEIVER_EXPORTED` on Android 14+.

### Priority 2: Gesture Reliability & Feel (Resolved)
- **#5** `WristTwistDetector` stillness check evaluates axial roll rate (`abs(gyroY) < STILLNESS_MAX_RAD_S`), allowing reset during non-axial walking motion.
- **#6** Fallback sample delta reduced from 40ms to 20ms and `lastSampleTimestampNs` preserved across `reset()`.
- **#7** `@Volatile` modifiers added to active gesture and sensitivity state across service and detectors.
- **#8** Practice Mode linear acceleration magnitude computed via 3D gravity EMA, functioning accurately at any phone angle; haptics suppressed during phone calls and when overlay is visible.
- **#9** `setPracticeMode` re-registers sensor listeners immediately when enabled.

### Priority 3: Search Ranking, Contacts & Typing Smoothness (Resolved)
- **#10** `FuzzyMatcher` prioritizes in-order subsequences (Tier 3B, score 9,000) over typo edits (Tier 4, score 6,000) and scales usage frequency via `log2`.
- **#11** Contact dialing and messaging uses `Uri.fromParts("tel" / "smsto")` preserving `+` country codes.
- **#12** Overlay lifecycle dismisses cleanly upon screen off.
- **#13** `OverlayViewModel` evaluates app search ranking in a single pass (`AppSearchFilter.rank` + `findTopHitFromRanked`).
- **#14** `FileSearchFilter` fast path includes word-start prefix and acronym checks before fallback.
- **#15** Repository permission flags marked `@Volatile` for safe concurrent cache updates.

### Priority 4: Settings & Setup Polish (Resolved)
- **#16** `SettingsViewModel` initializes with `isLoading = true` to eliminate tutorial flashing on launch.
- **#17** `SettingsScreen` routes "Grant Permissions" to setup tutorial, switches category toggles to `Switch`, and gates CSV recording behind a 7-tap developer mode on `AppInfoFooter`.
- **#18** Storage permissions and fallback paths properly guarded across Android 10+.
- **#19** Release build configured with `isMinifyEnabled = true`, `isShrinkResources = true`, and ProGuard keep rules for Compose, DataStore, and Coroutines.
