package com.geminidate.app.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.CalendarContract
import com.geminidate.app.core.CalEvent
import java.time.LocalDate
import java.time.ZoneId

/**
 * Reads the phone's calendars (Google, Samsung, Outlook…) through Android's
 * calendar provider. Uses Instances, not Events, so repeating events appear.
 */
object PhoneCalendar {

    fun hasAccess(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    private val PROJECTION = arrayOf(
        CalendarContract.Instances.EVENT_ID,
        CalendarContract.Instances.TITLE,
        CalendarContract.Instances.BEGIN,
        CalendarContract.Instances.END,
        CalendarContract.Instances.ALL_DAY,
        CalendarContract.Instances.DISPLAY_COLOR,
        CalendarContract.Instances.CALENDAR_DISPLAY_NAME,
        CalendarContract.Instances.AVAILABILITY,
        CalendarContract.Instances.SELF_ATTENDEE_STATUS,
    )

    /**
     * Occurrences overlapping [from]..[to] (inclusive dates). The range is
     * widened by a day each side so all-day events, stored in UTC, aren't missed;
     * Agenda filters them to the right days.
     */
    fun read(context: Context, from: LocalDate, to: LocalDate, zone: ZoneId = ZoneId.systemDefault()): List<CalEvent> {
        if (!hasAccess(context)) return emptyList()
        val begin = from.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val end = to.plusDays(2).atStartOfDay(zone).toInstant().toEpochMilli()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, begin)
            ContentUris.appendId(it, end)
        }.build()
        val out = ArrayList<CalEvent>()
        try {
            context.contentResolver.query(
                uri, PROJECTION,
                "${CalendarContract.Instances.VISIBLE}=1", null,
                "${CalendarContract.Instances.BEGIN} ASC",
            )?.use { c ->
                while (c.moveToNext()) {
                    out.add(
                        CalEvent(
                            eventId = c.getLong(0),
                            title = c.getString(1)?.takeIf { it.isNotBlank() } ?: "(No title)",
                            begin = c.getLong(2),
                            end = c.getLong(3),
                            allDay = c.getInt(4) != 0,
                            color = c.getInt(5),
                            calendar = c.getString(6) ?: "",
                            free = c.getInt(7) == CalendarContract.Events.AVAILABILITY_FREE,
                            declined = c.getInt(8) == CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED,
                        )
                    )
                }
            }
        } catch (e: SecurityException) {
            return emptyList()
        }
        return out
    }

    /** Opens the event in the phone's calendar app. */
    fun viewIntent(e: CalEvent): Intent =
        Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, e.eventId))
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, e.begin)
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, e.end)
}
