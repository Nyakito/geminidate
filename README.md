# O'clock

*Formerly Walk Clock.*

**An Android alarm clock that gets you up, your way.** By default the wake alarm rings and turns on the torch until you've walked **50 metres** with your phone, with no snooze and no stop button. If that's too much, pick another alarm type: solve sums, or a gentle sound that fades in. You choose one when you first open the app, and can change it any time in Settings. O'clock also has a world clock, a timer and a stopwatch, in a black-and-white dot-matrix style with rounded cards and one red accent.

<p align="center">
  <img src="docs/screenshots/alarm.png" width="22%" alt="The Alarm tab: the wake time, the days it rings, and the chosen alarm type" />
  <img src="docs/screenshots/settings.png" width="22%" alt="Settings: choose Walk, Sums or Gentle, and fine-tune it" />
  <img src="docs/screenshots/ringing.png" width="22%" alt="A Gentle alarm ringing: hold to stop, or snooze" />
  <img src="docs/screenshots/setup.png" width="22%" alt="Setup, one step at a time, before the app opens" />
</p>

The companion app **[GeminiDate](https://github.com/Nyakito/geminidate)** adds a calendar, tasks and reminders that work with your alarm.

## Features

**Wake alarm**: choose how it wakes you in **Settings** (the round button at the top right). The Alarm tab shows your choice; tap it to change it.

| Style | How it rings | How it stops |
|---|---|---|
| **Walk** (default) | Loud, torch on | Walk 20, 50 or 100 m (you choose). No snooze. |
| **Sums** | No torch. Starts at 60% volume and gets louder with every wrong answer, up to full after four | Solve 10 sums on the keypad. Pick **Normal** (additions and times tables) or **Difficult** (bigger additions, subtractions and two-digit times tables). A wrong answer gets a new sum. |
| **Gentle** | A soft sound that fades in over 90 seconds, at your phone's alarm volume. Pick one of five: Chime, Marimba, Music box, Birdsong or Harp (tap ▶ in Settings to hear it). If your alarm volume is under 70%, the app tells you, and one tap turns it up | Hold **Stop** for a moment, or **Snooze** for 5, 10 or 15 minutes. |

Walk, in more detail:
- Rings loudly and lights the rear torch, even when the phone is locked.
- Stops only after you've walked the distance (50 m is about 77 steps). Steps come from the accelerometer, so it works indoors without GPS.
- It gets quieter while you walk and louder again if you stop. The distance you've already walked is kept.
- Both volume buttons make it louder; neither makes it quieter (Walk and Sums). Back does nothing.
- Shaking the phone in bed doesn't count as walking.
- Choose which days it rings, for example weekdays only.
- Goes silent during a phone call, then resumes.
- GeminiDate's walk reminders always ring as a short walk, whatever style you pick.

**Clock**: big dot-matrix time with seconds and the date, plus world clocks for any city.

**Timer**: keypad entry (type `9` `0` for 1:30), pause and resume, and a countdown notification. Your 5 most recent timers start with one tap. When it's done it shows "Time's up" over the lock screen with a normal Stop button.

**NovaMode**: switch it on in the timer for studying or chores. Name what it's for ("Training") and pick a break length. A big landscape counter counts up from 0, or up or down from a time you set. Tap it for a break, which counts down and tells you when it's over. It keeps the screen awake (allow **Display over other apps** when the timer asks, so this works outside the app too) and keeps counting in the background with a notification, and when you turn it off it shows a summary and a notification of how long you spent ("Training · 1 h 20 min"). Add the **NovaMode** tile to Control Centre: a tap turns it on or off without opening the app, and a long-press opens it.

**Stopwatch**: laps, with the slowest lap marked. It keeps running if you close the app.

**About**: tap **ⓘ** at the top right to see the version, the developer and a link to this source code.

**Private by design**: no internet permission, no accounts, ads or analytics. Nothing leaves your phone.

## Install

You need an Android phone running **Android 8.1 or newer**.

1. On your phone, open the [latest release](https://github.com/Nyakito/walk-clock/releases/latest) and download `OClock-<version>.apk` (for example `OClock-1.6.0.apk`; releases before 1.6.0 are `WalkClock-<version>.apk`).
2. Open the downloaded file. Android will ask you to allow installs from your browser or file manager ("Install unknown apps"). Allow it, then tap **Install**.
3. Open **O'clock**. Before the app opens, it walks you through what the alarm needs from your phone, one step at a time: notifications, full-screen alarms, display over other apps, and battery with no restrictions (plus two Xiaomi pages on Xiaomi phones). You can't skip a step, so the alarm can't silently fail. Last, you choose your alarm type: nothing is picked for you. If you later turn one of them off, the steps come back the next time you open the app. **Settings › Phone setup** shows them all again.
4. Fine-tune your alarm type in **Settings** if you like, then tap **Try it: ring in 10 seconds**, lock the phone, and turn it off.

> **Xiaomi, Redmi and POCO phones (HyperOS / MIUI)** need extra permissions, or the alarm may not ring when the phone is locked. Setup takes you to each page: **Autostart**, **Show on Lock screen**, **Display pop-up windows while running in the background**, and Battery set to **No restrictions**. Other brands with strict battery savers (Samsung, OnePlus, Huawei) may need similar settings; see [dontkillmyapp.com](https://dontkillmyapp.com).

**Updating:** install the new APK over the old one. Your settings are kept.

## Known limits

- It counts steps, so walking on the spot also counts.
- Android doesn't let any app block switching the phone off. If you switch it off or force-stop the app, the alarm won't ring, though a ring in progress resumes after a restart.

## Contributing

Contributions are welcome, from bug reports to new features. There are several ways to help:

| You can… | How |
|---|---|
| **Report a bug** | [Open a bug report](../../issues/new?template=bug_report.md) with your phone model, Android version and what happened. |
| **Help tune step detection** | If it stops too early or too late on your phone, [share a step report](../../issues/new?template=step_tuning.md) ([how](CONTRIBUTING.md#tuning-step-detection)). Data from different phones makes it better for everyone. |
| **Suggest a feature** | [Open a feature request](../../issues/new?template=feature_request.md) and describe what you'd use it for. |
| **Fix or build something** | Pick an issue, or propose one first, then send a pull request. See below. |
| **Test on your phone** | Run through the [phone checklist](docs/SPEC.md#checklist-on-the-phone) and report what fails. |

### Making a change, step by step

1. **Fork** this repository and clone your fork.
2. **Set up** JDK 17 and the Android SDK (platform 35). See [Building](CONTRIBUTING.md#building).
3. **Create a branch:** `git checkout -b fix-timer-notification`.
4. **Make your change.** Keep logic in plain Kotlin in `core/`, with unit tests, and follow the design rules in [CONTRIBUTING.md](CONTRIBUTING.md#design-rules).
5. **Check it:** `./gradlew testDebugUnitTest assembleDebug`, then install it on a phone and try it.
6. **Open a pull request** that says what you changed, why, and which phone you tested on. If it changes behaviour, update [docs/SPEC.md](docs/SPEC.md) too.

The full guide is in [**CONTRIBUTING.md**](CONTRIBUTING.md). The complete specification is in [docs/SPEC.md](docs/SPEC.md).

## License

O'clock is free software under the [GNU General Public License v3.0](LICENSE). You may use, study, share and modify it. If you distribute a modified version, you must also publish its source under the GPL.

The app uses the [Space Grotesk](https://github.com/floriankarsten/space-grotesk) and [Doto](https://github.com/oliverlalan/Doto) fonts, both under the [SIL Open Font License 1.1](https://openfontlicense.org).
