package com.walkalarm.app.ui

import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout

/** Full-screen in-app panel that replaces system dialogs. */
class Overlay(private val host: FrameLayout) {

    private var onClose: (() -> Unit)? = null

    val isShowing: Boolean get() = host.visibility == View.VISIBLE

    fun show(layout: Int, onClose: (() -> Unit)? = null): View {
        host.removeAllViews()
        val v = LayoutInflater.from(host.context).inflate(layout, host, false)
        host.addView(v)
        host.visibility = View.VISIBLE
        host.alpha = 0f
        host.animate().alpha(1f).setDuration(120).start()
        this.onClose = onClose
        return v
    }

    fun hide() {
        if (!isShowing) return
        host.visibility = View.GONE
        host.removeAllViews()
        onClose?.invoke()
        onClose = null
    }
}
