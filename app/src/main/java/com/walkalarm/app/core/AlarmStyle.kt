package com.walkalarm.app.core

/**
 * How the wake alarm rings and what turns it off. Chosen in Settings; GeminiDate's
 * walk reminders always ring as a walk, whatever is chosen here.
 */
enum class AlarmStyle(val key: String) {
    /** Loud, torch on, no stop or snooze: walk [walkMetres] to turn it off. */
    WALK("walk"),

    /** Loud, no torch: solve [Sums.COUNT] sums on the keypad to turn it off, Normal or Difficult. */
    SUMS("sums"),

    /** A soft sound ([GentleSound]) that fades in; hold Stop to turn it off, or snooze. */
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
        /** Gentle doesn't force the alarm volume, so below this share of full it warns you. */
        const val GENTLE_MIN_VOLUME = 0.7

        /** True if an alarm volume of [volume] out of [max] is too quiet for Gentle to wake you. */
        fun gentleVolumeLow(volume: Int, max: Int): Boolean = max > 0 && volume < gentleVolumeTarget(max)

        /** The lowest alarm volume step Gentle is happy with: 70% of [max], rounded up. */
        fun gentleVolumeTarget(max: Int): Int = kotlin.math.ceil(max * GENTLE_MIN_VOLUME - 1e-9).toInt()

        /** Sums' loudness (0..1) before any wrong answer, and how much each one adds. */
        const val SUMS_START = 0.6
        const val SUMS_STEP = 0.1

        /** Sums' loudness after [wrong] wrong answers: 60%, then louder each time, up to full. */
        fun sumsLevel(wrong: Int): Double = (SUMS_START + SUMS_STEP * wrong.coerceAtLeast(0)).coerceAtMost(1.0)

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

/** The sounds Gentle can ring with, made by tools/make_gentle_sounds.py. Chime unless changed. */
enum class GentleSound(val key: String) {
    CHIME("chime"), MARIMBA("marimba"), MUSIC_BOX("music_box"), BIRDS("birds"), HARP("harp");

    companion object {
        fun from(key: String?): GentleSound = entries.firstOrNull { it.key == key } ?: CHIME
    }
}

/**
 * Sums to solve to stop the alarm: [COUNT] of them, so you're properly awake.
 * Normal: two-digit additions and single-digit times tables. [hard]: bigger
 * additions, subtractions, and two-digit times single-digit.
 * [random] picks the numbers; pass a seeded one in tests.
 */
class Sums(private val random: kotlin.random.Random = kotlin.random.Random.Default, val hard: Boolean = false) {

    data class Sum(val a: Int, val b: Int, val op: Char) {
        val answer: Int get() = when (op) {
            '+' -> a + b
            '-' -> a - b
            else -> a * b
        }
        val text: String get() = "$a$op$b"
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

    private fun next(): Sum = if (hard) {
        when (random.nextInt(3)) {
            0 -> Sum(random.nextInt(35, 100), random.nextInt(25, 100), '+')
            1 -> random.nextInt(50, 100).let { a -> Sum(a, random.nextInt(12, a - 4), '-') }
            else -> Sum(random.nextInt(12, 26), random.nextInt(3, 10), 'x')
        }
    } else {
        if (random.nextInt(3) == 0) Sum(random.nextInt(3, 10), random.nextInt(3, 10), 'x')
        else Sum(random.nextInt(12, 60), random.nextInt(12, 40), '+')
    }

    companion object {
        const val COUNT = 10
    }
}
