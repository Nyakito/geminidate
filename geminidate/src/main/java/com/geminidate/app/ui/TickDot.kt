package com.geminidate.app.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import kotlin.math.min

/**
 * A task's tick: a ring that fills with a dot when done. A priority task's ring
 * is red. Filling animates with a quick overshoot-free grow.
 */
class TickDot @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {

    private val d = resources.displayMetrics.density
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * d
        color = WHITE_DIM
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }

    /** 0 = empty ring, 1 = filled. */
    private var amount = 0f
    private var anim: ValueAnimator? = null

    var priority: Boolean = false
        set(v) { field = v; ring.color = if (v) RED else WHITE_DIM; invalidate() }

    var checked: Boolean = false
        private set

    fun setChecked(on: Boolean, animate: Boolean) {
        checked = on
        anim?.cancel()
        if (!animate) { amount = if (on) 1f else 0f; invalidate(); return }
        anim = ValueAnimator.ofFloat(amount, if (on) 1f else 0f).apply {
            duration = Motion.SHORT + 40
            interpolator = Motion.ease
            addUpdateListener { amount = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val s = (24 * d).toInt() + maxOf(paddingLeft + paddingRight, paddingTop + paddingBottom)
        setMeasuredDimension(resolveSize(s, widthMeasureSpec), resolveSize(s, heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        // Draw inside the padding: the padding only widens the touch target.
        val w = width - paddingLeft - paddingRight
        val h = height - paddingTop - paddingBottom
        val cx = paddingLeft + w / 2f
        val cy = paddingTop + h / 2f
        val r = min(w, h) / 2f - ring.strokeWidth
        canvas.drawCircle(cx, cy, r, ring)
        if (amount > 0f) canvas.drawCircle(cx, cy, (r - 3 * d) * amount, fill)
    }

    private companion object {
        const val WHITE_DIM = 0x99FFFFFF.toInt()
        const val RED = 0xFFD71921.toInt()
    }
}
