package com.walkalarm.app.core

/**
 * How the wake alarm rings and what turns it off. Chosen in Settings; GeminiDate's
 * walk reminders always ring as a walk, whatever is chosen here.
 */
enum class AlarmStyle(val key: String) {
    /** Loud, torch on, no stop or snooze: walk [walkMetres] to turn it off. */
    WALK("walk"),

    /** Loud, no torch: solve [Sums.COUNT] sums on the keypad to turn it off. */
    SUMS("sums"),

    /** A soft chime that fades in; hold Stop to turn it off, or snooze. */
    GENTLE("gentle");

    /** Whether the ring forces the alarm volume to full and volume keys only boost it. */
    val loud: Boolean get() = this != GENTLE

    companion object {
        fun from(key: String?): AlarmStyle = entries.firstOrNull { it.key == key } ?: WALK

        /** Walk distances to choose from, metres. */
        val WALK_CHOICES = listOf(20, 50, 100)
        const val WALK_DEFAULT = 50
        fun walkMetres(stored: Int): Int = if (stored in WALK_CHOICES) stored else WALK_DEFAULT

        /** Snooze lengths for Gentle, minutes. */
        val SNOOZE_CHOICES = listOf(5, 10, 15)
        const val SNOOZE_DEFAULT = 10
        fun snoozeMinutes(stored: Int): Int = if (stored in SNOOZE_CHOICES) stored else SNOOZE_DEFAULT

        /** How long Gentle takes to fade from a whisper to the phone's alarm volume. */
        const val GENTLE_FADE_S = 90.0
        /** Gentle's starting loudness (0..1), before the fade. */
        const val GENTLE_START = 0.08
        /** How long the Stop button must be held, ms. */
        const val HOLD_TO_STOP_MS = 1500L

        /** Gentle's loudness after [seconds] of ringing, 0..1: a smooth rise, then steady. */
        fun gentleLevel(seconds: Double): Double {
            val t = (seconds / GENTLE_FADE_S).coerceIn(0.0, 1.0)
            val eased = t * t * (3 - 2 * t) // smoothstep
            return GENTLE_START + (1 - GENTLE_START) * eased
        }
    }
}

/**
 * Sums to solve to stop the alarm: awake enough to add two-digit numbers.
 * [random] picks the numbers; pass a seeded one in tests.
 */
class Sums(private val random: kotlin.random.Random = kotlin.random.Random.Default) {

    data class Sum(val a: Int, val b: Int, val op: Char) {
        val answer: Int get() = if (op == '+') a + b else a * b
        val text: String get() = "$a${if (op == '+') "+" else "x"}$b"
    }

    var solved = 0
        private set
    var current: Sum = next()
        private set

    val done: Boolean get() = solved >= COUNT

    /** Checks [answer] against the current sum. Right moves to the next sum; wrong makes a new one. */
    fun answer(answer: Int): Boolean {
        if (done) return true
        val right = answer == current.answer
        if (right) solved++
        current = next()
        return right
    }

    private fun next(): Sum =
        if (random.nextInt(3) == 0) Sum(random.nextInt(3, 10), random.nextInt(3, 10), 'x')
        else Sum(random.nextInt(12, 60), random.nextInt(12, 40), '+')

    companion object {
        const val COUNT = 3
    }
}
