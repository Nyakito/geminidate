package com.walkalarm.app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import kotlin.math.roundToInt

/** A row of dots that fill in from the left as progress goes from 0 to 1. */
class DotProgressView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    var progress: Double = 0.0
        set(v) { field = v.coerceIn(0.0, 1.0); invalidate() }

    var dots: Int = 16
        set(v) { field = v.coerceAtLeast(1); invalidate() }

    private val lit = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFD71921.toInt() }
    private val dim = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33FFFFFF }

    var litColor: Int
        get() = lit.color
        set(v) { lit.color = v; invalidate() }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = resolveSize((resources.displayMetrics.density * 14).toInt(), heightMeasureSpec)
        setMeasuredDimension(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        val availW = (width - paddingLeft - paddingRight).toFloat()
        val pitch = availW / dots
        val r = minOf(pitch * 0.32f, (height - paddingTop - paddingBottom) / 2f)
        val cy = paddingTop + (height - paddingTop - paddingBottom) / 2f
        val filled = (progress * dots).roundToInt()
        for (i in 0 until dots) {
            canvas.drawCircle(paddingLeft + i * pitch + pitch / 2f, cy, r, if (i < filled) lit else dim)
        }
    }
}
