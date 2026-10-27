# Project Specification: ChopChop Search

## Decisions Log
* **Distribution:** Sideload-only for personal and experimental use; Google Play Store policies and restrictions do not apply.
* **File Search Scope:** Comprehensive document, PDF, and download indexing via `MANAGE_EXTERNAL_STORAGE` ("All files access") alongside `MediaStore` for media, with graceful degradation if declined.
* **Background Architecture:** Persistent Android Foreground Service (`foregroundServiceType="specialUse"`) with a low-priority notification, `POST_NOTIFICATIONS` prompt, and OEM battery optimization exemptions; strictly no `AccessibilityService`.
* **Latency Budget:** First overlay frame rendered in < 100ms after physical gesture confirmation; soft keyboard (IME) visible in < 350ms with a warm process and in-memory index.
* **Overlay Architecture:** Translucent, chrome-free `Activity` launched via `SYSTEM_ALERT_WINDOW` background launch exemption rather than a raw `WindowManager` overlay view.
* **Gesture Accuracy:** Target ≤ 1 false trigger per hour of active use, governed by screen-on/unlocked gating, ignoring gestures while the overlay is visible to prevent duplicate launches, and tunable sensitivity thresholds calibrated with a dev sensor-recording mode.
* **Platform & Stack:** Target latest stable SDK with `minSdk 29` (Android 10), built with Kotlin, Jetpack Compose, Material 3, dynamic theming (Android 12+), and window blur with dim fallback.
* **Fuzzy Matching:** 5-tier matching engine (exact/prefix, acronym/initials, subsequence, bounded Damerau-Levenshtein typo tolerance, out-of-order tokens) combined with usage frequency/recency scoring.
* **Index Freshness:** In-memory search index built at service startup and synchronized via system `BroadcastReceiver`s, `ContentObserver`s, and periodic file scans, persisting usage stats in Room or DataStore.
* **System Integrations:** Scoped app discovery via `<queries>` / `LauncherApps`, phone calls via `ACTION_DIAL`, messaging via `ACTION_SENDTO`, and file opening via `FileProvider` content URIs.
* **Privacy Guarantee:** Zero `INTERNET` permission declared in the manifest; 100% of device indexing and query execution occurs strictly on-device.

---

## 1. Overview & Vision
**ChopChop Search** is a high-performance, native Android utility that delivers the speed, elegance, and keyboard-centric minimalism of macOS Spotlight to mobile devices. Styled strictly according to **Material Design 3 (Material You)**, the app surfaces an instant search overlay from anywhere in the operating system—floating above whatever application is currently active.

