package com.geminidate.app.ui

import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.View
import android.view.ViewGroup
import com.geminidate.app.R

/**
 * Makes the rows of one list section look like a single rounded card, as in O'clock: each row
 * gets its own grey background, the outer corners of the group are round and the rows between
 * are split by a 2 dp gap. The rows stay direct children of their list, so list animations
 * still move them.
 */
object Cards {
    private const val OUTER_DP = 22f
    private const val INNER_DP = 6f
    private const val GAP_DP = 2
    private const val SIDE_DP = 16

    fun group(rows: List<View>) {
        for ((i, v) in rows.withIndex()) style(v, first = i == 0, last = i == rows.size - 1)
    }

    fun style(v: View, first: Boolean = true, last: Boolean = true) {
        val d = v.resources.displayMetrics.density
        val top = (if (first) OUTER_DP else INNER_DP) * d
        val bottom = (if (last) OUTER_DP else INNER_DP) * d
        val shape = GradientDrawable().apply {
            setColor(v.context.getColor(R.color.card))
            cornerRadii = floatArrayOf(top, top, top, top, bottom, bottom, bottom, bottom)
        }
        v.background = RippleDrawable(ColorStateList.valueOf(0x22FFFFFF), shape, null)
        val side = (SIDE_DP * d).toInt()
        v.setPaddingRelative(side, v.paddingTop, side, v.paddingBottom)
        (v.layoutParams as? ViewGroup.MarginLayoutParams)?.let {
            it.topMargin = if (first) 0 else (GAP_DP * d).toInt()
            it.bottomMargin = 0
            v.layoutParams = it
        }
    }
}
