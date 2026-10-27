# ChopChop Search – Code Review Report (Updated)

> **Status Update:**
> - **Removed by Design:** All between-gesture cooldown items (`1.5s cooldown` in `DoubleChopDetector`, `WristTwistDetector`, and `ChopChopMotionService`) have been removed from this report and the spec. Cooldowns made rapid close-and-reopen interactions feel unresponsive.
> - **Already Fixed in Codebase:**
>   - **[Fixed]** `#1` Android 10–13 launch crash (`FOREGROUND_SERVICE_TYPE_SPECIAL_USE` guarded on `UPSIDE_DOWN_CAKE` in `ChopChopMotionService.kt:128`).
>   - **[Fixed]** `#3` & `#4` Practice mode battery drain & stuck state (`shouldListen = isInteractive && isUnlocked` in `ChopChopMotionService.kt:170` and `setPracticeMode(false)` in `MainActivity.kt:55`).
>   - **[Fixed]** `#6` Word-start prefix matching (`"chr"` → `"Google Chrome"` now matches Tier 1 in `FuzzyMatcher.kt:48-56`).
>   - **[Fixed]** `#8` Stale dismiss event closing reopened overlay (`replay = 0` in `OverlayViewModel.kt:98`).

---

## Remaining Issues to Fix (Grouped by Real-World Impact)

### Priority 1: Security, Privacy & Crashes (Fix First)

| # | Where | What's Wrong (Layman Terms) | Real-World Depth & Effect |
|---|-------|-----------------------------|---------------------------|
| **1** | `AndroidManifest.xml:60` | Search popup window (`OverlayActivity`) is marked public (`exported="true"`). | **High / Security:** Any other app on your phone can secretly pop open your ChopChop search screen whenever it wants. Flipping it to `false` locks it to ChopChop only. |
| **2** | `file_paths.xml:4` | File-sharing rules expose the app's entire private storage folder (`files-path path="."`). | **High / Privacy:** Only the temporary CSV cache folder needs to be shareable. Leaving internal files open is an unnecessary privacy risk when sharing recordings. |
| **3** | `DeviceFileRepository.kt:351` | Opening a file falls back to an old Android file link (`Uri.fromFile`) if `FileProvider` misses a path. | **Medium / Crash:** Tapping certain files in search results will crash the search popup instead of opening the file. |
| **4** | `ChopChopMotionService.kt:116` | Screen lock/unlock listener uses an older Android registration call (`registerReceiver`). | **Medium / Crash:** On Android 14+, registering internal broadcasts without the `RECEIVER_NOT_EXPORTED` flag can crash or get blocked by strict system checks. |

---

### Priority 2: Gesture Reliability & Feel

| # | Where | What's Wrong (Layman Terms) | Real-World Depth & Effect |
|---|-------|-----------------------------|---------------------------|
| **5** | `WristTwistDetector.kt:141-156` | Wrist twist checks if the **entire phone** is still before timing out a half-twist, instead of only checking if you stopped **twisting**. | **High / False Triggers:** If you twist your wrist once while walking, your normal walking motion keeps the timer alive forever—so a random turn seconds later can falsely open search. |
| **6** | `WristTwistDetector.kt:88, 207` | After a wrist-twist resets, the first motion reading assumes twice as much time passed (`40 ms` instead of `20 ms`). | **Medium / False Triggers:** The very first movement after a reset counts double, making wrist-twist slightly too eager to fire on sudden hand movements. |
| **7** | `ChopChopMotionService.kt:157-205` | Settings changes (switching gesture or sensitivity) happen on the UI thread while the motion sensor runs on a background thread, and queued events after screen-off aren't ignored. | **Medium / Glitch:** Changing sensitivity in Settings while moving the phone can cause a brief glitch, and a chop right as you lock your screen can still fire a split-second later. |
| **8** | `ChopChopMotionService.kt:232, 285` | Practice Mode bar assumes the phone is held straight upright (`event.values[1] - 9.81f`) and phone vibrates even if search is suppressed (e.g. during a phone call). | **Low-Medium / Polish:** If you hold the phone sideways in Practice Mode, the live progress bar barely moves even when your chop succeeds. Also, chopping during a phone call still buzzes your hand. |
| **9** | `ChopChopMotionService.kt:428` | Turning on Practice Mode doesn't wake up the sensors if they were paused. | **Low / Polish:** If the service had paused sensors, flipping the Practice Mode switch won't show live readings until sensors re-register. |

