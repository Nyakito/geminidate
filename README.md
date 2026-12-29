# GeminiDate and Walk Clock

Two Android apps that work together, in the same black-and-white dot-matrix style:

- **GeminiDate**: your calendar, tasks, reminders and notes in one place.
- **Walk Clock**: an alarm clock you can't sleep through. You stop it by walking 50 metres.

<p align="center">
  <a href="https://github.com/Nyakito/geminidate/releases/latest"><b>⬇ Download GeminiDate</b></a>
  &nbsp;·&nbsp;
  <a href="https://github.com/Nyakito/walk-clock/releases/latest"><b>⬇ Download Walk Clock</b></a>
</p>

> **Install both.** GeminiDate works on its own, but walk reminders, the morning brief, focus time and wake times from your calendar need Walk Clock.

---

## GeminiDate

**Your calendar, tasks, reminders and notes in one place.** It shows the calendars already on your phone (Google, Samsung, Outlook), with no account of its own.

<p align="center">
  <img src="docs/screenshots/geminidate/day.png" width="22%" alt="Day view" />
  <img src="docs/screenshots/geminidate/month.png" width="22%" alt="Month grid" />
  <img src="docs/screenshots/geminidate/tasks.png" width="22%" alt="Tasks tab" />
  <img src="docs/screenshots/geminidate/reminders.png" width="22%" alt="Reminders tab" />
</p>

### Features

- **Day:** the day's events and tasks. Swipe to change day; tap the heading for the month grid.
- **Tasks:** type `rent 1st jan`, `gym every mon` or `dentist fri 3pm` and the date and repeat are understood.
- **Reminders:** a sound for each kind, with Done and Snooze. A walking reminder can ring until you've walked 30 m.
- **Plan your day:** at bedtime (22:00 by default) tomorrow's list opens with **Wake up on time** written in first. After Walk Clock's morning alarm the list comes up on screen, and a few friendly pop-ups remind you of open tasks.
- **With Walk Clock:** an earlier alarm when your day starts early, a NovaMode focus timer from a task, and a morning brief after the wake-up walk.
- **Private:** no internet permission, no accounts, ads or analytics.

### Install GeminiDate

You need **Android 8.1 or newer**.

1. Install **Walk Clock** first (see [below](#install-walk-clock)).
2. Download `GeminiDate-<version>.apk` from the [latest release](https://github.com/Nyakito/geminidate/releases/latest) and open it to install.
3. Open **GeminiDate** and tap **Show my calendars**.

To update, install the new APK over the old one; your data is kept. The full specification is in [docs/GEMINIDATE.md](docs/GEMINIDATE.md).

---

## Walk Clock

**An Android alarm clock you can't sleep through.** The wake alarm rings and turns on the torch until you've walked **50 metres** with your phone. There is no snooze and no stop button. Walk Clock also has a world clock, a timer and a stopwatch, all in a minimal black-and-white dot-matrix style.

<p align="center">
  <img src="docs/screenshots/alarm.png" width="22%" alt="Alarm tab" />
  <img src="docs/screenshots/clock.png" width="22%" alt="Clock tab" />
  <img src="docs/screenshots/timer.png" width="22%" alt="Timer tab" />
  <img src="docs/screenshots/stopwatch.png" width="22%" alt="Stopwatch tab" />
</p>

### Features

**Wake alarm**
- Rings loudly and lights the rear torch, even when the phone is locked.
- Stops only after you've walked 50 m (about 77 steps). Steps come from the accelerometer, so it works indoors without GPS.
- It gets quieter while you walk and louder again if you stop. The distance you've already walked is kept.
- Both volume buttons make it louder; neither makes it quieter. Back does nothing.
- Shaking the phone in bed doesn't count as walking.
- Choose which days it rings, for example weekdays only.
- Goes silent during a phone call, then resumes.

**Clock**: big dot-matrix time with seconds and the date, plus world clocks for any city.

**Timer**: keypad entry (type `9` `0` for 1:30), pause and resume, and a countdown notification. Your 5 most recent timers start with one tap. When it's done it shows "Time's up" over the lock screen with a normal Stop button.

**NovaMode**: switch it on in the timer for studying or chores. Name what it's for ("Training") and pick a break length. A big landscape counter counts up from 0, or up or down from a time you set. Tap it for a break, which counts down and tells you when it's over. It keeps the screen awake (allow **Display over other apps** when the timer asks, so this works outside the app too) and keeps counting in the background with a notification, and when you turn it off it shows a summary and a notification of how long you spent ("Training · 1 h 20 min"). Add the **NovaMode** tile to Control Centre: a tap turns it on or off without opening the app, and a long-press opens it.

**Stopwatch**: laps, with the slowest lap marked. It keeps running if you close the app.

**About**: tap **ⓘ** at the top right to see the version, the developer and a link to this source code.

**Private by design**: no internet permission, no accounts, ads or analytics. Nothing leaves your phone.

### Install Walk Clock

You need an Android phone running **Android 8.1 or newer**.

1. On your phone, open the [latest release](https://github.com/Nyakito/walk-clock/releases/latest) and download `WalkClock-<version>.apk` (for example `WalkClock-1.3.0.apk`).
2. Open the downloaded file. Android will ask you to allow installs from your browser or file manager ("Install unknown apps"). Allow it, then tap **Install**.
3. Open **Walk Clock**. On the Alarm tab, tap each item under **Phone setup** and allow it. The section disappears when everything is set.
4. Tap **Test: ring in 10 seconds**, lock the phone, and walk to turn it off.

> **Xiaomi, Redmi and POCO phones (HyperOS / MIUI)** need extra permissions, or the alarm may not ring when the phone is locked. Phone setup takes you to each page: **Autostart**, **Show on Lock screen**, **Display pop-up windows while running in the background**, and Battery set to **No restrictions**. Other brands with strict battery savers (Samsung, OnePlus, Huawei) may need similar settings; see [dontkillmyapp.com](https://dontkillmyapp.com).

**Updating:** install the new APK over the old one. Your settings are kept.

### Known limits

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

Walk Clock and GeminiDate are free software under the [GNU General Public License v3.0](LICENSE). You may use, study, share and modify it. If you distribute a modified version, you must also publish its source under the GPL.
