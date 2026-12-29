package com.geminidate.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class SuggestTest {
    // Tuesday 29 December 2026, 10:00
    private val now = LocalDateTime.of(2026, 12, 29, 10, 0)

    @Test fun dayAndTime() {
        val o = Suggest.offer("Clinic", "Dentist appointment on Friday at 3pm", now)!!
        assertEquals("Dentist appointment", o.title)
        assertEquals(LocalDate.of(2027, 1, 1), o.date)
        assertEquals(LocalTime.of(15, 0), o.time)
    }

    @Test fun timeOnlyMeansLaterToday() {
        val o = Suggest.offer("Sam", "Call me at 5pm", now)!!
        assertEquals(now.toLocalDate(), o.date)
        assertEquals(LocalTime.of(17, 0), o.time)
        // 9am has gone: no offer rather than a guess at tomorrow.
        assertNull(Suggest.offer("Sam", "Call me at 9am", now))
    }

    @Test fun senderWhenTheRestIsTooShort() {
        assertEquals("Sam", Suggest.offer("Sam", "at 5pm?", now)!!.title)
    }

    @Test fun noOffers() {
        assertNull(Suggest.offer("Bank", "Your OTP is 4821, valid till 10:30", now))
        assertNull(Suggest.offer("Sam", "Lunch was great", now))
        assertNull(Suggest.offer("Sam", "", now))
    }

    @Test fun onlyWithinTwoMonths() {
        val soon = now.toLocalDate().plusDays(50)
        val far = now.toLocalDate().plusDays(70)
        fun msg(d: java.time.LocalDate) = "Party on ${d.dayOfMonth} ${d.month.name.lowercase().take(3)} at 7pm"
        assertEquals(soon, Suggest.offer("Sam", msg(soon), now)?.date)
        assertNull(Suggest.offer("Sam", msg(far), now))
    }

    @Test fun longTitlesAreCut() {
        val o = Suggest.offer(null, "Reminder ".repeat(12) + "tomorrow at 9am", now)
        assertNotNull(o)
        assertEquals(60, o!!.title.length)
    }

    @Test fun sameMessageSameKey() {
        assertEquals(Suggest.key("a", "Call at 5pm "), Suggest.key("a", "call at 5PM"))
    }
}
