package com.geminidate.app.tabs

import android.content.ActivityNotFoundException
import android.content.res.ColorStateList
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import android.text.format.DateFormat
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.geminidate.app.MainActivity
import com.geminidate.app.WalkClockLink
import com.geminidate.app.core.WakeSuggest
import com.geminidate.app.R
import com.geminidate.app.core.Agenda
import com.geminidate.app.core.CalEvent
import com.geminidate.app.core.DayText
import com.geminidate.app.core.Note
import com.geminidate.app.core.NoteLogic
import com.geminidate.app.core.Reminder
import com.geminidate.app.core.ReminderLogic
import com.geminidate.app.core.TaskLogic
import com.geminidate.app.reminders.Notifier
import com.geminidate.app.reminders.ReminderStore
import com.geminidate.app.data.PhoneCalendar
import com.geminidate.app.data.TaskStore
import com.geminidate.app.ui.MonthGridView
import com.geminidate.app.ui.Motion
import com.geminidate.app.ui.SwipeFrame
import com.walkalarm.app.ui.DotMatrixView
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.concurrent.Executors
import com.walkalarm.shared.R as SharedR

/**
 * One day at a time: phone calendar events and the tasks due that day.
 * Swipe sideways to change day; tap the heading for the month grid.
 */
class DayTab(private val a: MainActivity, parent: ViewGroup) : Tab {

    override val view: View = LayoutInflater.from(a).inflate(R.layout.tab_day, parent, false)

    private val store = TaskStore.get(a)
    private val heading: DotMatrixView = view.findViewById(R.id.day_heading)
    private val sub: TextView = view.findViewById(R.id.day_sub)
    private val todayPill: TextView = view.findViewById(R.id.day_today)
    private val monthBox: View = view.findViewById(R.id.day_month)
    private val grid: MonthGridView = view.findViewById(R.id.month_grid)
    private val monthTitle: DotMatrixView = view.findViewById(R.id.month_title)
    private val list: LinearLayout = view.findViewById(R.id.day_list)
    private val rows = TaskRows(a) { Motion.list(list); render() }

    private var day: LocalDate = LocalDate.now()
    private var zone: ZoneId = ZoneId.systemDefault()

    // Calendar events, read off the main thread one month (plus edges) at a time.
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private val months = HashMap<YearMonth, List<CalEvent>>()
    private val loading = HashSet<YearMonth>()
    private var generation = 0

    private val calendarObserver = object : ContentObserver(main) {
        override fun onChange(selfChange: Boolean) = invalidateEvents()
    }
    private var observing = false

    // O'clock's wake time for tomorrow, read off the main thread (it may start O'clock).
    private var wake: WalkClockLink.Wake? = null
    private var wakeFor: LocalDate? = null
    private val prefs = a.getSharedPreferences("wake", android.content.Context.MODE_PRIVATE)

    init {
        view.findViewById<View>(R.id.day_header).setOnClickListener { Motion.tick(it); toggleMonth() }
        todayPill.setOnClickListener { Motion.tick(it); goTo(LocalDate.now()) }
        Motion.pressable(todayPill)
        view.findViewById<Button>(R.id.day_add).apply {
            Motion.pressable(this)
            setOnClickListener { TaskPanel.open(a, null, day) }
        }
        view.findViewById<Button>(R.id.day_note).apply {
            Motion.pressable(this)
            setOnClickListener { Motion.tick(it); NotePanel.open(a, null, day = day) }
        }
        view.findViewById<View>(R.id.month_prev).setOnClickListener { Motion.tick(it); stepMonth(-1) }
        view.findViewById<View>(R.id.month_next).setOnClickListener { Motion.tick(it); stepMonth(1) }
        grid.onPick = { goTo(it) }
        grid.onSwipe = { dir -> Motion.tick(grid); stepMonth(dir) }

        view.findViewById<SwipeFrame>(R.id.day_swipe).apply {
            target = list
            onSwipe = { dir -> goTo(day.plusDays(dir.toLong())) }
        }
    }

    override fun onShow() {
        zone = ZoneId.systemDefault()
        if (!observing && PhoneCalendar.hasAccess(a)) {
            a.contentResolver.registerContentObserver(CalendarContract.CONTENT_URI, true, calendarObserver)
            observing = true
        }
        invalidateEvents()
        refreshWake()
    }

    private fun refreshWake() {
        val tomorrow = LocalDate.now().plusDays(1)
        io.execute {
            val w = WalkClockLink.wakeOn(a, tomorrow)
            main.post {
                if (wakeFor == tomorrow && w == wake) return@post
                wake = w; wakeFor = tomorrow
                if (day == LocalDate.now()) render()
            }
        }
    }