The overlay is triggered hands-free via physical motion gestures (such as Motorola's iconic double-chop). ChopChop Search is built for standard, **unrooted** Android hardware and is distributed strictly via **direct APK sideloading** for personal, experimental use. Because it does not target distribution on the Google Play Store, it intentionally leverages powerful system capabilities—such as broad file access and background service persistence—without compromising user privacy. ChopChop Search requests **no internet permission**; every query, contact, and file remains strictly on the device.

> [!NOTE]
> **FE Analogy: Sideloading vs. Web Deployment**
> In web development, releasing an app means deploying assets to a public web server or CDN where browser sandboxes enforce strict web APIs. Sideloading an Android APK directly via `adb` or a file manager is analogous to running an internal Electron or Tauri desktop app with elevated local OS permissions: you bypass the platform "app store" review guidelines and restrictions entirely, allowing direct access to filesystem and system windowing capabilities.

---

## 2. Technical Foundations & Frontend Analogies
For developers with a background in modern web technologies (TypeScript, React, React Native), Android development has direct conceptual analogs, along with several important platform-specific differences.

### 2.1 Core Architectural Concepts

| Android Concept | Web / React / RN Analogy | Key Differences & Where the Analogy Breaks |
| :--- | :--- | :--- |
| **Activity** | Screen entry point / Top-level route component (e.g. Next.js page) | Unlike a React component, an Android `Activity` is an OS-level window container managed by Android's `ActivityManager`. It has a strict lifecycle (`onCreate`, `onResume`, `onPause`, `onDestroy`) and can be destroyed and recreated by the OS upon screen rotation or system memory pressure. |
| **Jetpack Compose** | **React** (Declarative UI) | * Composable functions (`@Composable`) ≈ React Functional Components.<br>* `remember { mutableStateOf(...) }` ≈ `useState(...)`.<br>* Recomposition ≈ Component re-render.<br>* `LaunchedEffect` ≈ `useEffect(..., [deps])`.<br>* Compose compiles directly to an in-memory node tree using a Kotlin compiler plugin—there is no Virtual DOM diffing layer. |
| **ViewModel + StateFlow** | **Zustand / Redux Selector** inside a custom hook | A `ViewModel` holds UI state in a `StateFlow` (an observable state stream). Crucially, a `ViewModel` is automatically retained across Android configuration changes (such as rotating the phone), preventing state loss without manual cache management. |
| **Foreground Service** | **Service Worker** with an unkillable notification | Like a Web Service Worker, it runs code in the background independent of UI screens. However, Android requires a Foreground Service to display an ongoing, user-visible notification in the status bar. The OS will prioritize keeping this process warm over background apps. |
| **BroadcastReceiver** | `window.addEventListener('event', handler)` | Listens for global OS-level system broadcast events (e.g., screen turned off, battery low, new app package installed). Can be registered dynamically in code or statically in the manifest. |
| **ContentObserver** | `MutationObserver` on a database | Subscribes to changes in local OS databases (such as contacts or media storage). Fires a callback whenever an external app inserts, updates, or deletes records. |
| **ContentProvider / MediaStore** | Local REST / GraphQL query API | A standardized Android API exposing tabular database tables across apps (e.g., indexed photos, videos, contacts). Queries return structured database `Cursor` objects. |
| **Room Database** | **IndexedDB** with typed SQL / Prisma ORM | An abstraction layer over native SQLite. Provides compile-time verification of SQL queries and exposes tables as asynchronous Kotlin `Flow` streams. |
| **DataStore (Preferences)** | Async `localStorage` | Replaces the legacy Android `SharedPreferences`. Stores key-value pairs asynchronously off the main thread with transactional safety. |
| **Intents** | Deep links / `window.open(url)` | A messaging object used to request an action from another app component (e.g., dial a number, open a file MIME type, or launch an app's main launcher activity). |
| **AndroidManifest.xml** | `package.json` + OS permission manifest + CSP | The central contract declaring the app package ID, entry activities, background services, required OS permissions, and hardware feature requirements. |
| **Gradle & Version Catalog** | `npm` / `package.json` + Vite/Webpack build script | `build.gradle.kts` defines compiler flags, build variants, and plugins. `gradle/libs.versions.toml` acts as a centralized dependency catalog analogous to a lockfile/dependency declaration file. |
| **Runtime Permissions** | Browser permission prompts (`Notification.requestPermission()`) | Certain capabilities (contacts, notifications) require prompt-time user approval. "Special" permissions (overlay windows, full filesystem access) redirect the user to system settings toggle pages. |
| **Hilt / Dependency Injection** | React Context Providers / InversifyJS | Provides singleton instances (search indexer, sensor manager, repositories) to ViewModels and Services without prop drilling or global mutable singletons. |
| **Coroutines & Flow** | `async`/`await` + **RxJS Observables** | Coroutines handle lightweight asynchronous execution without blocking threads. Kotlin `Flow` represents a cold asynchronous data stream with operators like `debounce`, `map`, and `filter`. |
| **adb logcat** | Browser Developer Tools Console | Streams standard output, warnings, errors, and system logging tags from the connected Android device in real time. |
| **Layout Inspector** | **React DevTools** Component Tree Inspector | Inspects the Compose hierarchy, inspects recomposition counts, and displays layout bounds live on a connected device. |
| **Macrobenchmark** | **Lighthouse** Performance Trace / Core Web Vitals | Measures cold start time, frame render durations, and scroll jank across simulated user flows directly on physical devices. |

---

## 3. Core User Flow
1. **Physical Motion Trigger:** While using any app (or sitting on the home launcher) on an unlocked device, the user performs their chosen physical gesture (e.g., Double Chop).
2. **Haptic Confirmation & Launch:** 
   * The background gesture engine confirms the pattern and issues a crisp haptic click (`HapticFeedbackConstants.CONFIRM`).
   * The screen background dims smoothly.
   * The floating **ChopChop Search** overlay renders its first frame in **< 100ms** from gesture confirmation.
   * The Android soft input method (IME keyboard) automatically opens and reaches full visibility within **< 350ms**.
3. **Real-Time Keystroke Querying:**
   * The user types their search query.
   * With each keystroke, the floating pill container dynamically expands downward into a grouped Material 3 card container.
   * In-memory search results update in under 16ms, ensuring zero typing latency or dropped frames (locked 60/120fps).
4. **Instant Action Execution:**
   * Tapping an **App** launches the target app immediately.
   * Tapping a **Contact** triggers a direct dial (`ACTION_DIAL`) or opens a chat thread (`ACTION_SENDTO`).
   * Tapping a **File** opens the file in the user's preferred viewer via a secure `FileProvider` URI.
   * Upon action dispatch, the overlay dismisses itself instantly.
5. **Effortless Dismissal:**
   * The search overlay dismisses immediately upon tapping the dimmed scrim, pressing the system Back button or gesture, locking the screen, or receiving an incoming telephone call.

---

## 4. UI/UX Design (Spotlight × Material Design 3)

### 4.1 Visual Identity & Theming
* **Spotlight-Inspired Floating Pill:**
  * The overlay starts as a compact, pill-shaped input container horizontally centered in the upper third of the display, ensuring the soft keyboard never obscures results.
  * No standard window decorations, action bars, or navigation chrome are present.
* **Material Design 3 (Material You):**
  * **Dynamic Color (Android 12+ / API 31+):** Leverages `dynamicLightColorScheme()` and `dynamicDarkColorScheme()` to tint search bars, category headers, and selection ripples using the user's active wallpaper palette.
  * **Static Fallback (Android 10–11 / API 29–30):** Falls back cleanly to a curated baseline Material 3 palette with tonal contrast for both dark and light system modes.
  * **Surface Elevation & Tonality:** Results use Material 3 tonal surface containers (`surfaceContainer`, `surfaceContainerHigh`) rather than heavy drop shadows to establish visual hierarchy.
  * **Window Background Scrim & Blur:**
    * **Android 12+ (API 31+):** When enabled (`windowManager.isCrossWindowBlurEnabled`), applies real-time background blur via `WindowManager.LayoutParams.FLAG_BLUR_BEHIND` and `blurBehindRadius` (with `window.setBackgroundBlurRadius(radius)` for internal window rendering) paired with a semi-transparent color scrim. If `isCrossWindowBlurEnabled` is false (disabled by user in system accessibility/developer settings or unsupported by GPU), falls back to dim-only.
    * **Android 10–11:** Gracefully falls back to a high-contrast dim scrim (`WindowManager.LayoutParams.FLAG_DIM_BEHIND`) with zero blur shaders to prevent GPU frame stalls on older graphics drivers.

### 4.2 Progressive Disclosure & Grouped Presentation
* **Zero-State (Before Typing):** 
  * Displays the compact search input pill with a blinking cursor.
  * Optionally displays a single horizontal row of the user's 4 most frequently launched apps.
* **Expanded State (While Typing):**
  * The input expands fluidly downward using Compose `animateContentSize()`.
  * Results are strictly grouped into fixed category sections in the following order:
    1. **Top Hit (Optional):** If a single candidate achieves a score decisively higher than all other candidates, it is highlighted at the very top as a featured wide card.
    2. **Apps:** Displayed as a horizontal row of app icons with labels (capped at 4) or a compact list (capped at 8).
    3. **Contacts:** Displayed with circular monogram avatars, phone numbers, and quick-action icon buttons for phone calls and SMS (capped at 5).
    4. **Files:** Displayed with distinct Material file-type icons (PDF, Image, Document, Audio, Code), file size, and parent directory path (capped at 8).
  * *Note: All category caps are defined as configurable constants in code to allow fine-tuning.*

---

## 5. Overlay & Background Architecture

### 5.1 Overlay Implementation: Translucent Activity vs. WindowManager

> [!NOTE]
> **FE Analogy: Modal Dialog vs. Root Portal Window**
> In React, you might create an overlay using either an inline `<dialog>` element / standard route modal, or a raw DOM node appended directly to `document.body` outside React's tree. In Android, creating a raw view overlay via `WindowManager.addView(view, params)` bypasses the standard screen stack. However, raw window overlays struggle with soft keyboard (IME) input connection, focus management, back button dispatching, and Compose integration. ChopChop Search instead uses a **translucent, chrome-free Activity**, giving us full access to standard keyboard management and lifecycle events.

* **Architecture Choice:** ChopChop Search implements its overlay as an `Activity` with a translucent background (`Theme.Material3.DayNight.NoActionBar` with `android:windowIsTranslucent=true` and `android:windowBackground=@android:color/transparent`).
* **Background Launch Exemption:** On Android 10+ (API 29+), the operating system strictly limits background services from launching activities directly. However, granting the **`SYSTEM_ALERT_WINDOW` ("Display over other apps")** permission provides an explicit exemption, allowing the ChopChop Foreground Service to launch the search `Activity` directly when a gesture is triggered.
* **Keyboard Management:** When the overlay `Activity` starts, it requests immediate focus on the Compose `TextField` and commands the soft keyboard via `WindowInsetsControllerCompat.show(WindowInsetsCompat.Type.ime())`.
* **Dismissal Lifecycle:** The overlay Activity finishes (`finish()`) and clears its memory state when:
  * The user taps the outside scrim area.
  * The system Back gesture or button is triggered.
  * The device screen turns off or the keyguard is engaged.
  * A search result is tapped and its corresponding action intent is dispatched.

```
+-----------------------------------------------------------+
| Android Operating System (Sensor Subsystem)              |
+-----------------------------+-----------------------------+
                              | Motion Events (50Hz)
                              v
+-----------------------------------------------------------+
| ChopChop Foreground Service                               |
| - Gated by Screen-On & Keyguard Unlocked                 |
| - In-Memory Sensor Ring Buffer & Classifier               |
| - Ignored While Overlay Visible                           |
+-----------------------------+-----------------------------+
                              | Detected Gesture
                              v
+-----------------------------------------------------------+
| Overlay Launcher (via SYSTEM_ALERT_WINDOW Exemption)       |
+-----------------------------+-----------------------------+
                              | startActivity(Intent)
                              v
+-----------------------------------------------------------+
| Translucent Overlay Activity (Compose UI)                 |
| - First Frame Rendered < 100ms                            |
| - Soft Keyboard (IME) Shown < 350ms                       |
| - Fast In-Memory Fuzzy Query Engine (< 16ms)              |
+-----------------------------------------------------------+
```

### 5.2 Foreground Service & Reliability
* **Service Declaration:** The background engine runs inside a dedicated `ChopChopMotionService` declared with `android:foregroundServiceType="specialUse"` (required on Android 14+ / API 34+ for persistent system tools).
* **Notification Transparency:** The service maintains an ongoing, low-priority, silent notification in the notification drawer informing the user that gesture monitoring is active. On Android 13+ (API 33+), the app explicitly requests `POST_NOTIFICATIONS` during onboarding.
* **Zero Standby Battery Drain:**
  * The service registers a dynamic `BroadcastReceiver` for `Intent.ACTION_SCREEN_OFF`, `Intent.ACTION_SCREEN_ON`, and `Intent.ACTION_USER_PRESENT`.
  * The motion sensor listeners (`SensorEventListener`) are **unregistered completely** whenever the screen turns off or the phone is locked (`KeyguardManager.isKeyguardLocked()`).
  * While the screen is off, ChopChop Search consumes **0% CPU and zero sensor cycles**.
* **OEM Battery Optimization & dontkillmyapp.com:**
  * Aggressive Android OEM skins (e.g., Samsung One UI, Xiaomi MIUI/HyperOS, OnePlus OxygenOS) aggressively terminate foreground services regardless of platform standards.
  * The onboarding flow prompts the user to grant an exemption via `Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS` and provides targeted, brand-specific guidance based on established guidelines from [dontkillmyapp.com](https://dontkillmyapp.com).
* **No AccessibilityService:** ChopChop Search deliberately avoids using an `AccessibilityService`. Accessibility services introduce perceptible touch input lag, consume significant memory, and present severe security and trust barriers.

---

## 6. Motion Gesture Detection Engine

### 6.1 Supported Gestures
Users can select their preferred trigger gesture from two ergonomic, conflict-free options:
1. **Double Chop (Signature):** Two crisp downward chopping strokes in the phone's blade plane (`X–Y`, supporting upright `Y`, 45° angled knife-chop, and 90° cleaver holds) aligned with 3D gravity.
2. **Double Wrist Twist:** Two rapid axial rotations of the forearm around the phone's longitudinal Y-axis (similar to turning a doorknob back and forth).

> [!NOTE]
> **Why Phone Shake and Quick Flip Were Removed:**
> * **Phone Shake** was removed because lateral shaking triggers built-in "Shake to report a bug / send feedback" dialogs in popular third-party apps.
> * **Quick Flip** was removed because turnover gestures depend heavily on initial grip orientation (flat vs. upright vs. sideways) and overlap with single wrist twists.

### 6.2 State Machine, Thresholds & Calibration
* **Sensor Pipeline:** Samples the hardware `TYPE_ACCELEROMETER` and `TYPE_GYROSCOPE` sensors at `SENSOR_DELAY_GAME` (~50Hz / 20ms intervals) on a dedicated `HandlerThread`.
* **Gesture Classifier Logic:** Pure Kotlin 4-phase state machines evaluate directional peaks, opposite recoil valleys, stillness resets, and integrated rotation angles within strict timing windows:
  * **Double Chop (`DoubleChopDetector`) — Calibrated 4-Phase State Machine:**
    * **4 Required Phases:** Stroke 1 Peak (`+dir`) → Stroke 1 Recoil Valley (`-dir`) → Stroke 2 Peak (`+dir`) → Stroke 2 Recoil Valley (`-dir`). Requiring the 4th recoil phase rejects single-chop braking deceleration (which has only 3 phases).
    * **Knife-Angle & Gravity Alignment:** Enforces blade-plane dominance ($\sqrt{a_x^2 + a_y^2} \ge 0.70 \|\vec{a}\|$) and 3D gravity alignment ($|\vec{a} \cdot \hat{g}| \ge 0.58 \|\vec{a}\|$), plus an axial gyroscope roll guard ($|\omega_y| \ge 4.0\text{ rad/s}$ and $|\omega_y| > 1.15 \sqrt{\omega_x^2 + \omega_z^2}$) that locks out wrist twists for 180ms.
    * **Stillness Reset:** Resets from `WAIT_FOR_SECOND_PEAK` to `IDLE` if the phone rests quietly ($\|\vec{a}\| < 2.2\text{ m/s}^2$) for $\ge 160\text{ms}$ so two separate single chops never combine.
    * **Calibrated Sensitivity Thresholds:**
      * **Low Sensitivity:** Peak linear acceleration $\ge 16.0\text{ m/s}^2$; stroke 2 window `130–650ms`.
      * **Medium Sensitivity (Default):** Peak linear acceleration $\ge 11.5\text{ m/s}^2$; stroke 2 window `120–700ms`.
      * **High Sensitivity:** Peak linear acceleration $\ge 8.0\text{ m/s}^2$; stroke 2 window `110–750ms`.
  * **Double Wrist Twist (`WristTwistDetector`) — Calibrated 4-Phase Angular & Velocity State Machine:**
    * **4 Required Phases:** Twist 1 Out (`sign`) → Twist 1 Return (`-sign`) → Twist 2 Out (`sign`) → Twist 2 Return (`-sign`), enforcing Y-axis roll dominance ($|\omega_y| \ge 1.35 \sqrt{\omega_x^2 + \omega_z^2}$).
    * **Dual Speed + Integrated Angle Gate:** Each stroke must exceed both peak angular velocity **and** minimum integrated rotation angle ($\int |\omega_y| \, dt$) to reject micro-twitches:
      * **Low Sensitivity:** Peak $\ge 8.5\text{ rad/s}$ and angle $\ge 0.60\text{ rad}$ ($\approx 34^\circ$ per stroke).
      * **Medium Sensitivity (Default):** Peak $\ge 6.5\text{ rad/s}$ and angle $\ge 0.45\text{ rad}$ ($\approx 26^\circ$ per stroke).
      * **High Sensitivity:** Peak $\ge 4.8\text{ rad/s}$ and angle $\ge 0.32\text{ rad}$ ($\approx 18^\circ$ per stroke).
    * **Stillness Reset:** Resets to `IDLE` if $|\omega_y| < 0.8\text{ rad/s}$ for $\ge 150\text{ms}$ between twists.
* **False-Positive Target:** **≤ 1 false trigger per hour** of normal active use (walking with phone in hand, sitting down, placing the device on a desk).
* **Execution Guards & Invalidation:**
  * **Overlay Visibility Guard:** Duplicate launches are prevented by ignoring gestures while the overlay is visible.
  * **Settings Test Card Invalidation:** Motion triggers to launch the overlay are silenced while the user is actively practicing gestures inside the Settings test card.
  * **Phone Call Invalidation:** Gesture triggers are temporarily silenced while an active telephone or VoIP call is in progress via permissionless `AudioManager` inspection (`audioManager.mode == AudioManager.MODE_IN_CALL || audioManager.mode == AudioManager.MODE_IN_COMMUNICATION`).
  * **Immersive / Full-Screen Mode Guard:** An optional user preference disables gestures when an app is in full-screen immersive mode (e.g., during full-screen games or video playback).

### 6.3 Developer Sensor-Recording Mode
To calibrate thresholds scientifically without guessing, ChopChop Search includes a hidden developer recording tool:
* Captures raw, timestamped accelerometer and gyroscope floats: `[timestamp_ns, accel_x, accel_y, accel_z, gyro_x, gyro_y, gyro_z]`.
* Streams records directly to a local CSV/JSON file on the device.
* These recorded traces serve as **static test fixtures** in JUnit automated unit tests, allowing engineers to replay real-world walking, running, and chopping traces against the gesture classifier deterministically.

---

## 7. Universal Search Engine & Fuzzy Matching

### 7.1 Scope & Extraction Strategies
* **Installed Applications:**
  * Queries the Android system for launchable activities using `LauncherApps.getActivityList()` or an explicit `<queries>` intent filter for `Intent.ACTION_MAIN` and `Intent.CATEGORY_LAUNCHER`.
  * Avoids the broad and heavily restricted `QUERY_ALL_PACKAGES` permission by adhering to scoped intent discovery.
* **Device Contacts:**
  * Queries `ContactsContract.Contacts` and `ContactsContract.CommonDataKinds.Phone` for display names, custom nicknames (`ContactsContract.CommonDataKinds.Nickname`), and phone numbers.
  * Tapping a contact initiates a call via `Intent.ACTION_DIAL` (which opens the system phone dialer with the number pre-filled and does **not** require the invasive `CALL_PHONE` permission) or opens messaging via `Intent.ACTION_SENDTO` with an `smsto:` URI.
* **Files & Media (Two-Tier Indexing + Deep Storage Search):**
  * **Tier 1 (Instant In-Memory Index):** Caches up to 800 recent `MediaStore.Files` entries plus 300 top-level `Downloads`/`Documents` files (`maxDepth = 2`) in a singleton memory cache for `< 16ms` keystroke filtering.
  * **Tier 2 ("Load More / Search All Files" On-Demand Deep Search):** Exposes a button in the overlay (`FILES` footer and empty state) that queries `MediaStore.Files` via SQLite `LIKE '%query%'` and walks 6 user directories (`Download`, `Documents`, `Desktop`, `DCIM`, `Pictures`, `Music`, `maxDepth = 5`) on `Dispatchers.IO`, merging up to 25 deep matches.
  * Files are launched via `Intent.ACTION_VIEW` using content URIs generated securely through an internal `FileProvider`.

### 7.2 5-Tier Fuzzy Matching Algorithm
The search engine ranks candidates through five cascading matching tiers. Candidates matching a higher tier always outrank lower tiers:

1. **Tier 1 — Exact & Prefix Matching (Highest Weight):**
   * The query exactly matches the start of the item title or any word within the title (e.g., query `"chr"` matches `"Chrome"` or `"Google Chrome"`).
2. **Tier 2 — Word Initials & Acronym Matching:**
   * Matches leading characters of words delineated by spaces, dashes, underscores, or camelCase transitions (e.g., query `"yt"` matches `"YouTube"`, `"gc"` matches `"Google Chrome"`, `"as"` matches `"Android Studio"`).
3. **Tier 3 — In-Order Subsequence Matching (fzf-style):**
   * All characters in the query appear within the target string in sequential order, with bonus points awarded for consecutive matched characters (e.g., query `"ytube"` matches `"YouTube"`, `"dld"` matches `"Downloads"`).
4. **Tier 4 — Bounded Typo Tolerance (Damerau-Levenshtein):**
   * Accommodates minor typos, character transpositions, deletions, or insertions:
     * Queries of 1–3 characters: **0 typos allowed** (prevents noisy matches).
     * Queries of 4–7 characters: **Damerau-Levenshtein distance ≤ 1** (e.g., `"slak"` matches `"Slack"`).
     * Queries of 8+ characters: **Damerau-Levenshtein distance ≤ 2** (e.g., `"spotfiy"` matches `"Spotify"`).
5. **Tier 5 — Multi-Token Out-of-Order Matching:**
   * Queries containing whitespace are split into distinct tokens. All tokens must match the target entry in any order (e.g., query `"smith john"` matches `"John Smith"`).

### 7.3 Composite Scoring Function
The final ordering score for any search item is calculated as:
$$\text{FinalScore} = \text{TierBaseScore} - \text{TypoPenalty} + \text{FrequencyBoost} + \text{RecencyBonus}$$

* $\text{TierBaseScore}$: Tier 1 = 15,000; Tier 2 = 12,000; Tier 3 = 9,000; Tier 4 = 6,000; Tier 5 = 3,000 (widened 3,000-point tier step).
* $\text{TypoPenalty}$: Subtracts 500 points per edit distance unit (Tier 4 only; maximum 2 typos = 1,000-point penalty).
* $\text{FrequencyBoost}$: Logarithmic boost based on cumulative launch count: $\min(1000, \log_2(\text{launches} + 1) \times 150)$.
* $\text{RecencyBonus}$: Up to 400 bonus points if the item was launched within the past 48 hours.
* **Tier Dominance Invariant:** $\text{MaxUsageBoost} < \min(\text{WorstMatch}(\text{Tier}_k) - \text{BestMatch}(\text{Tier}_{k+1}))$. The maximum combined usage boost ($\text{FrequencyBoost} + \text{RecencyBonus} = 1,000 + 400 = 1,400$) is strictly less than the smallest possible score gap between the worst match of any tier and the best match of the tier below ($6,000 - 1,000 - 3,000 = 2,000$ points between Tier 4 worst case and Tier 5 best case).
* *Worked Example:* A worst-match 2-typo Tier 4 item with 0 launches scores $6,000 - 1,000 + 0 = 5,000$, which strictly dominates a best-match Tier 5 item with maximum lifetime launches and recent usage scoring $3,000 + 1,000 + 400 = 4,400$.

### 7.4 Index Freshness & Persistence
* **In-Memory Startup Build:** On service startup, a background coroutine constructs a unified, thread-safe in-memory search index of all installed apps, contacts, and files.
* **Real-Time App Synchronization:** Listens for `Intent.ACTION_PACKAGE_ADDED`, `Intent.ACTION_PACKAGE_REMOVED`, and `Intent.ACTION_PACKAGE_CHANGED` system broadcasts to update the app index incrementally within milliseconds.
* **Live Contacts & Media Observers:** Registers `ContentObserver` instances on `ContactsContract.Contacts.CONTENT_URI` and `MediaStore.Files.getContentUri("external")` to trigger debounced incremental index updates when contacts or media files change.
* **File System Rescanning:** Non-media file paths are rescanned on-demand or during scheduled low-priority background sweeps.
* **Usage Telemetry Persistence:** Launch counts and recency timestamps are persisted locally in an asynchronous **Room** SQLite database or **Preferences DataStore**.

---

## 8. Settings, Onboarding & Permissions

### 8.1 Step-by-Step Onboarding Flow
On initial launch, ChopChop Search presents an interactive Material 3 setup wizard guiding the user through required and optional permissions:

```
+-----------------------------------------------------------+
| Step 1: System Overlay Permission                         |
| Request SYSTEM_ALERT_WINDOW to draw over other apps       |
+-----------------------------+-----------------------------+
                              v
+-----------------------------------------------------------+
| Step 2: Foreground Service & Notifications                |
| Request POST_NOTIFICATIONS (Android 13+) for persistence  |
+-----------------------------+-----------------------------+
                              v
+-----------------------------------------------------------+
| Step 3: Battery Optimization Bypass                       |
| ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS + OEM Guides  |
+-----------------------------+-----------------------------+
                              v
+-----------------------------------------------------------+
| Step 4 (Optional): Device Contacts Access                 |
| Request READ_CONTACTS for contact search and dialer       |
+-----------------------------+-----------------------------+
                              v
+-----------------------------------------------------------+
| Step 5 (Optional): All Files Access                       |
| Request MANAGE_EXTERNAL_STORAGE for PDFs, docs, downloads |
+-----------------------------------------------------------+
```

### 8.2 Graceful Degradation
ChopChop Search does not block execution if optional permissions are withheld:
* If **Contacts** access is declined, the Contacts category is omitted entirely from search results.
* If **All Files Access** is declined, file search falls back strictly to public media surfaced via `MediaStore`, or is disabled if no file access is permitted.
* If **Battery Optimization** bypass is skipped, the app functions normally but presents an informative badge warning that the background service may be killed by aggressive OEM task managers.

### 8.3 Settings Hub & Interactive Test Card
The main settings screen provides complete user control:
* **Gesture Selection:** Radio selector for **Double Chop** and **Double Wrist Twist**.
* **Interactive Practice Card:** An embedded visual card that reads the real-time sensor stream. Users can practice their gesture and see instant visual confirmation (a checkmark and haptic pulse) when their movement exceeds the selected sensitivity threshold, without launching the actual overlay.
* **Sensitivity Slider:** Discrete 3-step slider for Low, Medium, and High sensitivity.
* **Category Toggles:** Independent switches to enable or disable Apps, Contacts, or Files indexing.
* **Developer Tools:** A hidden toggle (revealed by tapping the version string 7 times) to enable sensor trace recording and export CSV logs.

---

## 9. Non-Functional & Performance Budgets

| Metric | Budget Target | Measurement Method | Rationale & FE Equivalent |
| :--- | :--- | :--- | :--- |
| **First Frame Latency** | **< 100ms** | Android Macrobenchmark (`StartupTimingMetric`) | Measured from confirmed physical gesture to the first rendered Compose frame. Analogous to **First Contentful Paint (FCP)**. |
| **Keyboard (IME) Visible** | **< 350ms** | Macrobenchmark / Screen Capture Trace | Android soft keyboard opening animations are owned by the operating system and typically require 200–300ms of animation time. |
| **Search Query Latency** | **< 16ms** | In-memory timer / JMH microbenchmark | Executed across ~500 apps, 2,000 contacts, and 20,000 files. Must execute within a single 60Hz frame budget to prevent UI stutter. |
| **Scroll / Typing Jank** | **0 frame drops** | Macrobenchmark (`FrameTimingMetric`) | Typing and scrolling must maintain locked 60fps/120fps. Analogous to optimizing **Interaction to Next Paint (INP)** and eliminating Long Animation Frames (LoAF). |
| **Standby Battery Impact** | **0% sensor drain** | Android Battery Historian (`adb bugreport`) | Zero sensor polling when the screen is off or the keyguard is locked. |
| **Memory Footprint** | **< 35MB RAM** | Android Studio Memory Profiler | In-memory search index must remain lightweight to avoid system low-memory killer (LMK) eviction. |

---

## 10. Development Requirements

### 10.1 Toolchain & Prerequisites
* **Android Studio:** Latest stable release (Hedgehog / Iguana / Jellyfish or newer).
  > [!NOTE]
  > **FE Analogy:** Android Studio is the VS Code / WebStorm equivalent for Android, bundled with an integrated Java compiler, device emulator manager, and debugger.
* **Java Development Kit (JDK):** OpenJDK 17 or JDK 21 (configured within Android Studio Gradle settings).
* **Android SDK:**
  * Compile SDK: Latest stable (API 34 / 35).
  * Minimum SDK: `minSdk 29` (Android 10).
* **Physical Hardware:** A physical Android test device running Android 10 or newer is **mandatory** for testing motion gestures (accelerometer and gyroscope sensors are required; Android emulators cannot simulate rapid physical motion gestures accurately). The emulator is suitable only for UI styling and layout testing.
* **Android Debug Bridge (adb):** Setup via USB debugging or Wireless Debugging (`adb connect <ip>:<port>`).
  > [!NOTE]
  > **FE Analogy:** `adb` is the command-line bridge between your workstation and the target device, analogous to the Chrome DevTools remote debugging bridge over USB.

### 10.2 Project Structure & Dependency Management
The project uses a two-module architecture separating the application (`:app`) from performance benchmarks (`:benchmark`). Macrobenchmark cannot live in `:app androidTest` because measuring realistic cold starts and frame jank requires a separate test process driving an un-instrumented, release-optimized APK. The `:benchmark` module is configured with the `com.android.test` plugin and `targetProjectPath = ":app"`. Both modules use standard Gradle Kotlin DSL (`build.gradle.kts`) and the Gradle Version Catalog (`gradle/libs.versions.toml`).

```
chopchop-search/
├── gradle/
│   └── libs.versions.toml          # Centralized dependency catalog (≈ package.json)
├── app/
│   ├── build.gradle.kts            # App module build configuration
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml # OS permissions and component declarations
│       │   └── java/com/chopchop/search/
│       │       ├── gesture/        # Sensor listener, ring buffer, gesture classifiers
│       │       ├── search/         # In-memory index, 5-tier fuzzy matcher, scoring
│       │       ├── overlay/        # Translucent Activity, Compose search UI, IME handling
│       │       ├── settings/       # Settings screen, test card composable
│       │       ├── onboarding/     # Permission setup wizard and OEM guides
│       │       ├── data/           # Room DB, DataStore, Contact/File repositories
│       │       └── service/        # ChopChopMotionService (Foreground Service)
│       ├── test/                   # JUnit 5 local unit tests (gestures & search)
│       └── androidTest/            # Compose UI instrumented tests
└── benchmark/                      # Separate Macrobenchmark module (com.android.test)
    ├── build.gradle.kts            # Configured with targetProjectPath = ":app"
    └── src/main/java/com/chopchop/benchmark/
        └── OverlayBenchmark.kt     # Startup and frame timing benchmarks
```

### 10.3 Architecture: Unidirectional Data Flow (UDF)
The user interface follows strict Unidirectional Data Flow principles:

> [!NOTE]
> **FE Analogy: Redux / Zustand Single Source of Truth**
> In React, state flows down via props and actions flow up via callbacks. In Android with Jetpack Compose, the `ViewModel` exposes an immutable `StateFlow<SearchUiState>`. The Composable function observes this state and renders views. User interactions (keystrokes, result clicks) dispatch explicit events (`onQueryChanged(text)`, `onResultClicked(item)`) back to the `ViewModel`.

* **Decoupled Pure Kotlin Domain Logic:** The gesture recognition state machine and the 5-tier fuzzy search matcher must be written as **pure Kotlin classes with zero Android SDK dependencies** (`android.*`). This allows them to execute in standard JVM unit tests in milliseconds without launching emulators or mock frameworks.

### 10.4 Testing Strategy
* **Unit Tests (JUnit 5):**
  * `FuzzyMatcherTest`: Validates exact matches, acronym expansions (`"yt"` → `"YouTube"`), fzf-style subsequences, and Damerau-Levenshtein typo limits against edge cases.
  * `GestureClassifierTest`: Replays recorded sensor trace files (CSV fixtures) through the gesture classifier to verify that genuine gestures trigger cleanly while walking, running, and sitting traces produce zero false positives.
* **Compose UI Tests (`createAndroidComposeRule`):**
  * Tests UI rendering, focus acquisition, keyboard dismissal, and category grouping in isolation (analogous to React Testing Library tests).
* **Performance Benchmark Tests (Android Macrobenchmark in `:benchmark`):**
  * Housed in a dedicated `:benchmark` module (`com.android.test` plugin, `targetProjectPath = ":app"`). Macrobenchmark cannot live in `:app/src/androidTest` because capturing realistic startup times and frame metrics requires an external process driving an un-instrumented production APK.
  * > [!NOTE]
  * > **FE Analogy:** Running Macrobenchmark from a separate `:benchmark` module is analogous to running Lighthouse from a separate process against a production build rather than benchmarking inside the client application bundle.
  * Measures overlay launch time from `startActivity` to initial draw (`StartupTimingMetric`).
  * Measures frame drops during continuous fast typing and list scrolling (`FrameTimingMetric`).
* **Manual False-Positive Soak Test Protocol:**
  * Tester runs a dedicated debug build with active logging.
  * Protocol: Carry the device in hand and pocket during 30 minutes of walking, 20 minutes of desk sitting, and 10 minutes of active phone use.
  * Requirement: Zero or at most 1 false trigger recorded during the full 60-minute session.

### 10.5 Code Quality & Tooling
* **Static Analysis:** `ktlint` and `detekt` enforce clean Kotlin code formatting and identify common code smells.
  > [!NOTE]
  > **FE Analogy:** `ktlint` is Prettier for Kotlin; `detekt` is ESLint with TypeScript rules.
* **Compiler Flags:** Enable Kotlin compiler warnings as errors (`allWarningsAsErrors = true`) for production releases.

### 10.6 Build, Sign & Sideload
* **Debug Installation:** Run `./gradlew installDebug` over `adb` to compile and launch the debug variant with live debugging enabled.
* **Release Sideload Build:**
  * Build an optimized APK using `./gradlew assembleRelease`.
  * Sign using a dedicated local release keystore generated via `keytool`:
    ```bash
    keytool -genkey -v -keystore chopchop-release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias chopchop
    ```
  * Install the signed APK directly: `adb install -r app/build/outputs/apk/release/app-release.apk`.
  * *Important: Keep a secure local backup of `chopchop-release.jks` so future app updates can be sideloaded without requiring an uninstall/reinstall cycle.*

### 10.7 Debugging Utilities
* **Logcat Filtering:** Use structured logcat tags (`ChopChop:Gesture`, `ChopChop:Search`, `ChopChop:Service`) with formatted log levels.
* **Layout Inspector:** Inspect Compose recomposition counts and verify that result list items are skipped during recomposition when queries don't modify their content.
* **Compose Previews:** Use `@Preview` annotations to view and design overlay cards, contact rows, and settings toggles inside Android Studio without deploying to a device (analogous to **Storybook**).
* **StrictMode:** Enable Android `StrictMode` in debug builds to catch accidental disk reads or database queries occurring on the main UI thread.

---

## 11. Implementation Milestones

ChopChop Search will be developed in eight thin, verifiable, vertical slices:

* [x] **Milestone 1 — Project Skeleton & Settings Base**
  * Setup Gradle version catalog, Material 3 theme, and basic navigation.
  * *Done When:* App launches to a functional Material 3 settings hub displaying placeholder toggle controls.
* [x] **Milestone 2 — Overlay Activity & App Search Spike**
  * Build the translucent, chrome-free overlay `Activity` and query installed applications.
  * *Done When:* Manually clicking a button in settings opens the translucent overlay, auto-focuses the soft keyboard, and filters installed apps by prefix.
* [x] **Milestone 3 — Pure Kotlin Fuzzy Matcher Engine**
  * Implement the 5-tier fuzzy matching algorithm and scoring weights with comprehensive JUnit tests.
  * *Done When:* 100% of JUnit test suites pass covering exact, acronym, fzf subsequence, and typo tolerance cases.
* [x] **Milestone 4 — Foreground Service & Double Chop Gesture**
  * Implement `ChopChopMotionService`, screen-on/unlocked broadcast gating, and the signature Double Chop detector.
  * *Done When:* Shaking the phone with two downward chops while unlocked launches the search overlay from any app within < 100ms.
* [x] **Milestone 5 — Contacts & File Search Integrations**
  * Add indexed `ContactsContract` and two-tier `MediaStore` / `MANAGE_EXTERNAL_STORAGE` providers with "Load more / Search all files" deep search and `FileProvider` launch actions.
  * *Done When:* Typing a contact name shows call/SMS buttons that launch the dialer, and typing a document name opens the file viewer.
* [x] **Milestone 6 — Wrist Twist Gesture, Sensitivity Calibration & Practice/Recorder Tools**
  * Calibrate Double Chop (knife-angle + 4-phase recoil + stillness reset), implement Double Wrist Twist (4-phase gyro speed + minimum angle + stillness reset), build the Settings interactive practice card, and add the developer sensor-recording CSV export mode.
  * *Done When:* Users can switch between Double Chop and Double Wrist Twist, adjust sensitivity, test motions interactively in the practice card without launching the overlay, and record/export sensor CSV logs.
* [x] **Milestone 7 — Onboarding Wizard & OEM Battery Guidance**
  * Build the step-by-step permission onboarding carousel with deep links to system settings and brand-specific battery guides.
  * *Done When:* Fresh install cleanly walks through all permissions with working settings redirects and graceful degradation if denied.
* [ ] **Milestone 8 — Performance Optimization, Benchmarks & Polish**
  * Integrate window blur, dynamic theming, and run Macrobenchmark tests to guarantee < 100ms first frame and < 350ms keyboard timings.
  * *Done When:* Macrobenchmark tests verify zero dropped frames during typing and the 1-hour soak test logs ≤ 1 false trigger.

---

## 12. Open Questions & Calibration Parameters

The following parameters have been calibrated on physical hardware (Nothing Phone `A065`) during Milestone 6:

1. **Gesture Acceleration, Angular Velocity & Rotation Angle Thresholds (Calibrated):**
   * *Double Chop (`DoubleChopDetector`):* Linear acceleration peak thresholds calibrated to `8.0 m/s²` (High), `11.5 m/s²` (Medium), and `16.0 m/s²` (Low) with knife-edge blade-plane (`X–Y`) and 3D gravity projection, 4-phase second recoil gate, and 160ms stillness reset.
   * *Double Wrist Twist (`WristTwistDetector`):* Gyroscope Y-axis thresholds calibrated to `4.8 / 6.5 / 8.5 rad/s` peak angular velocity paired with `0.32 / 0.45 / 0.60 rad` (`18° / 26° / 34°`) minimum integrated rotation angle per stroke and 150ms stillness reset.
2. **Result Category Caps:**
   * *Baseline:* 4 Apps (row) or 8 Apps (list), 5 Contacts, 8 Files (expandable to 25 via "Load more / Search all files").
3. **Trigger Cooldown Duration:**
   * *Baseline:* 1,500ms.
