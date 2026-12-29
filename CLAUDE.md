# CLAUDE.md

## Project

Interval Timer: Paul's personal Android interval timer (not on the stores yet).
Set an interval (one +/- stepper: 5 s steps to 1 min, 15 s to 5 min, then 30 s, `stepTime`; hold to repeat) and a number of sets
(1 to 99) and an optional rest between sets (Off or up to 10 min, same steps;
Paul asked for it as an option, e.g. 10 s on / 5 s off), all remembered in
prefs. Start runs a 3-2-1 countdown, then the sets (back to back when rest is
off, never a rest after the last set). Each interval end: one beep + one buzz.
Rest end: the "go" beep + buzz. The last one: triple beep + triple buzz. Portrait only (Paul's call), `configChanges` so nothing restarts.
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

Cloud sessions can't reach dl.google.com, so use the workflows. It has Paul's
standard Android pipeline set (see `.github/PIPELINES.md`; shared files are
identical across his app repos, per-app values in `.github/app.env`; the iOS
workflows come with an iOS port):

- `Android build check` (build + tests), `Test APK` (the "Test build"
  pre-release, `-PtestBuild=true`: `com.gooseco.intervaltimer.test`, "Interval
  Timer Test", test key cached in Actions)
- `Release launch check`: runs a 30 s x 2 timer with a 10 s rest on the R8 build in an emulator.
  `.github/scripts/app_launch_steps.sh` taps by button text and content
  description, so keep it in step when labels change
- `Screenshots` / `Store screenshots`: debug demo scenes from `Demo.kt`
  (`--es demo <scene>`), store set committed to `android/play/screenshots/phone/`
- `Release to Google Play`, `Promote to production`, `Update Play store
  listing` (text in `android/play/listing/en-GB/`), `Pull store listings`.
  Setup in `.github/PLAY_RELEASE_SETUP.md`. Bump `versionCode`/`versionName`
  in `android/app/build.gradle.kts` before each release. Never commit keys.

Regenerate the Play icon and feature graphic with
`node tools/make_store_graphics.js android/play` (Playwright).