    override fun onHide() {
        if (observing) {
            a.contentResolver.unregisterContentObserver(calendarObserver)
            observing = false
        }
    }

    override fun onBack(): Boolean {
        if (monthBox.visibility == View.VISIBLE) { toggleMonth(); return true }
        if (day != LocalDate.now()) { goTo(LocalDate.now()); return true }
        return false
    }

    fun onCalendarAccessChanged() = onShow()

    private fun invalidateEvents() {
        generation++
        months.clear()
        loading.clear()
        render()
    }

    /** Events for [ym], or null while they load (render runs again when they arrive). */
    private fun eventsFor(ym: YearMonth): List<CalEvent>? {
        months[ym]?.let { return it }
        if (!PhoneCalendar.hasAccess(a)) return emptyList()
        if (loading.add(ym)) {
            val gen = generation
            val z = zone
            io.execute {
                val ev = PhoneCalendar.read(a, ym.atDay(1), ym.atEndOfMonth(), z)
                main.post {
                    if (gen != generation) return@post
                    months[ym] = ev
                    loading.remove(ym)
                    render()
                }
            }
        }
        return null
    }

    private fun goTo(d: LocalDate) {
        if (d == day) return
        val dir = if (d > day) 1 else -1
        Motion.tick(view)
        Motion.slideSwap(list, dir) {
            day = d
            render()
        }
        // Header text changes straight away so a quick swipe feels instant.
        day = d
        // The grid follows the day only when the day moves into another month.
        if (monthBox.visibility == View.VISIBLE && YearMonth.from(d) != gridMonth) showMonth(YearMonth.from(d), dir)
        renderHeader()
    }

    /** The month the grid shows, or is sliding to. Quick taps and swipes add up from it. */
    private var gridMonth: YearMonth = YearMonth.now()

    /** The month grid one month on ([dir] +1) or back (−1); the selected day stays. */
    private fun stepMonth(dir: Int) = showMonth(gridMonth.plusMonths(dir.toLong()), dir)

    private fun toggleMonth() {
        Motion.list(view as ViewGroup)
        if (monthBox.visibility == View.VISIBLE) {
            monthBox.visibility = View.GONE
        } else {
            monthBox.visibility = View.VISIBLE
            showMonth(YearMonth.from(day))
        }
    }

    /** Shows [ym] in the grid, sliding in from the side of [dir] (0: no slide). */
    private fun showMonth(ym: YearMonth, dir: Int = 0) {
        gridMonth = ym
        monthTitle.text = DayText.month(ym.atDay(1))
        if (dir == 0) { grid.month = ym; renderGrid(); return }
        // The grid changes at the slide's midpoint, to the latest month asked for.
        Motion.slideSwap(grid, dir) { grid.month = gridMonth; renderGrid() }
    }

    private fun renderGrid() {
        if (monthBox.visibility != View.VISIBLE) return
        grid.today = LocalDate.now()
        grid.selected = day
        val ym = grid.month
        val taskDays = store.all().filter { !it.isDone }.mapNotNull { it.due }
        grid.busy = Agenda.busyDays(eventsFor(ym) ?: emptyList(), taskDays, ym, zone)
    }

    private fun renderHeader() {
        val today = LocalDate.now()
        heading.text = DayText.heading(day)
        sub.text = DayText.subheading(day, today)
        val showToday = day != today
        if (showToday != (todayPill.visibility == View.VISIBLE)) {
            todayPill.animate().cancel()
            if (showToday) {
                todayPill.visibility = View.VISIBLE
                todayPill.alpha = 0f
                todayPill.animate().alpha(1f).setDuration(Motion.SHORT).start()
            } else {
                todayPill.animate().alpha(0f).setDuration(Motion.SHORT)
                    .withEndAction { todayPill.visibility = View.INVISIBLE }.start()
            }
        }
        // Never moves the grid to another month: that's only for the user to do.
        renderGrid()
    }

