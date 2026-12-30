package com.geminidate.app.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.Year

/**
 * A birthday as the phone's contacts hold it. [key] is the contact's lookup key and [raw] the raw
 * contact holding the date. Neither is enough alone: the lookup key changes when a contact made on
 * the phone first syncs to an account ("3455r2423-…" becomes "3455i4724…"), while the raw id stays.
 */
data class Born(val key: String, val name: String, val month: Int, val day: Int, val year: Int? = null, val raw: Long = 0)

/**
 * Keeps one yearly reminder per contact birthday: adds new ones, follows renames and
 * changed dates, drops ones that went away, and leaves alone any you deleted here.
 * Plain Kotlin, so it is tested without a phone.
 */
object BirthdayPlan {
    const val PREFIX = "contact:"
    val AT: LocalTime = LocalTime.of(9, 0)

    /** "contact:<lookup key> <raw id>"; lookup keys hold no spaces. Older rows have no raw id. */
    fun source(b: Born) = PREFIX + b.key + (if (b.raw > 0) " ${b.raw}" else "")
    fun keyOf(r: Reminder): String? = r.source?.takeIf { it.startsWith(PREFIX) }?.removePrefix(PREFIX)?.substringBefore(' ')
    fun rawOf(r: Reminder): Long? = r.source?.takeIf { it.startsWith(PREFIX) }?.substringAfter(' ', "")?.toLongOrNull()

    /** What to remember when you delete [r] here, so neither of its ids brings it back. */
    fun skipKeys(r: Reminder): Set<String> = setOfNotNull(keyOf(r), rawOf(r)?.let { "raw:$it" })
    private fun skipped(b: Born, skipped: Set<String>) = b.key in skipped || (b.raw > 0 && "raw:${b.raw}" in skipped)

    /** What Android stores ("1990-03-14", "--03-14", "--0314", "19900314", "1990-03-14T00:00:00Z") as month, day and year. */
    fun parse(stored: String?): Triple<Int, Int, Int?>? {
        val t = stored?.trim()?.substringBefore('T') ?: return null
        val m = Regex("""^(\d{4}|-)-?(\d{2})-?(\d{2})$""").find(t)
            ?: Regex("""^(--)(\d{2})-?(\d{2})$""").find(t) ?: return null
        val year = m.groupValues[1].toIntOrNull()?.takeIf { it in 1850..2200 }
        val month = m.groupValues[2].toInt()
        val day = m.groupValues[3].toInt()
        if (month !in 1..12 || day < 1 || day > java.time.Month.of(month).maxLength()) return null
        return Triple(month, day, year)
    }

    private fun on(year: Int, month: Int, day: Int): LocalDate =
        if (month == 2 && day == 29 && !Year.isLeap(year.toLong())) LocalDate.of(year, 2, 28) else LocalDate.of(year, month, day)

    /** The next day it rings at [time]: today if that's still ahead, else this year's or next year's. */
    fun next(month: Int, day: Int, time: LocalTime, now: LocalDateTime): LocalDate {
        val d = on(now.year, month, day)
        return if (d.atTime(time).isAfter(now)) d else on(now.year + 1, month, day)
    }

    fun title(name: String) = "${name.trim()}'s birthday"

    data class Changes(val add: List<Reminder>, val update: List<Reminder>, val remove: List<Reminder>) {
        val none get() = add.isEmpty() && update.isEmpty() && remove.isEmpty()
    }

    fun plan(existing: List<Reminder>, people: List<Born>, skipped: Set<String>, now: LocalDateTime): Changes {
        val mine = existing.filter { keyOf(it) != null }
        val byKey = mine.groupBy { keyOf(it)!! }
        val byRaw = mine.filter { rawOf(it) != null }.groupBy { rawOf(it)!! }
        val wanted = people.filter { it.key.isNotEmpty() && it.name.isNotBlank() && !skipped(it, skipped) }.distinctBy { it.key }
        val add = ArrayList<Reminder>()
        val update = ArrayList<Reminder>()
        val keep = HashSet<Long>()
        for (b in wanted) {
            // Same lookup key, or the same raw contact under a new key.
            val have = (byKey[b.key].orEmpty() + (if (b.raw > 0) byRaw[b.raw].orEmpty() else emptyList()))
                .firstOrNull { it.id !in keep }
            if (have == null) {
                add += Reminder(title = title(b.name), date = next(b.month, b.day, AT, now), time = AT, repeat = Repeat.YEARLY,
                    category = Category.SOCIAL, source = source(b))
                continue
            }
            keep += have.id
            // Your own time and sound stay; the name, the day and the ids follow the contact.
            val date = next(b.month, b.day, have.time, now)
            val changed = have.copy(title = title(b.name), date = date, repeat = Repeat.YEARLY, source = source(b))
            if (changed != have) update += changed
        }
        // Gone from contacts, a second copy of one, or one you deleted here.
        val remove = mine.filter { it.id !in keep }
        return Changes(add, update, remove)
    }
}
