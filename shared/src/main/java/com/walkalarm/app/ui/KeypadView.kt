package com.walkalarm.app.ui

import android.content.Context
import android.util.AttributeSet
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.walkalarm.shared.R

/** 1–9, 00, 0, backspace: round outlined keys with dot-matrix labels. */
class KeypadView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : LinearLayout(context, attrs) {

    var onKey: ((String) -> Unit)? = null

    init {
        orientation = VERTICAL
        val d = resources.displayMetrics.density
        val keySize = (68 * d).toInt()
        val gap = (10 * d).toInt()
        val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("00", "0", "<"))
        for ((ri, row) in rows.withIndex()) {
            val line = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_HORIZONTAL
            }
            for ((ci, key) in row.withIndex()) {
                val cell = FrameLayout(context).apply {
                    setBackgroundResource(R.drawable.key_circle)
                    isClickable = true
                    isFocusable = true
                    contentDescription = if (key == "<") "Delete" else key
                    setOnClickListener { onKey?.invoke(key) }
                    setOnLongClickListener {
                        if (key == "<") { onKey?.invoke("CLEAR"); true } else false
                    }
                }
                val label = DotMatrixView(context).apply {
                    text = key
                    showDim = false
                }
                cell.addView(label, FrameLayout.LayoutParams(keySize, (16 * d).toInt(), Gravity.CENTER))
                val lp = LayoutParams(keySize, keySize)
                if (ci > 0) lp.marginStart = gap * 2
                line.addView(cell, lp)
            }
            val lp = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
            if (ri > 0) lp.topMargin = gap
            addView(line, lp)
        }
    }
}
