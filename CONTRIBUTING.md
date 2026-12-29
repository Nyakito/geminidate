# Contributing to Walk Clock

Thanks for helping! This guide covers building the app, how the code is organised, the rules every change follows, and how to send a pull request.

- [Ways to help](#ways-to-help)
- [Building](#building)
- [Project layout](#project-layout)
- [Design rules](#design-rules)
- [Tuning step detection](#tuning-step-detection)
- [Sending a pull request](#sending-a-pull-request)
- [Releases](#releases)

## Ways to help

- **Bug reports:** say which phone, which Android version, and the steps that cause the problem. Logs help (see below).
- **Step-detection data:** the walking thresholds were tuned on one phone. Logs from other phones are very useful.
- **Code:** bug fixes, reliability on more phone brands, accessibility, and new features that fit the app.
- **Translations:** all text is in `app/src/main/res/values/strings.xml`. Dot-matrix text supports A–Z, 0–9 and a few symbols, so headings in other scripts need glyph work too.

For a bigger feature, **open an issue first**, so we can agree on the approach before you spend time on it.

## Building

You need:

- **JDK 17**
- **Android SDK** with `platforms;android-35`, `build-tools;35.0.0` and `platform-tools`. Android Studio installs these for you; on the command line, use the SDK's `sdkmanager` (or `android sdk install` in recent command-line tools).

Create `local.properties` in the project root (it's git-ignored):

```
sdk.dir=/path/to/Android/Sdk
```

Then:

```bash
./gradlew testDebugUnitTest    # unit tests
./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

To install over USB, turn on Developer options on the phone (tap the build or OS version 7 times), then **USB debugging**. Xiaomi phones also need **Install via USB**.

A debug build is signed with your own debug key, so it can't install over the release APK from GitHub. Uninstall the release first, which also clears its settings.

## Project layout

```
app/src/main/java/com/walkalarm/app/
├── core/            Plain Kotlin, no android.* imports, fully unit-tested
│   ├── AlarmDays.kt     which weekdays ring, next ring time
│   ├── CountdownTimer.kt, Stopwatch.kt, RecentTimers.kt
│   └── KeypadEntry.kt, TimeText.kt
├── AlarmService.kt  Wake alarm: sound, torch, sensor, wake lock
├── AlarmScheduler.kt, AlarmReceiver.kt, AlarmStore.kt
├── RingActivity.kt  "Get up and walk" screen over the lock screen
├── timer/           Timer scheduling, notification, ringing service and screen
├── tabs/            Alarm, Clock, Timer, Stopwatch tabs
└── MainActivity.kt  Tab bar and in-app panels

shared/              Code used by both apps
├── core/            Walking, plain Kotlin with tests (package com.walkalarm.app.core):
│   ├── Tuning.kt        every step and loudness value in one place
│   ├── StepDetector.kt  accelerometer → steps
│   ├── Loudness.kt      volume falls while walking, rises while still
│   └── WalkSession.kt   steps + distance + loudness for one ring
└── ui/              DotMatrixView, DotProgressView, KeypadView, Overlay, plus colours,
                     pills and text styles (resources com.walkalarm.shared.R)

geminidate/          GeminiDate, the companion calendar and tasks app (docs/GEMINIDATE.md)
├── core/            Plain Kotlin, unit-tested: tasks and repeats, agenda, date labels
├── data/            TaskStore (SQLite), PhoneCalendar (the phone's calendars)
├── tabs/            Day, Tasks, the task panel and shared task rows
└── ui/              Motion (transitions and haptics), TickDot, MonthGridView
```

In app code, resources from `shared/` are imported as `import com.walkalarm.shared.R as SharedR` (for example `SharedR.color.white`), because each module has its own `R` class.

The package is `com.walkalarm.app`, from the app's first name. Don't rename it: Android would treat the result as a different app, and updates would stop installing over it.

## Design rules

These keep the app small, private and consistent. Pull requests that break them will be asked to change.

1. **Plain Android framework only.** No AndroidX, Compose or third-party libraries in the app; JUnit is the only dependency, for tests.
2. **No internet, accounts or analytics.** Don't add the `INTERNET` permission.
3. **Logic in `core/`, with tests.** Anything that can be plain Kotlin (maths, state, formatting) goes in `core/` and has unit tests. Android classes stay thin.
4. **The wake alarm has no stop or snooze**, on screen, in the notification or through the volume keys. That's the point of the app. The timer is different: it has a normal Stop button.
5. **The look:**
   - Black background, white text, one red accent (`#D71921`) for live or alerting things only.
   - Numbers and headings use `DotMatrixView`. Labels use monospace capitals with wide letter spacing.
   - Buttons are flat pill outlines (or solid white for the main action), with no shadows or gradients.
   - **No system dialogs, pickers or toasts.** Use an in-app panel through `MainActivity.overlay`, like the set-time and add-city panels.
6. **Reliability first.** Alarms must still ring after a reboot, with the screen off, and when the app was swiped away. If you touch scheduling or services, test those cases on a real phone.
7. **Update the spec.** If behaviour changes, update [docs/SPEC.md](docs/SPEC.md) in the same pull request.

## Tuning step detection

All thresholds are in [`shared/…/core/Tuning.kt`](shared/src/main/java/com/walkalarm/app/core/Tuning.kt). While the wake alarm rings, every counted step is logged:

```bash
adb logcat -s WalkAlarm
```

```
I WalkAlarm: steps=12/77 walking=true loud=0.31
```

To report how it behaves on your phone:

1. Connect the phone and run the command above.
2. Tap **Test: ring in 10 seconds** and walk normally with the phone in your hand or pocket. Count your steps.
3. Open an issue with your phone model, how many steps you took, the log, and where you held the phone.

If you change a threshold, run the unit tests: they simulate normal walking, slow walking, lying still, shaking, picking the phone up and stopping halfway.

## Sending a pull request

1. Fork the repo and create a branch from `main`, named after the change (`fix-dst-reschedule`, `add-home-widget`).
2. Keep each pull request to **one change**. Small pull requests get reviewed faster.
3. Before you push:
   ```bash
   ./gradlew testDebugUnitTest assembleDebug lintDebug
   ```
4. Test on a real phone when you change anything that rings, schedules or shows over the lock screen. The emulator doesn't reproduce battery savers.
5. Write a clear description: what changed, why, the phone and Android version you tested on, and screenshots for UI changes.
6. Commit messages: a short summary line in the imperative ("Fix timer not ringing after reboot"), with details below if needed.

By contributing, you agree that your contribution is licensed under the [GPL-3.0](LICENSE), like the rest of the project.

## Releases

Maintainers publish signed APKs on the [Releases](https://github.com/Nyakito/walk-clock/releases) page:

1. Raise `versionCode` and `versionName` in `app/build.gradle.kts`.
2. `./gradlew assembleRelease`, signed with the project key from `keystore.properties`. That file is never committed.
3. Tag `vX.Y.Z` and attach `WalkClock-X.Y.Z.apk` to a GitHub release with notes on what changed.

Every release must be signed with the same key, or it won't install over the previous version.
