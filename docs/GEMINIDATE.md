# GeminiDate: specification

GeminiDate is the companion to O'clock: **calendar, tasks, reminders and notes** in one app. It works on its own and does more when O'clock is installed too. If you change how it behaves, update this file in the same pull request.

---

## Target

- Android 8.1+ (minSdk 27), targetSdk 35, Kotlin, plain Android framework only. JUnit is the only library, as in O'clock.
- Package `com.geminidate.app`, in this repository as the `:geminidate` module. It shares the `:shared` UI kit with O'clock.
- Signed with the **same release key** as O'clock. The two apps trust each other through a signature-level permission (Phase 3).
- **No `INTERNET` permission**, no accounts or analytics. Calendars from Google, Samsung or Outlook still appear, because Android syncs them and GeminiDate only reads the phone's calendar database.

## Decisions

| Decision | Rule |
|---|---|
| Stopping alerts | Reminders and calendar alerts have a normal **Done** and **Snooze**. Walk-to-dismiss is used **only when the reminder itself is about walking** (a "walk" toggle on the reminder, suggested automatically when the title mentions walk, run, jog or steps). |
| Calendars | GeminiDate reads the phone's existing calendars (`READ_CALENDAR`) and shows them next to its own tasks. |
| Times in notifications | When another app's notification mentions a time ("meet at 3pm tomorrow"), GeminiDate asks whether to add a reminder. It never adds one without asking. |
| Sounds | Each kind of alert has its own sound. |
| Look | Inspired by Nothing OS in every place it fits, without copying Nothing's fonts, sounds or other assets. |

## Look and motion

These are the O'clock design rules (see CONTRIBUTING.md), plus:

- **Dot matrix** for headings and times. Everything else is Space Grotesk in sentence case (titles, details such as "Tomorrow · Weekly", buttons), the same as O'clock since 0.5.0: filled grey pills and fields, white for the chosen chip, and red kept for what's chosen or late.
- **Cards:** each list section (events, tasks, reminders, notes) is one rounded grey card. The rows keep their own backgrounds (`ui/Cards`), with round outer corners and a 2 dp gap between rows, so list animations can still move them.
- **Tab bar:** a floating bar with icons; the chosen tab grows into a red pill with its name, as in O'clock.
- **Motion:**
  - Tabs cross-fade with a short rise.
  - Panels slide up from the bottom and fade in.
  - List changes (adding, ticking or removing an item) animate in place with framework `TransitionManager`.
  - Ticking a task fills its dot with a quick scale-up, then the row fades into the Done group.
  - Days slide sideways when you swipe between them.
  - Every animation runs in 150–250 ms with a decelerating curve. There are no bounces.
- **Haptics:**
  - A light tick for selection changes and switching days.
  - A firmer confirm for ticking a task or adding something.
- **Red** is used only for today's marker, overdue items and anything live or alerting.

## Screens

### Day (Phase 1)
- A dot-matrix heading with the weekday and date, such as `TUE 29`, with the month and year underneath.
- **Swipe left or right** to move between days, and tap the heading to open the month grid and jump to any date. A `TODAY` pill appears whenever you're not on today.
- A timeline for the day, in this order:
  1. All-day events.
  2. Timed events, with the time in dot matrix.
  3. Tasks due that day, with tick dots.
- Events come from the calendars on the phone. If calendar access isn't granted, the first row is an "Allow calendar" pill.
- Each event shows a small dot in its calendar's colour. That is the one place colours other than red are allowed, because it tells calendars apart.

### Tasks (Phase 1)
- A quick-add field at the top. Press Enter to add a task for today.
- Groups: **Overdue** (red heading), **Today**, **Upcoming**, **Someday** (no date), and **Done** (collapsed, with a count).
- Tap a task to open its panel:
  - Title.
  - Due date, as chips: Today, Tomorrow, Next week, Pick, None. Pick opens the month grid.
  - Repeat: None, Daily, Weekdays, Weekly, Monthly.
  - A Priority toggle.
  - Delete.
- **Repeating tasks:** ticking one schedules the next occurrence. The next date is counted from the due date, not from the day you ticked it.
- Unfinished tasks stay in Overdue until you tick them, reschedule them or delete them.

