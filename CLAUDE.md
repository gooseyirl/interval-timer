# CLAUDE.md

## Project

Interval Timer: Paul's personal Android interval timer (not on the stores yet).
Set an interval (min:sec, 5 s steps, hold +/- to repeat) and a number of sets
(1 to 99), remembered in prefs. Start runs a 3-2-1 countdown, then the sets back
to back. Each interval end: one beep + one buzz. The last one: triple beep +
triple buzz. Portrait only (Paul's call), `configChanges` so nothing restarts.
The screen stays on during a run; leaving the app (home, power button) pauses
the run (`onStop`), and Back or Stop asks before ending it.

- Package `com.gooseco.intervaltimer`, app under `android/`. AGP 9.5.3 with
  built-in Kotlin 2.4.21, Gradle 9.9.3, compileSdk 37, targetSdk 36, minSdk 26.
  Views + ViewBinding, no Compose.
- `IntervalTimer.kt` the rules, pure Kotlin, tested in `IntervalTimerTest`. All
  times come from the active time since Start on `SystemClock.elapsedRealtime`,
  so there is no drift, and a late tick fires at most one event.
- `Feedback.kt` beeps (sine WAVs made at runtime into the cache, SoundPool,
  media volume) and buzzes (alarm usage, so they work with touch vibration off).
- `MainActivity.kt` both screens, ticking every 50 ms.

## Build and test

```bash
cd android
./gradlew testDebugUnitTest
./gradlew assembleRelease
```

Cloud sessions can't reach dl.google.com, so use the workflows: `Android build
check` (build + tests), `Test APK` (publishes the "Test build" pre-release,
`-PtestBuild=true`: `com.gooseco.intervaltimer.test`, "Interval Timer Test",
signed with a test key cached in Actions) and `Release launch check` (runs a
5 s x 2 timer on the R8 build in an emulator, `.github/scripts/app_launch_steps.sh`
taps by button text, so keep it in step when labels change). Never commit keys.
