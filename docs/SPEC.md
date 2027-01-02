# O'clock: specification

A Nothing-style clock app for Android: **wake alarm, clock, timer and stopwatch**. It is built for people who struggle to wake up. The wake alarm rings and lights the rear torch until you have walked **50 metres** with the phone, and it has no snooze and no stop button.

> **This is the full specification** the app is built from. If you change how the app behaves, update this file in the same pull request. See [CONTRIBUTING.md](../CONTRIBUTING.md).

---

## Contents

1. [Target](#target)
2. [What it must do](#what-it-must-do)
3. [Look and feel](#look-and-feel)
4. [Screens](#screens)
5. [How to build each part](#how-to-build-each-part)
6. [Permissions](#permissions)
7. [Known limits](#known-limits)
8. [Building and installing](#building-and-installing)
9. [Tuning](#tuning)
10. [Build order](#build-order)
11. [Checklist on the phone](#checklist-on-the-phone)

---

## Target

- Phone: Xiaomi Redmi Note 14 (HyperOS). The debug APK is installed over USB.
- Kotlin, native Android, minSdk 27, targetSdk 35. The app is called **O'clock**; its package stays `com.walkalarm.app` (from when it was Walk Alarm), so updates install over the existing app and keep its settings.
- Plain Android framework APIs only (no AndroidX, no Compose). The only library is JUnit, for the tests.
- No accounts, internet, ads or analytics. The app declares no `INTERNET` permission.

## What it must do

### Wake alarm
The wake alarm has three **styles** ("alarm types" in the app; `AlarmStyle`, stored in `AlarmStore.style`). The setup gate makes you pick one the first time (`AlarmStore.styleChosen`), with nothing preselected; Settings changes it later:
- **Walk** (default): everything below. The distance is 20, 50 or 100 m.
- **Sums**: the alarm stream is forced to full like Walk, no torch. **10 sums** on the keypad (`Sums.COUNT`). Difficulty is **Normal** (two-digit additions, or single-digit multiplications) or **Difficult** (additions up to 99+99, subtractions, or 12–25 × 3–9), stored in `AlarmStore.sumsHard`. Loudness starts at **0.6** and each wrong answer (or volume-key press) adds 0.1, up to 1.0 (`AlarmStyle.sumsLevel`); it does not rise over time. A wrong answer gets a new sum.
- **Gentle**: one of five sounds, `raw/gentle_{chime,marimba,music_box,birds,harp}.ogg` (made by `tools/make_gentle_sounds.py`; `GentleSound`, stored in `AlarmStore.gentleSound`, Chime unless changed). Settings lists them with a ▶ preview. Because Gentle doesn't force the volume, picking it (in setup or Settings) with the alarm volume under 70% shows a "Your alarm is whispering" card (`GentleVolume`) with **Turn it up to 70%**, which raises the alarm stream to 70% rounded up and never lowers it. It fades in from a whisper over 90 s at the phone's own alarm volume; the volume is not forced and the volume keys work normally. **Hold to stop** (1.5 s), or **Snooze** 5, 10 or 15 min. A snooze is a one-off alarm (`ACTION_SNOOZE`) that rings Gentle again and is set again after a reboot. It shows on the Alarm tab, where a tap cancels it.

Every style's stop counts as waking up (GeminiDate's morning brief opens); a snooze doesn't. GeminiDate's walk reminders always ring as a walk.

For Walk:
1. At the set time, ring loudly and turn on the **rear torch**, even if the phone is locked.
2. Keep ringing until I have walked **50 m** carrying the phone. Then stop the sound and turn the torch off.
3. **While I walk, the volume gradually falls. If I stop, it gradually rises again.** Distance already walked is kept.
4. **Both volume buttons make the alarm louder.** Neither can lower it.
5. **No snooze button and no stop button**, on the screen or in the notification. The Back button does nothing while it rings. This applies only to the wake alarm.

### Clock
- Local time in large dot-matrix digits, with seconds and the date.
- A world-clock list. Add a city from an in-app picker that searches all time zones; long-press a city to remove it. Each row shows the city, its time and its offset from local time.

### Timer
- Set hours, minutes and seconds on a dot-matrix keypad: digits shift in from the right, as on a microwave. A value like 90 seconds becomes 1:30.
- The last **5 timers used** show as dot-matrix chips above the keypad, newest first. Tap one to start it at once; long-press to remove it. Starting the same duration again moves it to the front instead of repeating it.
- Start, pause, resume and cancel. While it counts down, an ongoing notification shows the time left and has a Cancel action.
- At zero it rings at the current alarm volume, with no torch. It shows a full-screen "Time's up" screen over the lock screen, counting up the time since it finished. A **Stop** button, on screen and in the notification, ends it. No walking is needed.

### NovaMode
- A **Nova mode** switch on the Timer tab. With it on, Start opens NovaMode instead of a countdown timer:
  - Nothing typed: it counts up from 0.
  - A time typed: **Count up** from it, or **Count down** from it. A countdown reaching zero chimes once, turns red and keeps counting overtime ("+02:10").
- Start first opens a short setup panel:
  - **What is it for**, such as "Training". Earlier names, or a few ideas, are offered as chips. The name heads the Nova screen, the notification and the summary. It can be left empty.
  - **Break length**: 5, 10, 15 or 30 min, or Untimed. The last choice is remembered.
- A timed break **counts down** on the big digits, in grey. At zero it chimes once and posts a heads-up "Break's over · back to Training" with **Resume**. The digits then turn red and count how far over the break has run ("+00:40") until you resume. An untimed break just counts up, with no alert.
- A full-screen **landscape** screen with huge dot-matrix digits and the system bars hidden. Tap the time, or **Break**, to pause for a break: the digits dim, and a break clock and the break count show.
- While NovaMode is on, the **screen doesn't sleep**, even outside the app. Android ignores screen wake locks from apps in the background, so the service adds a 1x1 invisible `TYPE_APPLICATION_OVERLAY` window with `FLAG_KEEP_SCREEN_ON`. That needs **Display over other apps** (`SYSTEM_ALERT_WINDOW`): until it's allowed, the timer shows a red "Keep screen on outside the app: allow ›" link, and the screen stays on only while the Nova screen is open. Android shows its own "displaying over other apps" notice while the window is up. After an app update the service is started again if a session is running. An ongoing notification with a dot-matrix N icon shows the live count, with **Break/Resume** and **End**. Back only leaves the big screen; nothing reopens by itself, and the count goes on in the background.
- **From GeminiDate: one-off wake time.** GeminiDate can set a wake time for one date only, for example tomorrow 05:30 before an early event. It goes through `.link.LinkProvider` (exported, link permission, `call()` methods that check the permission themselves).
  - On that date the one-off replaces the daily alarm, and it rings even if the daily alarm is off or that weekday isn't selected. The daily alarm's time and days never change.
  - The one-off is kept for its whole day, so the daily alarm stays skipped after it rings, and is dropped the day after. The logic is in `core/WakePlan`, with tests.
  - The Alarm tab shows "Tomorrow only: 05:30, from GeminiDate · tap to cancel" under the countdown, and the countdown counts to the real next ring.
- **From GeminiDate:** long-pressing a task there opens NovaMode's setup with the task's title as the name, through `.link.FocusLinkActivity`. That activity is exported, but only to apps holding `com.walkalarm.permission.LINK`. That's a signature permission both apps declare, so only GeminiDate signed with the same key can use it. When that session ends, its focused time is sent back to the task through GeminiDate's provider, and the summary notification says "Added to the task in GeminiDate" if that worked.
- A **NovaMode tile** for Control Centre (Quick Settings). It is lit while a session runs and shows its name, or "Break" during a break. A tap turns NovaMode on or off right there, without opening the app. On, it counts up from 0 with no name (the last break length picked), and the screen is kept awake as usual. Off, it ends the session and posts the summary notification, without the summary screen. If Android won't let the tile start the service, the tap opens the setup instead. A long-press opens O'clock, through `NovaTileLongPress`, which handles `QS_TILE_PREFERENCES`: the Nova screen if a session is running, otherwise the setup. Tested on HyperOS: the tap toggled NovaMode with O'clock in the background (the keep-awake window came and went), and the long-press opened the setup. On Android 13+ the app offers to add the tile once, the first time the Nova mode switch is turned on. Elsewhere it is added by editing Control Centre.
- Turning NovaMode off (End on the screen or the notification, or the Timer tab switch) shows a **summary**: total time on, focused time and breaks, start → end time, and a dot bar of the focused share. It also posts a notification, for example "Training · 1 h 20 min" with "Focused 1 h 10 min · 2 breaks, 10 min 22 s · 09:12 → 10:32" (break time is exact to the second; the other times are rounded down to the minute). Tapping the notification opens the summary again.
- The session survives the app closing, but not a phone restart.

### Stopwatch
- Start, pause, resume, lap and reset. Laps are listed newest first, each with its lap time and total time.
- It keeps counting when the app is closed or swiped from recents. A restart of the phone resets it.

## Look and feel

The style is minimal and monochrome, inspired by Nothing OS. It does not copy Nothing's fonts or assets.
- The launcher icon is a dot-matrix clock face at 10:10 that doubles as the "O" of O'clock, with a red dot for the apostrophe, on black (`tools/make_icon.py` writes `ic_launcher_fg.xml`). The app was called Walk Clock until 1.6.0; its package is still `com.walkalarm.app`, so it updates in place.

- Pure black background (`#000000`), white text, and one red accent (`#D71921`) used only for live and alerting elements.
- **Dot matrix everywhere it matters.** A custom View draws text on a 5×7 grid of round dots, with unlit dots shown faintly. It has digits, capital letters and basic punctuation. It is used for every number (alarm time, clock, timer, stopwatch, metres left) and for screen headings.
- Labels in monospace capitals with wide letter spacing, for example `RING EVERY DAY`.
- Flat outline buttons with pill corners. No shadows, gradients or images.
- The progress bar is a row of dots that fill in, not a solid bar.
- **No system dialogs, pickers or toasts.** Setting the alarm time and picking a city use in-app panels in the same style. The keypad keys are round, outlined, with dot-matrix numbers.
- A round outlined **ⓘ** button at the top right of every tab opens the **About** panel: the app name in dot-matrix, the version (read from the installed app), the developer, the licence, and a **View source code** button that opens the GitHub repository in the browser.
- Bottom tab bar: `ALARM  CLOCK  TIMER  STOPWATCH` in monospace capitals. The active tab is white with a red dot; the others are grey.

## Screens

**Alarm tab**
- Large dot-matrix alarm time, the days it rings in red dot-matrix (`EVERY DAY`, `WEEKDAYS`, `WEEKENDS` or a list like `MON WED FRI`), and an "Alarm on" switch.
- Tapping the time opens the **set-time panel**: the time in dot-matrix, an AM/PM toggle when the phone uses 12-hour time, a row of seven round **day toggles** (Monday first; filled = rings, outline = skipped), a keypad (digits shift in from the right, HH:MM), and Cancel / Set buttons. Set refuses impossible times such as 25:00 or 07:75, and refuses having no days selected.
- Text showing how long until the next ring, or "Alarm off".
- An **Alarm type** card: the chosen style, with its picture, and a red **Change** button that opens Settings.
- "Try it: ring in 10 seconds" button. It uses the same code path as the real alarm, in the chosen style.

### Setup gate
`MainActivity` opens only when every setup step is done; until then `SetupActivity` shows: a welcome, then one step at a time (picture, why it's needed, one button), then **Choose your alarm type** (until one has been picked; the button stays disabled until a pick), then "All set". There is no skip. It's checked again on every resume, so a setting that's lost later (notifications turned off, say) brings the gate back. The ringing screens, NovaMode and the GeminiDate link don't go through the gate. Settings › Phone setup lists every step and its state.

**Clock tab**: big dot-matrix time, seconds, date, then the world-clock list and "+ Add city".

**Timer tab**: the dot-matrix time, recent-timer chips and keypad while setting. While running: the time left, a dotted progress bar, and Pause / Cancel.

**Stopwatch tab**: dot-matrix elapsed time (`MM:SS.cc`, with hours once past an hour), Lap / Reset and Start / Pause, then the lap list.

**Timer ringing screen** (over the lock screen): "TIME'S UP" in dot-matrix, the time since it finished, and a big Stop button.

**Wake alarm ringing screen** (shown over the lock screen, and turns the display on)
- "Get up and walk" when still, "Keep walking" when moving.
- Metres left in large dot-matrix digits (whole metres, one decimal for the last 10 m), with a dotted progress bar of 25 dots, one per 2 m.
- After 50 m: "Good morning!", then it closes after 4 seconds.
- **Morning brief:** on the way out, it opens GeminiDate's morning brief (`Link.ACTION_BRIEF`), if GeminiDate is installed and signed with the same key. The service records when the walk finished (`walkDoneAt`). That way, if the screen went off during the walk, the brief still opens when the ringing screen comes back, as long as it's within 5 minutes. It opens once per alarm. The test ring opens it too.

## How to build each part

### Measuring 50 m
- Don't use GPS: indoors it is too inaccurate, and it needs a location permission.
- Don't rely on `TYPE_STEP_COUNTER` or `TYPE_STEP_DETECTOR`: many phones report nothing until several steps have passed, and each confirmation after a pause would lose steps.
- Detect steps from `TYPE_ACCELEROMETER` at `SENSOR_DELAY_GAME`, using the event timestamp (`event.timestamp`, in ns), not the wall clock. Assume 0.65 m per step, so **77 steps = 50 m** (rounded up).

Starting values, to be tuned on the phone:

| Setting | Value |
|---|---|
| Signal | acceleration magnitude minus gravity, where gravity is a 1 s low-pass seeded from the first sample. Then smooth over 0.05 s. |
| Step peak | rises above 0.8 m/s², and must drop below 0.1 before the next one |
| Time between steps | 280 to 1500 ms |
| Rhythm | each gap is 0.55 to 1.8 times the previous gap |
| Confirmation | 3 rhythmic steps in a row, then count all 3. After that, each further rhythmic step counts on its own. |
| Shaking | above 12 m/s², or steps closer than 280 ms: reset the streak and count nothing |
| Streak break | a gap over 1500 ms or a break in rhythm starts a new streak |
| "Stopped walking" | no confirmed step for 1.3 s |

Note: 1.3 s is shorter than the 1.5 s longest step gap, so very slow walking may flicker to "stopped". This is acceptable: the distance is kept.

### Volume
- Play a looping, harsh alarm sound bundled in the app (`res/raw`), with `USAGE_ALARM`.
- Hold `STREAM_ALARM` at maximum, and control loudness with `MediaPlayer.setVolume`.
- Save my original alarm volume before raising it, and only if it isn't already ringing. Restore it at the end.
- Loudness runs from 0 to 1 and starts at 0.6. While walking it falls 0.20 per second, down to 0.08. While still it rises 0.12 per second, up to 1.0. Update every 100 ms.
- Pass `level * level` to the player, so the change sounds gradual.
- On the ringing screen, intercept volume up, down and mute in `dispatchKeyEvent` and consume both the press and the release. Each press adds 0.2, capped at 1.0; held keys don't repeat. (Sums: each press adds 0.1, like a wrong answer.)
- Outside that screen: every 100 ms, if the alarm stream was lowered, put it back to maximum and add 0.2.
- Go silent during a phone call, which could be an emergency, then resume. Detect calls by polling `AudioManager.mode` (`MODE_RINGTONE`, `MODE_IN_CALL`, `MODE_IN_COMMUNICATION`) in the 100 ms tick, so no phone permission is needed.

### Torch
- Use `CameraManager.setTorchMode` on the rear camera that has a flash. This needs no camera permission.
- Register a `TorchCallback` and turn the torch back on if something switches it off while ringing.
- A missing or busy torch must not stop the alarm from ringing.

### Ringing reliably
- Schedule with `AlarmManager.setAlarmClock`.
- When the alarm fires, work out the next ring from the stored hour and minute, not "now + 24 h", so daylight-saving changes don't shift it.
- Each time it fires, schedule the next ring on the next selected day (every day by default). With "Alarm on" off, no alarm is scheduled.
- The test alarm uses its own request code and doesn't change the daily alarm.
- Use `USE_EXACT_ALARM` on Android 13+, and `SCHEDULE_EXACT_ALARM` with `maxSdkVersion="32"`.
- The alarm receiver starts a foreground service (type `mediaPlayback`) that owns the sound, torch and sensor, and holds a partial wake lock. A second fire of the wake alarm while it is already ringing is ignored. Opening the app while it rings goes straight back to the ringing screen.
- The service posts a high-priority alarm notification with a full-screen intent that opens the ringing screen. Use `FOREGROUND_SERVICE_IMMEDIATE`, so Android 12+ shows it without delay.
- Reschedule after a reboot (including before the first unlock), app update, clock change or time zone change.
- **GeminiDate walk reminders.** GeminiDate hands over one occurrence of each walk reminder (id, time, title) through the link provider (`setWalkReminder`, `cancelWalkReminder`). They're kept in device-protected storage (`core/WalkReminders`, with tests), and each gets its own `setAlarmClock` alarm. Times more than a minute in the past are refused.
  - It rings through the same service and ringing screen: "REMINDER", the title, and **30 m** to walk instead of 50 (the dot bar keeps 2 m a dot). It doesn't open the morning brief.
  - When it starts ringing, O'clock tells GeminiDate (`walkRang`), which moves the reminder on and hands over the next time for a repeating one. When it's walked off, O'clock tells GeminiDate (`walkDone`), which finishes it and ticks its task.
  - A reminder that comes while something is already ringing rings a minute later. If the wake alarm comes during a reminder, the reminder counts as done and the ring becomes the wake alarm (50 m, from the start).
  - A restart mid-reminder rings it again as a reminder. Reminders missed while the phone was off ring once after it starts, if they're less than 12 hours late; older ones are dropped.

### Timer
- Keep the timer state in storage (end time while running, time left while paused), so the tab rebuilds itself after the app is closed.
- Schedule the end with `AlarmManager.setExactAndAllowWhileIdle(ELAPSED_REALTIME_WAKEUP)`, not `setAlarmClock`, so the timer doesn't show as the lock screen's next alarm. Use its own request codes.
- When it fires, a separate receiver starts a separate foreground service (type `mediaPlayback`) with its own notification channel. It plays the bundled sound with `USAGE_ALARM` and never changes or saves the alarm volume, so it can't disturb the wake alarm.
- After a reboot, reschedule from the stored end time, or ring at once if it has passed.

### Stopwatch
- Pure Kotlin model with an injected clock. Store the `elapsedRealtime` start and the time accumulated before it, plus the laps.
- Update the display about 30 times a second, only while the tab is visible.

## Permissions

Declare: `USE_EXACT_ALARM`, `SCHEDULE_EXACT_ALARM`, `USE_FULL_SCREEN_INTENT`, `POST_NOTIFICATIONS`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `RECEIVE_BOOT_COMPLETED`, `WAKE_LOCK`; for NovaMode, `FOREGROUND_SERVICE_SPECIAL_USE` and `SYSTEM_ALERT_WINDOW`.

Also `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, for the setup gate's battery step.

The setup gate opens the right settings page for each of these (`PhoneSetup.Step`):
- Notifications (a runtime request on Android 13+), and full-screen alarms on Android 14+
- Exact alarms, on Android 12 and 12L only (`USE_EXACT_ALARM` covers 13+)
- Display over other apps (lets the ringing screen start from the background, and NovaMode keep the screen on)
- Battery set to **No restrictions** (the system's own question; on Xiaomi, its battery page)
- On Xiaomi, Redmi and POCO only: **Autostart**, and **Show on Lock screen** with **Display pop-up windows while running in the background**. These can't be checked, so they count as done once opened.

If a Xiaomi settings page can't be opened, fall back to the app's normal info page.

## Known limits

- It counts steps, so it can't prove I moved 50 m in a straight line. Walking on the spot may count.
- Android doesn't let a normal app block switching the phone off or force-stopping the app. Don't try to.
- Force-stopping the app (or clearing it with "Clean all" on some Xiaomi builds without Autostart) cancels its alarms until it is opened again.

## Building and installing

### Requirements
- JDK 17
- Android SDK with `platforms;android-35`, `build-tools;35.0.0` and `platform-tools`
- The project's Gradle wrapper, Gradle 8.11.1 (no global Gradle needed)
- Android Gradle Plugin 8.7.3 and Kotlin 2.0.21, which the build downloads itself

No root access is needed. JDK 17 can be unpacked from a Temurin tarball (for example into `~/.local/share/`). The Android command-line tools go in `~/Android/Sdk/cmdline-tools/latest/`. Recent releases replace `sdkmanager` with `android sdk`:

```bash
~/Android/Sdk/cmdline-tools/latest/bin/android --sdk=$HOME/Android/Sdk \
  sdk install platform-tools "platforms;android-35" "build-tools;35.0.0"
```

`local.properties` (not committed) points at the SDK:

```
sdk.dir=/home/<you>/Android/Sdk
```

### Commands

```bash
export JAVA_HOME=/path/to/jdk-17
./gradlew testDebugUnitTest      # unit tests for step detection and loudness
./gradlew assembleDebug          # builds app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

### Turning on USB debugging (Xiaomi / HyperOS)
1. Settings → About phone → tap **OS version** 7 times to unlock Developer options.
2. Settings → Additional settings → Developer options:
   - **USB debugging**: on
   - **Install via USB**: on (needs a signed-in Mi account and a SIM)
   - **USB debugging (Security settings)**: on, if installing still fails
3. Connect the cable, accept the "Allow USB debugging?" prompt on the phone, then check with `adb devices`.

On Linux, if `adb devices` shows `no permissions`, add a udev rule for the phone or run `adb kill-server` and retry.

## Tuning

All distance, step and loudness values live in one place: `shared/src/main/java/com/walkalarm/app/core/Tuning.kt`. Change them there, re-run the tests, and reinstall.

While ringing, each counted step is logged. Watch it over USB with:

```bash
adb logcat -s WalkAlarm
```

## Build order

1. Check that JDK 17+ and the Android SDK are installed. If not, install or guide me through it.
2. Create the project. Keep step detection, loudness, alarm days, timer, stopwatch, keypad entry and time formatting in plain Kotlin classes (`core/`), with no `android.*` imports.
3. Unit test those classes: normal walking, slow walking, lying still, shaking, picking the phone up, and stopping halfway; timer pause and resume; stopwatch laps; next ring with days switched off, and across daylight saving; keypad normalising; rounding at the edges.
4. Build the services, scheduling, the four tabs and the two ringing screens.
5. Run the tests and `./gradlew assembleDebug`, and fix any errors.
6. Install with `adb install -r app/build/outputs/apk/debug/app-debug.apk`.
7. Go through the checklist below and tune the step values if needed.

## Checklist on the phone

- [ ] Rings with the phone locked and the screen off
- [ ] Rear torch comes on and stays on
- [ ] Both volume buttons make it louder
- [ ] Gets quieter while walking and louder after stopping
- [ ] Stops, with the torch off, after about 50 m
- [ ] Shaking the phone in bed doesn't stop it
- [ ] No snooze or stop button, and Back does nothing
- [ ] Still rings after being closed from recent apps, after a restart, and overnight
- [ ] Set-time panel: keypad works, impossible times refused, AM/PM in 12-hour mode
- [ ] Days: switched-off days are skipped, and "Rings in" counts to the next selected day
- [ ] Clock: time and date right; a world city can be added and removed
- [ ] Timer: a 10 s timer rings with the phone locked, and Stop ends it
- [ ] Timer: recent timers appear (up to 5), start with one tap, and long-press removes one
- [ ] Timer: a 2 min timer rings on time with the screen off
- [ ] Stopwatch: laps work, and it keeps counting after being swiped from recents