### Reminders (Phase 2)
- **Fields:** a title, a time (typed on the keypad), a day (Today, Tomorrow or Pick), a repeat rule, a sound category and an optional **Walk to stop** toggle.
  - The toggle turns itself on when the title mentions walking, running, jogging or steps, until you change it yourself.
  - The sound also follows the title until you pick one, for example "meds" picks Health.
  - Tapping a sound chip plays that sound.
- **Times:** a one-off time in the past is refused ("That time has passed"). A repeating one moves to its next occurrence.
- **Alarms:** normal reminders ring through `setExactAndAllowWhileIdle`. Only walk reminders use `setAlarmClock`, because O'clock's Clock tab shows the phone's next alarm clock and that slot belongs to the wake alarm.
- **Storage and rescheduling:**
  - Reminders are stored in device-protected storage, so they still ring after a reboot before the phone is first unlocked.
  - All alarms are set again on `LOCKED_BOOT_COMPLETED`, `BOOT_COMPLETED`, an app update, a clock or time-zone change, and when the app opens.
  - A one-off missed while the phone was off rings once if it's less than 12 hours late. A repeating reminder that was missed moves on silently.
- **Notification:** each reminder posts a notification with **Done** and **Snooze 10 min**.
  - Done on a one-off removes the reminder. Done on a repeating one only clears the notification, because its time has already moved on.
  - A one-off that rang but was swiped away without Done stays in an **Earlier** group, with a Done chip.
- **Walk reminders** ring like O'clock's alarm, on a full-screen screen over the lock screen.
  - They stop after **30 m** of walking, using the shared step detector.
  - Unlike O'clock's alarm, they don't force the volume to maximum or use the torch.
  - After 30 minutes with no walking they give up and leave a normal reminder notification. If a second walk reminder comes due while one rings, one walk clears both.
- **Categories and sounds:** General, Work, Health, Social, Errand and calendar Event, plus the looping Walk sound.
  - Each has its own synthesised sound, generated by `tools/make_reminder_sounds.py`, so we own them.
  - Each category has its own notification channel, with a versioned id (`rem_work_v1`). Android fixes a channel's sound when the channel is created, so changing a sound means a new version and deleting the old channel.
- **Quick add:** typing a time in Tasks quick add, such as "dentist fri 3pm", also sets a reminder linked to the task.
  - The Day tab shows the reminder as the time on the task row.
  - Ticking the task removes a one-off reminder and moves a repeating one along with the task.
  - Done on the reminder ticks the task, unless the phone hasn't been unlocked since a reboot.

### Notes (Phase 2)
- **Plain-text notes** with a **title** and a **body** (since 0.5.0; older notes kept their first line as the title). A note saves as you type; opening one without changing it keeps its "Edited" date.
  - A note saves 600 ms after you stop typing, and again when it closes. There's no Save button, and an emptied note is deleted.
  - The Notes tab lists notes newest edit first, with search that matches every word.
- **Day and task notes:**
  - Each day has one note, opened with **+ Note** on the Day tab, and the Day tab shows it below the day's items.
  - Each task has one note, opened from the task panel. A repeating task's note moves to the task's next occurrence.
  - Linking notes to calendar events is left for later.
- **Storage:** notes live in `geminidate.db` version 2. `onUpgrade` adds the table to a version 1 database and leaves tasks untouched.

### Time-aware notifications (Phase 2)
- An optional `NotificationListenerService`. It's turned on through special access in Settings and appears in the Phone setup list. On HyperOS it also needs Autostart.
- The listener ignores:
  - Ongoing and media notifications.
  - GeminiDate's own notifications and O'clock's.
  - Notifications whose key it has already handled.
  - Messages that look like one-time codes.
- A time with a day is offered if it's ahead and within two months. A time with no day ("call me at 5pm") is offered only if it's still ahead today, because a passed time in a message was probably about today, not tomorrow.
- When it finds a time, GeminiDate posts its own notification: "Add reminder: Dentist · Fri 15:00?" with **Add** and **Edit** actions. Edit opens the in-app reminder panel, already filled in.
- **Add** sets the reminder and shows "Reminder set" for 5 seconds. Suggestions disappear after a day.
- The same message, by app and text, is offered only once. The listener keeps only the last 100 such keys, never the messages.
- On Android 13+, a sideloaded app's notification-access switch is greyed out until **App info › ⋮ › Allow restricted settings** is tapped. Phone setup says so.
- The time parser lives in `core/` and has tests. The quick-add field uses the same parser ("dentist fri 3pm").

