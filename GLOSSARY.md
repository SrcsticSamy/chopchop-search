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