---

### Priority 3: Search Ranking, Contacts & Typing Smoothness

| # | Where | What's Wrong (Layman Terms) | Real-World Depth & Effect |
|---|-------|-----------------------------|---------------------------|
| **10** | `FuzzyMatcher.kt:75-111` | The search engine checks for "1-letter typos" **before** checking "in-order abbreviations" (like typing `"gchr"` for `"Google Chrome"`). | **Medium / Search Quality:** Good abbreviation matches get treated as weak typo guesses and sink below worse results. |
| **11** | `DeviceContactsRepository.kt:176, 189` | Calling or texting a contact encodes the `+` sign in international numbers (`+1...` or `+966...`) as `%2B`. | **High / Broken Action:** Tapping Call or SMS on any contact saved with a `+` country code can fail or dial a mangled number. |
| **12** | `OverlayActivity.kt:181-184` | Locking your phone while the search popup is open leaves the search popup alive in the background (`onPause` instead of `finish()`). | **Medium / Annoyance:** When you unlock your phone later, the old search box is still sitting on top of your screen instead of closing automatically when you locked the phone. |
| **13** | `OverlayViewModel.kt:150-151` & `OverlayScreen.kt:108, 391` | Every letter you type ranks all apps **twice** (once for the list, once for Top Hit) and redraws app icons on the main screen thread. | **Medium / Stutter:** Typing fast on a phone with 150+ apps can cause micro-stutters on the keyboard. |
| **14** | `FileSearchFilter.kt:48-55` | File search takes a shortcut after finding 3 basic matches and skips word-start or acronym matches. | **Low-Medium / Search Quality:** Searching for a file by the second word in its name may miss the file if 3 other files happen to contain those letters anywhere. |
| **15** | `DeviceContactsRepository.kt:42` & `DeviceFileRepository.kt:52` | When you add a new contact or download a file, the app marks its list "outdated" (`isDirty = true`), which only refreshes the next time you open the overlay (`onResume`). | **Low / Minor:** New files/contacts update as soon as you reopen the search overlay, though not mid-search while the overlay is already open. |

---

### Priority 4: Settings & Setup Polish

| # | Where | What's Wrong (Layman Terms) | Real-World Depth & Effect |
|---|-------|-----------------------------|---------------------------|
| **16** | `SettingsViewModel.kt:20, 36` | On app launch, `isLoading` starts as `false` before saved settings finish loading from disk. | **Medium / Visual Glitch:** Every time you open the ChopChop app from scratch, the Setup Wizard flashes on screen for a split second before jumping to Settings. |
| **17** | `SettingsScreen.kt:290, 609, 685` | 1) "Grant Permissions" warning button always opens the Overlay screen even if the missing permission is Battery or Contacts.<br>2) "Record CSV" button is always visible instead of hidden behind 7 taps on the footer.<br>3) Search Categories use square checkboxes instead of pill switches. | **Low / UI Polish:** Small visual and navigation rough edges in the Settings screen. |
| **18** | `MainActivity.kt:124, 249` | On Android 10 phones (the oldest supported version), file permission is assumed true without asking for `READ_EXTERNAL_STORAGE`. | **Low (Only affects Android 10):** No effect on Android 11+ (including your phone), but Android 10 devices wouldn't be prompted for file access. |
| **19** | `app/build.gradle.kts:24` | Release build shrinking (`isMinifyEnabled`) is off. | **Low (Only affects final release APK):** Debug builds on your phone aren't affected, but turning it on before publishing makes the final app smaller and faster. |