### Phone setup (Phase 2)
- The Reminders tab lists only the settings still missing, one tappable line each:
  - Notifications.
  - Full-screen alerts on Android 14+, for walk reminders.
  - Battery set to No restrictions.
  - On Xiaomi, **Autostart**. Without it, once HyperOS has killed GeminiDate in the background it silently drops the reminder's alarm (seen on the phone: an alarm fired at its time, the app was never started). The app reads HyperOS's own app-op 10008 through `AppOpsManager.checkOpNoThrow`, so the line stays until Autostart is really on. If that can't be read, it shows until the page has been opened once.
  - On Xiaomi, **Show on Lock screen** (app-op 10020, read the same way) with **Display pop-up windows while running in the background**, which can't be read: the line shows until the first is on and the page has been opened once. Walk reminders need both.
  - Optionally, notification access for suggestions.
- Lines for things that stop reminders ringing are red. The optional one is grey.
- Android 13+ asks for notification permission the first time a reminder is saved, from the panel or from quick add, so the user doesn't have to find the Reminders tab first.

## With O'clock (Phase 3)
- **The link:** both apps declare the permission `com.walkalarm.permission.LINK` with `protectionLevel="signature"`, so either can be installed first. Only apps signed with the same key get it. Each app lists the other in `<queries>`. Every feature checks that the other app is installed, new enough to have the entry point, and holds the permission. Otherwise it isn't offered, and GeminiDate keeps its own paths. The constants live in `shared` (`Link`).
- **Focus on a task (built):** long-press a task that isn't done. O'clock opens NovaMode's setup with the task's title as the name (cut to 40 characters). It goes through O'clock's `FocusLinkActivity`, which is exported, protected by the link permission and shows nothing itself. Tested on the phone with O'clock not running. Without O'clock, long-press does nothing.
- **Wake time from your calendar (built):** today's Day view shows a card for tomorrow, for example "Standup at 7:00. O'clock rings at 8:00." with **Wake at 5:30** and **Not now**.
  - The rule is in `core/WakeSuggest` and has tests. It takes tomorrow's earliest timed event, skipping all-day events, events shown as free and declined ones. The wake time is a lead time before it (1 h, 1 h 30 or 2 h; tap the line to change it; 1 h 30 by default), rounded down to 5 minutes.
  - It's only offered if O'clock's alarm is on and doesn't already ring by then tomorrow. It's never offered to make you wake later, or if the wake time would fall the day before.
  - Accepting sets a **one-off for tomorrow only** in O'clock. The daily alarm's time and days don't change. The card then says "O'clock rings at 5:30 tomorrow, that day only." with **Undo**. Not now hides the card for that date.
  - GeminiDate asks O'clock through its provider (`content://com.walkalarm.app.link`, methods `ringsOn`, `setWakeOnce` and `clearWakeOnce` via `ContentResolver.call`), off the main thread. Each method checks the link permission itself, because `call()` isn't covered by the provider's manifest permission. adb's shell is refused.
  - Tested on the phone with O'clock not running, using a temporary phone-only calendar that has since been deleted. HyperOS started O'clock for the provider call. Set, Undo and Not now all worked, and the system's next alarm clock moved to 05:30 and back to 06:00.
- **Morning brief (built, not yet tested on the phone):** once O'clock's wake alarm (or its test ring) is stopped, whatever its alarm type, O'clock's ringing screen opens `BriefActivity`. That activity is exported, protected by the link permission and opened by the action `com.geminidate.app.action.BRIEF`.
  - It shows "MORNING", today's date, a summary line ("2 events · 3 tasks · 1 late"), then up to 5 rows each of today's events (declined ones left out), tasks due today or late, and reminders still to ring today. The rule is in `core/MorningBrief` and has tests.
  - It can show over the lock screen, but then only the date and "Unlock to see your day". It asks to unlock, and fills in the rows once the phone is unlocked. Event and task titles never show on the lock screen.
  - **Open GeminiDate** goes to the app; **Done** closes it.
  - Walk reminders will not open it.