    private fun render() {
        renderHeader()
        val today = LocalDate.now()
        list.removeAllViews()
        rows.begin()

        if (!PhoneCalendar.hasAccess(a)) addCalendarPrompt()
        if (day == today) addWakeCard(today.plusDays(1))

        val events = eventsFor(YearMonth.from(day))?.let { Agenda.forDay(it, day, zone) } ?: emptyList()
        val tasks = TaskLogic.forDay(store.all(), day, today)
        val reminders = ReminderLogic.forDay(ReminderStore.get(a).all(), day)
        // A reminder made for a task shows as the time on the task's row, not twice.
        rows.reminderTimes = reminders.filter { it.taskId != null }.associate { it.taskId!! to it.time }
        val ownReminders = reminders.filter { it.taskId == null || tasks.none { t -> t.id == it.taskId } }
        val note = store.noteForDay(day)

        events.map { eventRow(it) }.also { rs -> rs.forEach { list.addView(it) }; com.geminidate.app.ui.Cards.group(rs) }
        if (tasks.isNotEmpty()) {
            if (events.isNotEmpty()) list.addView(label(a.getString(R.string.tab_tasks), top = 24))
            tasks.map { rows.row(list, it, today, showDue = it.due != day) }.also { rs -> rs.forEach { list.addView(it) }; com.geminidate.app.ui.Cards.group(rs) }
        }
        if (ownReminders.isNotEmpty()) {
            list.addView(label(a.getString(R.string.heading_reminders), top = 24))
            ownReminders.map { reminderRow(it) }.also { rs -> rs.forEach { list.addView(it) }; com.geminidate.app.ui.Cards.group(rs) }
        }
        if (note != null) {
            list.addView(label(a.getString(R.string.day_note_label), top = 24))
            noteRow(note).also { list.addView(it); com.geminidate.app.ui.Cards.style(it) }
        }
        view.findViewById<Button>(R.id.day_note).setText(if (note != null) R.string.day_note_open else R.string.day_note_add)
        if (events.isEmpty() && tasks.isEmpty() && ownReminders.isEmpty() && note == null && PhoneCalendar.hasAccess(a)) {
            list.addView(label(a.getString(R.string.nothing_planned), top = 32))
        }
    }

    private fun eventRow(e: CalEvent): View {
        val v = LayoutInflater.from(a).inflate(R.layout.row_event, list, false)
        val is24 = DateFormat.is24HourFormat(a)
        val start = Instant.ofEpochMilli(e.begin).atZone(zone)
        val end = Instant.ofEpochMilli(e.end).atZone(zone)
        val time = v.findViewById<DotMatrixView>(R.id.event_time)
        val allDay = v.findViewById<TextView>(R.id.event_allday)
        val startsToday = e.allDay || start.toLocalDate() == day
        if (e.allDay || !startsToday) {
            time.visibility = View.GONE
            allDay.visibility = View.VISIBLE
            if (!e.allDay) allDay.text = "…"
        } else {
            time.text = DayText.clock(start.hour, start.minute, is24)
        }
        v.findViewById<TextView>(R.id.event_title).text = e.title
        val meta = buildList {
            if (!e.allDay) add(DayText.clockLabel(start.hour, start.minute, is24) + " – " + DayText.clockLabel(end.hour, end.minute, is24))
            Agenda.calendarLabel(e.calendar).takeIf { it.isNotEmpty() }?.let { add(it) }
        }
        v.findViewById<TextView>(R.id.event_meta).text = meta.joinToString(" · ")
        v.findViewById<View>(R.id.event_color).backgroundTintList =
            ColorStateList.valueOf(e.color or 0xFF000000.toInt())
        Motion.pressable(v)
        v.setOnClickListener {
            try {
                a.startActivity(PhoneCalendar.viewIntent(e))
            } catch (ex: ActivityNotFoundException) {
                // No calendar app to open it in; the row already shows everything we have.
            }
        }
        return v
    }

    private fun reminderRow(r: Reminder): View {
        val v = LayoutInflater.from(a).inflate(R.layout.row_reminder, list, false)
        v.findViewById<DotMatrixView>(R.id.rem_time).text =
            DayText.clock(r.time.hour, r.time.minute, DateFormat.is24HourFormat(a))
        v.findViewById<TextView>(R.id.rem_title).text = r.title
        v.findViewById<TextView>(R.id.rem_meta).text = buildList {
            add(Notifier.nameFor(a, r.category))
            if (r.walk) add(a.getString(R.string.walk_meta, ReminderLogic.WALK_METRES.toInt()))
        }.joinToString(" · ")
        Motion.pressable(v)
        v.setOnClickListener { Motion.tick(it); ReminderPanel.open(a, r) }
        return v
    }

    private fun noteRow(n: Note): View {
        val v = LayoutInflater.from(a).inflate(R.layout.row_note, list, false)
        v.findViewById<TextView>(R.id.note_title).text = NoteLogic.title(n)
        v.findViewById<TextView>(R.id.note_preview).apply {
            text = NoteLogic.preview(n)
            visibility = if (text.isEmpty()) View.GONE else View.VISIBLE
        }
        v.findViewById<TextView>(R.id.note_meta).visibility = View.GONE
        Motion.pressable(v)
        v.setOnClickListener { Motion.tick(it); NotePanel.open(a, n) }
        return v
    }

