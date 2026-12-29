package com.geminidate.app.plan

import android.app.PendingIntent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.geminidate.app.MainActivity
import com.geminidate.app.R
import com.geminidate.app.core.Plan
import com.geminidate.app.core.TaskLogic
import com.geminidate.app.data.TaskStore
import java.time.LocalDate

/**
 * GeminiDate in Control Centre: shows how many of today's tasks are left, and
 * a tap opens the plan (today's list, or tomorrow's from mid-afternoon on).
 * A long-press opens GeminiDate.
 */
class PlanTile : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        val tile = qsTile ?: return
        val today = LocalDate.now()
        val left = runCatching {
            TaskLogic.forDay(TaskStore.get(this).all(), today, today).count { !Plan.isWakeTask(it) }
        }.getOrDefault(0)
        tile.label = getString(R.string.tile_plan)
        tile.icon = Icon.createWithResource(this, R.drawable.ic_stat)
        tile.state = if (left > 0) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= 29) {
            tile.subtitle = if (left > 0) getString(R.string.tile_left, left) else getString(R.string.tile_all_done)
        }
        tile.updateTile()
    }

    @Suppress("DEPRECATION")
    override fun onClick() {
        super.onClick()
        val go = Runnable {
            val i = MainActivity.planIntent(this)
            if (Build.VERSION.SDK_INT >= 34) {
                startActivityAndCollapse(PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            } else {
                startActivityAndCollapse(i)
            }
        }
        if (isLocked) unlockAndRun(go) else go.run()
    }
}
