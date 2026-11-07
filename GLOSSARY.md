# ChopChop Search

Hands-free Android Spotlight search launched by physical motion gestures over apps, system settings, contacts, and files.

## Language

### Motion & Gestures

**Motion Session**:
The active gesture-listening lifecycle that classifies physical hand motions into search launches or practice telemetry while enforcing lock, call, cooldown, and overlay visibility gates.
_Avoid_: Motion service, sensor manager, gesture listener

**Double Chop**:
A deliberate two-stroke downward-and-recoil hand motion in the phone's blade plane aligned with gravity.
_Avoid_: Shake, flick

**Double Wrist Twist**:
A deliberate two-stroke bidirectional axial roll around the phone's longitudinal axis.
_Avoid_: Flip, tilt

**Practice Mode**:
An interactive calibration state where detected gestures emit live magnitude readings and haptic confirmation without launching the search overlay.
_Avoid_: Test mode, debug mode

**Sensor Trace**:
A timestamped recording of raw accelerometer and gyroscope samples captured for offline gesture replay and calibration.
_Avoid_: Sensor dump, log file

### Search & Ranking

**Search Catalog**:
The live in-memory index of launchable apps, validated system settings, device contacts, and hot storage files maintained for instant search and direct item activation.
_Avoid_: Repository bundle, data source manager

**Search Snapshot**:
The ranked outcome of evaluating a query across all enabled categories, producing either zero-state quick lists or ranked category matches, hero matches, and the recommended active category.
_Avoid_: Search payload, filter bundle

**Zero-State Quick List**:
The up-to-four frequent or recent items shown for an enabled category before the user types a query.
_Avoid_: Empty state, placeholder list

**Hero Match**:
The single highest-confidence result highlighted at the top of a category page and activated by the keyboard Go action.
_Avoid_: Featured card, banner result

**App Usage Telemetry**:
The locally recorded launch frequency and recency timestamps per package used to rank zero-state quick lists and boost search matches.
_Avoid_: Usage logs, analytics, app tracking

### Overlay Interaction

**Category Auto-Jump**:
The automatic category page switch triggered after a brief typing pause when no manual category lock is active and the current page is either the default category or empty.
_Avoid_: Tab redirect, smart tab switch

**Manual Category Lock**:
A user-initiated category selection via pill tap or page swipe that suppresses automatic category jumps until the query is cleared or that category is disabled.
_Avoid_: Manual override flag, sticky tab

### Readiness & Control Center

**Readiness Status**:
The combined evaluation of required permissions (overlay and foreground notification) and optional capabilities (battery exemption, contacts, and all-files access) that governs onboarding completion and degradation warnings.
_Avoid_: Permission flags, setup checklist

**Degradation Warning**:
A user-visible notice explaining which search category or background guarantee is currently limited by a missing permission or battery exemption.
_Avoid_: Error banner, permission alert