- **Walk reminders through O'clock (built, not yet tested on the phone):** when O'clock is installed and signed with the same key, a walk reminder's next time is handed to it, and GeminiDate sets no alarm of its own for it. O'clock rings it on its walking screen (30 m) and reports back:
  - `walkRang`: GeminiDate moves it on, as if it had rung here, and hands over the next time of a repeating one. A report of a ring before the stored time means the reminder was moved meanwhile, so it's ignored. So is a second report for a one-off.
  - `walkDone`: GeminiDate finishes it and ticks its task, like Done.
  - Which reminders are handed over is kept in device-protected storage (`WalkHandover`). Editing, deleting or turning walking off takes the reminder back.
  - If O'clock can't take a reminder (not installed, too old, the call fails), GeminiDate rings it itself, as before.
  - If O'clock is uninstalled or its data is cleared, GeminiDate hears of it (`PACKAGE_FULLY_REMOVED`, `PACKAGE_DATA_CLEARED`) and sets its own alarms again.
  - GeminiDate's provider is direct-boot aware, so this works before the first unlock after a restart. Adding focus time waits for the unlock, since tasks are in normal storage.
  - GeminiDate's missed-reminder catch-up skips handed-over one-offs, because O'clock rings those after a restart itself.
  - A force-stop of O'clock clears its alarms, and GeminiDate can't tell. They are set again when O'clock is next opened (as its wake alarm is), or when the phone restarts.
- **Focus time saved to the task (built, tested on the phone):** when a NovaMode session started by long-pressing a task ends, O'clock adds its focused time (breaks not counted) to that task. The task's row then shows, for example, "1 h 5 min focused" (under a minute isn't shown). Time adds up across sessions. When a repeating task is ticked, the next occurrence starts from zero.
  - O'clock calls GeminiDate's provider (`content://com.geminidate.app.link`, method `addFocus`), which checks the link permission itself. It does this off the main thread. O'clock's summary notification adds "Added to the task in GeminiDate" only once the call succeeds. If the task was deleted or GeminiDate isn't installed, the time is only in O'clock's summary.
  - The time is stored in `tasks.focus_ms` (database version 3). Saving a task from its panel never writes that column, so a panel that was open during the session can't overwrite the time.
  - Tested: a 1 min 16 s session on a test task showed "1 min focused" on its row, and the notification said "Added to the task in GeminiDate".
  - The link stays even if you rename the session in the setup. A session lost to a phone restart sends nothing.

## Plan and nudges (Phase 4)
- **Bedtime plan:** at bedtime (22:00 by default; 21:00 to 23:00, or off), GeminiDate opens tomorrow's list to fill in. It's a full-screen notification, so it opens on its own when the phone isn't in use, and shows as a pop-up when it is. The panel (`plan/PlanPanel`) has a field (type a task, press Enter, it's added for that day), the day's tasks, the bedtime chips and the pop-up switch.
  - "Wake up on time" is written in first for every day ahead that hasn't got one (as a priority task), when bedtime comes or the plan for tomorrow is opened. The rules are in `core/Plan`, with tests.
  - When O'clock's wake alarm is stopped, O'clock tells GeminiDate (`wokeUp`), which ticks today's "Wake up on time". The morning brief then shows the rest of the day's list.
- **Pop-ups for open tasks:** three a day at random times between 09:00 and 20:00, one in each third of that window. They're the same times for the same day, so a restart doesn't add more. Each one has a positive line ("Small steps still count.") and the open tasks ("2 left today: Gym and Report. Pick one and commit to it."), and shows only while today's tasks are open. "Wake up on time" doesn't count. They can be turned off in the plan panel. The rules are in `core/Nudge`, with tests.
- **Control Centre tile ("Plan"):** shows how many of today's tasks are left. A tap opens the plan: today's before 15:00, tomorrow's from then on. A long-press opens GeminiDate.
- Settings are kept in device-protected storage. The alarms are set again at boot, after an update, on clock changes and when the app opens.

## Data
- Tasks, reminders and notes go in SQLite (`android.database.sqlite`). Reminders also go in device-protected storage.
- There is no backup yet: `allowBackup` is off, and the export file is no longer planned.

## Build order
1. **Phase 1:** split out `:shared` (done; O'clock is unchanged), the GeminiDate shell, the Day and Tasks tabs, phone calendars and the month grid.
2. **Phase 2:** Reminders and sounds, Notes, the time parser, and time-aware notifications.
3. **Phase 3:** the connection to O'clock.
4. **Phase 4:** Quick Settings tile and the bedtime plan with pop-ups (built). The widget, backup and end-of-day review were dropped.
