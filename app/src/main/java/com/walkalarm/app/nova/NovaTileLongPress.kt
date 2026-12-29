package com.walkalarm.app.nova

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/**
 * Long-press on the NovaMode tile (Android sends its "tile preferences"
 * intent here): the counter if a session is running, otherwise the Nova setup.
 * Shows nothing itself.
 */
class NovaTileLongPress : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startActivity(
            if (NovaControl.isOn(this)) Intent(this, NovaActivity::class.java)
            else NovaTile.setupIntent(this)
        )
        finish()
    }
}
