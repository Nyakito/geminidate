# GeminiDate and Walk Clock

Two Android apps that work together, in the same black-and-white dot-matrix style:

- **GeminiDate**: your calendar, tasks, reminders and notes in one place.
- **Walk Clock**: an alarm clock you can't sleep through. You stop it by walking 50 metres.

<p align="center">
  <a href="https://github.com/Nyakito/geminidate/releases/latest"><b>⬇ Download GeminiDate</b></a>
  &nbsp;·&nbsp;
  <a href="https://github.com/Nyakito/walk-clock/releases/latest"><b>⬇ Download Walk Clock</b></a>
</p>

> **Install both.** GeminiDate is Walk Clock's companion and relies on it. Walk Clock keeps your wake alarm, and GeminiDate builds on it: walk reminders ring through the same walk-to-stop idea, and these features need both apps installed: a suggested wake time from your first event, a morning brief after the wake-up walk, a focus timer started from a task, and walk reminders on Walk Clock's walking screen. GeminiDate still opens and works without Walk Clock, but you get the whole thing only with both.

---

## GeminiDate

### Features

**Day**
- Shows a day's events, the tasks due that day, and the time of each.
- Swipe left or right to change day.
- Tap the heading for a month grid and jump to any date.

**Calendars you already have**
- Events come from the calendars already on your phone, such as Google, Samsung or Outlook.
- Duplicate calendars show each event only once.

**Tasks**
- Quick add understands dates and repeats as you type, such as `rent 1st jan`, `gym every mon` or `dentist fri 3pm`.
- Tasks are grouped Overdue, Today, Upcoming, Someday and Done.
- Repeating tasks schedule their next one when you tick them.

**Reminders**
- Each kind of reminder has its own sound: General, Work, Health, Social, Errand and Event. Tap a sound to hear it.
- Every reminder has **Done** and **Snooze 10 min**.
- **Walk to stop:** a reminder about walking can ring like Walk Clock's alarm until you've walked 30 m.
- Reminders still ring after a restart, even before you unlock the phone.

**Plan your day** (new in 0.3.0)
- At bedtime (22:00 unless you change it) GeminiDate opens tomorrow's list for you to fill in. **Wake up on time** is already written in first.
- When you walk off Walk Clock's alarm in the morning, that task is ticked and the day's list comes up on screen.
- During the day, a few pop-ups with a positive message remind you of tasks still open. You can turn them off.
- A **Plan** tile for Control Centre shows how many tasks are left today.

**With Walk Clock** (new in 0.3.0)
- **Wake time from your calendar:** if tomorrow starts with an early event, the Day view offers to make Walk Clock ring earlier, for that day only.
- **Focus on a task:** long-press a task to start NovaMode named after it. The time you spend is added to the task.
- **Walk reminders** ring on Walk Clock's walking screen.
- **Morning brief:** after the wake-up walk, today's events, tasks and reminders.

**Private by design**: no internet permission, no accounts, ads or analytics. Calendars from your accounts still appear because Android syncs them, and GeminiDate only reads them on the phone.

### Install GeminiDate

You need an Android phone running **Android 8.1 or newer**.

1. Install **Walk Clock** first. See [Install Walk Clock](#install-walk-clock) below.
2. On your phone, open GeminiDate's [latest release](https://github.com/Nyakito/geminidate/releases/latest) and download `GeminiDate-<version>.apk` (for example `GeminiDate-0.3.0.apk`).
3. Open the downloaded file. Allow installs from your browser or file manager if Android asks, then tap **Install**.
4. Open **GeminiDate** and tap **Show my calendars** to see your events.

**Updating:** install the new APK over the old one. Your tasks and reminders are kept.

The full specification is in [docs/GEMINIDATE.md](docs/GEMINIDATE.md).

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
