package com.walkalarm.app

import android.content.Context
import com.walkalarm.app.core.AlarmStyle
import com.walkalarm.app.core.GentleSound
import com.walkalarm.app.core.Sums
import com.walkalarm.app.ui.DotArt

/** How each alarm type and Gentle sound is named, described, drawn and heard. */
object Styles {

    fun name(c: Context, style: AlarmStyle, store: AlarmStore): String = when (style) {
        AlarmStyle.WALK -> c.getString(R.string.style_walk_name, store.walkMetres)
        AlarmStyle.SUMS -> c.getString(R.string.style_sums_name, c.getString(difficulty(store.sumsHard)))
        AlarmStyle.GENTLE -> c.getString(R.string.style_gentle_name, c.getString(soundName(store.gentleSound)))
    }

    fun desc(c: Context, style: AlarmStyle, store: AlarmStore): String = when (style) {
        AlarmStyle.WALK -> c.getString(R.string.style_walk_desc, store.walkMetres)
        AlarmStyle.SUMS -> c.getString(R.string.style_sums_desc, Sums.COUNT)
        AlarmStyle.GENTLE -> c.getString(R.string.style_gentle_desc, store.snoozeMinutes)
    }

    /** The plain name, for choosing a type before any of its options matter. */
    fun plainName(style: AlarmStyle): Int = when (style) {
        AlarmStyle.WALK -> R.string.style_walk
        AlarmStyle.SUMS -> R.string.style_sums
        AlarmStyle.GENTLE -> R.string.style_gentle
    }

    fun art(style: AlarmStyle): List<String> = when (style) {
        AlarmStyle.WALK -> DotArt.WALK
        AlarmStyle.SUMS -> DotArt.SUMS
        AlarmStyle.GENTLE -> DotArt.GENTLE
    }

    fun difficulty(hard: Boolean): Int = if (hard) R.string.sums_difficult else R.string.sums_normal

    fun soundName(s: GentleSound): Int = when (s) {
        GentleSound.CHIME -> R.string.sound_chime
        GentleSound.MARIMBA -> R.string.sound_marimba
        GentleSound.MUSIC_BOX -> R.string.sound_music_box
        GentleSound.BIRDS -> R.string.sound_birds
        GentleSound.HARP -> R.string.sound_harp
    }

    fun soundRaw(s: GentleSound): Int = when (s) {
        GentleSound.CHIME -> R.raw.gentle_chime
        GentleSound.MARIMBA -> R.raw.gentle_marimba
        GentleSound.MUSIC_BOX -> R.raw.gentle_music_box
        GentleSound.BIRDS -> R.raw.gentle_birds
        GentleSound.HARP -> R.raw.gentle_harp
    }
}
