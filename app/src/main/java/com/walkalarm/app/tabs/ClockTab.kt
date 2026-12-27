package com.walkalarm.app.tabs

import android.app.AlarmManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.text.format.DateFormat
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import com.walkalarm.app.MainActivity
import com.walkalarm.app.R
import com.walkalarm.app.core.TimeText
import com.walkalarm.app.ui.DotMatrixView
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Local time with seconds and date, plus a world-clock list. */
class ClockTab(private val a: MainActivity, parent: ViewGroup) : Tab {

    override val view: View = LayoutInflater.from(a).inflate(R.layout.tab_clock, parent, false)

    private val prefs = a.getSharedPreferences("clock", Context.MODE_PRIVATE)
    private val timeView: DotMatrixView = view.findViewById(R.id.clock_time)
    private val secondsView: DotMatrixView = view.findViewById(R.id.clock_seconds)
    private val dateView: TextView = view.findViewById(R.id.clock_date)
    private val nextAlarm: TextView = view.findViewById(R.id.clock_next_alarm)
    private val cityList: LinearLayout = view.findViewById(R.id.clock_cities)
    private val empty: View = view.findViewById(R.id.clock_empty)
    private val undo: TextView = view.findViewById(R.id.clock_undo)

    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            render()
            // Align to the next whole second.
            handler.postDelayed(this, 1000 - (System.currentTimeMillis() % 1000) + 5)
        }
    }

    private var cities: MutableList<String>
        get() = prefs.getString(KEY_CITIES, "")!!.split(',').filter { it.isNotBlank() }.toMutableList()
        set(v) = prefs.edit().putString(KEY_CITIES, v.joinToString(",")).apply()

    private var lastMinuteRendered = -1L

    init {
        view.findViewById<DotMatrixView>(R.id.heading).text = a.getString(R.string.tab_clock)
        view.findViewById<View>(R.id.clock_add).setOnClickListener { openCityPicker() }
        rebuildCities()
    }

    override fun onShow() {
        lastMinuteRendered = -1
        handler.removeCallbacks(ticker)
        handler.post(ticker)
    }

    override fun onHide() {
        handler.removeCallbacks(ticker)
    }

    private fun is24() = DateFormat.is24HourFormat(a)

    private fun timeText(z: ZonedDateTime): String =
        if (is24()) String.format(Locale.US, "%02d:%02d", z.hour, z.minute)
        else String.format(Locale.US, "%d:%02d", if (z.hour % 12 == 0) 12 else z.hour % 12, z.minute)

    private fun render() {
        val now = ZonedDateTime.now()
        timeView.text = timeText(now)
        timeView.contentDescription = a.getString(R.string.cd_clock, DateFormat.getTimeFormat(a).format(System.currentTimeMillis()))
        secondsView.text = String.format(Locale.US, "%02d", now.second) + if (is24()) "" else if (now.hour < 12) " AM" else " PM"
        dateView.text = now.format(DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.getDefault())).uppercase()

        val minute = System.currentTimeMillis() / 60_000
        if (minute != lastMinuteRendered) {
            lastMinuteRendered = minute
            val next = a.getSystemService(AlarmManager::class.java).nextAlarmClock
            nextAlarm.text = if (next == null) "" else a.getString(
                R.string.next_alarm,
                DateTimeFormatter.ofPattern(if (is24()) "EEE HH:mm" else "EEE h:mm a", Locale.getDefault())
                    .format(Instant.ofEpochMilli(next.triggerTime).atZone(ZoneId.systemDefault())).uppercase(),
            )
            renderCities(now)
        }
    }

    // ---------------------------------------------------------------- world clock

    private fun rebuildCities() {
        cityList.removeAllViews()
        val inflater = LayoutInflater.from(a)
        for (id in cities) {
            val row = inflater.inflate(R.layout.row_city, cityList, false)
            row.tag = id
            row.findViewById<TextView>(R.id.city_name).text = cityName(id)
            row.setOnLongClickListener {
                removeCity(id)
                true
            }
            cityList.addView(row)
        }
        empty.visibility = if (cities.isEmpty()) View.VISIBLE else View.GONE
        lastMinuteRendered = -1
        renderCities(ZonedDateTime.now())
    }

    private fun renderCities(now: ZonedDateTime) {
        val localOffset = now.offset.totalSeconds / 60
        for (i in 0 until cityList.childCount) {
            val row = cityList.getChildAt(i)
            val zone = runCatching { ZoneId.of(row.tag as String) }.getOrNull() ?: continue
            val there = now.withZoneSameInstant(zone)
            row.findViewById<DotMatrixView>(R.id.city_time).text = timeText(there) +
                if (is24()) "" else if (there.hour < 12) " AM" else " PM"
            val dayShift = there.toLocalDate().compareTo(now.toLocalDate())
            val day = when {
                dayShift > 0 -> " · TOMORROW"
                dayShift < 0 -> " · YESTERDAY"
                else -> ""
            }
            row.findViewById<TextView>(R.id.city_offset).text =
                TimeText.offset(there.offset.totalSeconds / 60 - localOffset) + day
        }
    }

    private fun removeCity(id: String) {
        val list = cities
        val index = list.indexOf(id)
        if (index < 0) return
        list.removeAt(index)
        cities = list
        rebuildCities()
        undo.text = a.getString(R.string.removed_undo, cityName(id))
        undo.visibility = View.VISIBLE
        undo.setOnClickListener {
            val l = cities
            if (id !in l) l.add(index.coerceAtMost(l.size), id)
            cities = l
            rebuildCities()
            undo.visibility = View.INVISIBLE
        }
        handler.postDelayed({ undo.visibility = View.INVISIBLE }, 5000)
    }

    private fun openCityPicker() {
        val p = a.overlay.show(R.layout.panel_city) { hideKeyboard() }
        p.findViewById<DotMatrixView>(R.id.heading).text = a.getString(R.string.heading_add_city)
        val search = p.findViewById<EditText>(R.id.city_search)
        val list = p.findViewById<ListView>(R.id.city_list)
        val adapter = ZoneAdapter(allZones())
        list.adapter = adapter
        list.setOnItemClickListener { _, _, pos, _ ->
            val id = adapter.getItem(pos).id
            val l = cities
            if (id !in l) l.add(id)
            cities = l
            a.overlay.hide()
            rebuildCities()
        }
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, af: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) = adapter.filter(s?.toString().orEmpty())
        })
        p.findViewById<View>(R.id.city_cancel).setOnClickListener { a.overlay.hide() }
        search.requestFocus()
        search.post {
            a.getSystemService(InputMethodManager::class.java).showSoftInput(search, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    private fun hideKeyboard() {
        a.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(view.windowToken, 0)
    }

    private data class Zone(val id: String, val city: String, val region: String)

    private fun allZones(): List<Zone> =
        ZoneId.getAvailableZoneIds()
            .filter { id ->
                id.contains('/') && PREFIXES.any { id.startsWith(it) } && !id.startsWith("Etc/")
            }
            .map { id -> Zone(id, cityName(id), id.substringBefore('/').replace('_', ' ').uppercase()) }
            .distinctBy { it.city + it.region }
            .sortedBy { it.city }

    private inner class ZoneAdapter(private val all: List<Zone>) : BaseAdapter() {
        private var shown = all

        fun filter(q: String) {
            val t = q.trim().uppercase()
            shown = if (t.isEmpty()) all else all.filter { it.city.contains(t) || it.region.contains(t) || it.id.uppercase().contains(t) }
            notifyDataSetChanged()
        }

        override fun getCount() = shown.size
        override fun getItem(position: Int) = shown[position]
        override fun getItemId(position: Int) = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val v = convertView ?: LayoutInflater.from(a).inflate(R.layout.row_zone, parent, false)
            val z = shown[position]
            v.findViewById<TextView>(R.id.zone_city).text = z.city
            val off = ZonedDateTime.now(ZoneId.of(z.id))
            v.findViewById<TextView>(R.id.zone_region).text = "${z.region} · ${timeText(off)}"
            return v
        }
    }

    private companion object {
        const val KEY_CITIES = "cities"
        val PREFIXES = listOf("Africa/", "America/", "Antarctica/", "Asia/", "Atlantic/", "Australia/", "Europe/", "Indian/", "Pacific/")

        fun cityName(id: String) = id.substringAfterLast('/').replace('_', ' ').uppercase()
    }
}
