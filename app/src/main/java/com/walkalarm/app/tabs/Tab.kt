package com.walkalarm.app.tabs

import android.view.View

/** One page of the main screen. */
interface Tab {
    val view: View
    /** The tab became visible (or the activity resumed with it visible). */
    fun onShow() {}
    /** The tab was hidden (or the activity paused). */
    fun onHide() {}
}