    /**
     * Today's view: "Tomorrow: Standup at 9:00. O'clock rings at 8:00." with
     * Wake at 7:30 / Not now, or the one-off already set, with Undo.
     */
    private fun addWakeCard(tomorrow: LocalDate) {
        val w = wake?.takeIf { wakeFor == tomorrow } ?: return
        val is24 = DateFormat.is24HourFormat(a)
        val d = a.resources.displayMetrics.density
        fun clock(t: java.time.LocalTime) = DayText.clockLabel(t.hour, t.minute, is24)
        val box = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, (24 * d).toInt())
        }
        box.addView(label(a.getString(R.string.wake_heading), top = 0))
        if (w.isOnce && w.ringsAt != null) {
            box.addView(TextView(a, null, 0, SharedR.style.Body).apply { text = a.getString(R.string.wake_set_line, clock(w.ringsAt)) })
            box.addView(pill(a.getString(R.string.wake_undo), solid = false) {
                io.execute { WalkClockLink.clearWakeOnce(a); main.post { refreshWake() } }
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (52 * d).toInt()).apply { topMargin = (12 * d).toInt() })
            list.addView(box)
            return
        }
        if (prefs.getLong("dismissed", -1) == tomorrow.toEpochDay()) return
        val lead = prefs.getInt("lead", WakeSuggest.DEFAULT_LEAD_MINUTES)
        val events = eventsFor(YearMonth.from(tomorrow)) ?: return
        val s = WakeSuggest.suggest(tomorrow, events, zone, w.enabled, w.ringsAt, lead) ?: return
        box.addView(TextView(a, null, 0, SharedR.style.Body).apply {
            text = if (s.ringsAt != null) a.getString(R.string.wake_text, s.event.title, clock(s.eventAt), clock(s.ringsAt))
            else a.getString(R.string.wake_text_off, s.event.title, clock(s.eventAt))
        })
        box.addView(TextView(a, null, 0, SharedR.style.Label).apply {
            text = a.getString(R.string.wake_lead, DayText.duration(lead))
            minHeight = (40 * d).toInt()
            gravity = android.view.Gravity.CENTER_VERTICAL
            setOnClickListener {
                Motion.tick(it)
                val next = WakeSuggest.LEADS[(WakeSuggest.LEADS.indexOf(lead) + 1) % WakeSuggest.LEADS.size]
                prefs.edit().putInt("lead", next).apply()
                render()
            }
        })
        val full = { top: Int -> LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (52 * d).toInt()).apply { topMargin = (top * d).toInt() } }
        box.addView(pill(a.getString(R.string.wake_set, clock(s.wakeAt)), solid = true) {
            io.execute {
                WalkClockLink.setWakeOnce(a, tomorrow, s.wakeAt)
                main.post { refreshWake() }
            }
        }, full(4))
        box.addView(pill(a.getString(R.string.wake_not_now), solid = false) {
            prefs.edit().putLong("dismissed", tomorrow.toEpochDay()).apply()
            render()
        }, full(8))
        list.addView(box)
    }

    private fun pill(text: String, solid: Boolean, onTap: () -> Unit): Button =
        Button(a, null, 0, if (solid) SharedR.style.PillSolid else SharedR.style.PillOutline).apply {
            this.text = text
            maxLines = 1
            minHeight = 0; minimumHeight = 0
            Motion.pressable(this)
            setOnClickListener { Motion.tick(it); onTap() }
        }

    private fun label(text: String, top: Int): TextView =
        TextView(a, null, 0, SharedR.style.Label).apply {
            this.text = text
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = (top * a.resources.displayMetrics.density).toInt()
                bottomMargin = (10 * a.resources.displayMetrics.density).toInt()
                marginStart = (6 * a.resources.displayMetrics.density).toInt()
            }
        }

    private fun addCalendarPrompt() {
        val d = a.resources.displayMetrics.density
        if (a.calendarBlocked()) {
            list.addView(label(a.getString(R.string.calendar_denied), top = 8))
            return
        }
        val pill = Button(a, null, 0, SharedR.style.PillSolid).apply {
            setText(R.string.allow_calendar)
            setOnClickListener { a.requestCalendar() }
        }
        Motion.pressable(pill)
        list.addView(pill, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (52 * d).toInt()).apply {
            topMargin = (8 * d).toInt()
        })
        list.addView(TextView(a, null, 0, SharedR.style.Label).apply {
            setText(R.string.allow_calendar_hint)
            isAllCaps = false
            letterSpacing = 0.04f
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = (10 * d).toInt()
                bottomMargin = (12 * d).toInt()
            }
        })
    }
}
