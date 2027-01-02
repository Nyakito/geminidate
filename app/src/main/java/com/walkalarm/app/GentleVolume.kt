package com.walkalarm.app

import android.content.Context
import android.media.AudioManager
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.walkalarm.app.core.AlarmStyle

/**
 * Gentle rings at the phone's own alarm volume and never forces it up. So when Gentle is picked
 * and that volume is under 70%, this card says so, with a button that turns it up.
 */
object GentleVolume {

    private fun audio(c: Context) = c.getSystemService(AudioManager::class.java)

    fun isLow(c: Context): Boolean {
        val a = audio(c) ?: return false
        return AlarmStyle.gentleVolumeLow(a.getStreamVolume(AudioManager.STREAM_ALARM), a.getStreamMaxVolume(AudioManager.STREAM_ALARM))
    }

    private fun percent(c: Context): Int {
        val a = audio(c) ?: return 100
        val max = a.getStreamMaxVolume(AudioManager.STREAM_ALARM).coerceAtLeast(1)
        return a.getStreamVolume(AudioManager.STREAM_ALARM) * 100 / max
    }

    /** Raises the alarm volume to 70% (never lowers it). False if Android wouldn't allow it. */
    private fun raise(c: Context): Boolean {
        val a = audio(c) ?: return false
        val target = AlarmStyle.gentleVolumeTarget(a.getStreamMaxVolume(AudioManager.STREAM_ALARM))
        try {
            if (a.getStreamVolume(AudioManager.STREAM_ALARM) < target) {
                // FLAG_SHOW_UI: the phone's own volume bar shows it went up.
                a.setStreamVolume(AudioManager.STREAM_ALARM, target, AudioManager.FLAG_SHOW_UI)
            }
        } catch (e: SecurityException) {
            Log.w("GentleVolume", "Can't set alarm volume (Do Not Disturb?)", e)
        }
        return !isLow(c)
    }

    /**
     * Puts the card in [box] if [show] and the volume is low, and empties [box] otherwise.
     * [changed] runs after the button turned the volume up.
     */
    fun bind(c: Context, box: ViewGroup, show: Boolean, changed: () -> Unit = {}) {
        box.removeAllViews()
        if (!show || !isLow(c)) {
            box.visibility = View.GONE
            return
        }
        box.visibility = View.VISIBLE
        val card = LayoutInflater.from(c).inflate(R.layout.card_volume_low, box, false)
        val p = percent(c)
        card.findViewById<TextView>(R.id.volume_label).text = c.getString(R.string.gentle_volume_label, p)
        card.findViewById<TextView>(R.id.volume_title).setText(
            if (p == 0) R.string.gentle_volume_title_mute else R.string.gentle_volume_title,
        )
        card.findViewById<TextView>(R.id.volume_body).text =
            if (p == 0) c.getString(R.string.gentle_volume_body_mute) else c.getString(R.string.gentle_volume_body, p)
        card.findViewById<View>(R.id.volume_fix).setOnClickListener {
            it.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
            raise(c)
            bind(c, box, show, changed)
            changed()
        }
        box.addView(card)
    }
}
