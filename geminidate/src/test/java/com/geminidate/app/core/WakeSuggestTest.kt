package com.geminidate.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class WakeSuggestTest {
    private val zone = ZoneId.of("Africa/Nairobi")
    private val tomorrow = LocalDate.of(2026, 12, 30)

    private fun ev(h: Int, m: Int, day: LocalDate = tomorrow, allDay: Boolean = false, free: Boolean = false, declined: Boolean = false, title: String = "Standup") =
        CalEvent(
            eventId = (h * 60 + m).toLong(), title = title,
            begin = day.atTime(h, m).atZone(zone).toInstant().toEpochMilli(),
            end = day.atTime(h, m).plusHours(1).atZone(zone).toInstant().toEpochMilli(),
            allDay = allDay, color = 0, calendar = "", free = free, declined = declined,
        )

    @Test fun earliestEventMinusTheLead() {
        val s = WakeSuggest.suggest(tomorrow, listOf(ev(11, 0, title = "Late"), ev(9, 0)), zone, true, LocalTime.of(8, 0))!!
        assertEquals("Standup", s.event.title)
        assertEquals(LocalTime.of(9, 0), s.eventAt)
        assertEquals(LocalTime.of(7, 30), s.wakeAt)
    }

    @Test fun leadIsConfigurableAndRoundedDownToFiveMinutes() {
        val s = WakeSuggest.suggest(tomorrow, listOf(ev(9, 7)), zone, true, LocalTime.of(9, 0), leadMinutes = 60)!!
        assertEquals(LocalTime.of(8, 5), s.wakeAt)
    }

    @Test fun skipsAllDayFreeAndDeclined() {
        val events = listOf(ev(0, 0, allDay = true), ev(7, 0, free = true), ev(7, 30, declined = true), ev(10, 0))
        assertEquals(LocalTime.of(10, 0), WakeSuggest.suggest(tomorrow, events, zone, true, LocalTime.of(9, 0))!!.eventAt)
    }

    @Test fun onlyTomorrow() {
        assertNull(WakeSuggest.suggest(tomorrow, listOf(ev(9, 0, day = tomorrow.plusDays(1))), zone, true, LocalTime.of(8, 0)))
    }

    @Test fun noSuggestionWhenTheAlarmIsAlreadyEarlyEnough() {
        assertNull(WakeSuggest.suggest(tomorrow, listOf(ev(9, 0)), zone, true, LocalTime.of(6, 0)))
        assertNull(WakeSuggest.suggest(tomorrow, listOf(ev(9, 0)), zone, true, LocalTime.of(7, 30)))
    }

    @Test fun noSuggestionWhenTheAlarmIsOff() {
        assertNull(WakeSuggest.suggest(tomorrow, listOf(ev(9, 0)), zone, false, null))
    }

    @Test fun suggestedWhenTheAlarmDoesntRingThatDay() {
        assertEquals(LocalTime.of(7, 30), WakeSuggest.suggest(tomorrow, listOf(ev(9, 0)), zone, true, null)!!.wakeAt)
    }

    @Test fun noSuggestionWhenTheWakeTimeWouldBeTheDayBefore() {
        assertNull(WakeSuggest.suggest(tomorrow, listOf(ev(1, 0)), zone, true, null))
    }
}
