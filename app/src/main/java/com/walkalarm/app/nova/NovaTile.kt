package com.walkalarm.app.nova

import android.app.PendingIntent
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.walkalarm.app.MainActivity
import com.walkalarm.app.R

/**
 * NovaMode in Control Centre (Quick Settings). Off: a tap opens the Nova setup
 * (name and break length). On: it shows what's running ("Training", "Break")
 * and a tap goes back to the counter, where End and Break are.
 */
class NovaTile : TileService() {

    companion object {
        private const val PREFS = "nova_tile"

        /** Asks the tile to redraw; call whenever NovaMode starts, pauses or ends. */
        fun update(c: Context) {
            runCatching { requestListeningState(c, ComponentName(c, NovaTile::class.java)) }
        }

        /**
         * Android 13+ can offer to add the tile to Control Centre in one tap.
         * Asked once, the first time the user turns NovaMode on.
         */
        fun offerToAdd(c: Context) {
            if (Build.VERSION.SDK_INT < 33) return
            val prefs = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            if (prefs.getBoolean("asked", false)) return
            prefs.edit().putBoolean("asked", true).apply()
            runCatching {
                c.getSystemService(StatusBarManager::class.java).requestAddTileService(
                    ComponentName(c, NovaTile::class.java),
                    c.getString(R.string.nova_tile_label),
                    Icon.createWithResource(c, R.drawable.ic_nova),
                    c.mainExecutor,
                ) { }
            }
        }
    }

    override fun onStartListening() {
        super.onStartListening()
        render()
    }

    override fun onTileAdded() {
        super.onTileAdded()
        render()
    }

    private fun render() {
        val tile = qsTile ?: return
        val s = NovaStore(this).load()
        tile.state = if (s != null) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.nova_tile_label)
        tile.icon = Icon.createWithResource(this, R.drawable.ic_nova)
        if (Build.VERSION.SDK_INT >= 29) {
            tile.subtitle = when {
                s == null -> getString(R.string.nova_tile_off)
                s.onBreak -> getString(R.string.nova_break)
                s.name.isNotEmpty() -> s.name
                else -> getString(R.string.nova_tile_on)
            }
        }
        tile.updateTile()
    }

    override fun onClick() {
        super.onClick()
        val open = if (NovaControl.isOn(this)) {
            Intent(this, NovaActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } else {
            MainActivity.intent(this, MainActivity.TAB_TIMER).putExtra(MainActivity.EXTRA_NOVA_SETUP, true)
        }
        val go = Runnable { launch(open) }
        if (isLocked) unlockAndRun(go) else go.run()
    }

    @Suppress("DEPRECATION")
    private fun launch(i: Intent) {
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(
                PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            )
        } else {
            startActivityAndCollapse(i)
        }
    }
}
