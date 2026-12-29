package com.geminidate.app.ui

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import kotlin.math.abs

/**
 * Wraps a vertical scroller and takes over clearly sideways drags, even ones
 * that start on a tappable row (the row gets a cancel, so it doesn't click).
 * While dragging, [target] follows the finger; on release it either swipes
 * ([onSwipe] with +1 for next, −1 for previous) or springs back.
 */
class SwipeFrame @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : FrameLayout(context, attrs) {

    var onSwipe: ((dir: Int) -> Unit)? = null
    var target: View? = null

    private val cfg = ViewConfiguration.get(context)
    private val slop = cfg.scaledTouchSlop
    private val minFling = cfg.scaledMinimumFlingVelocity * 4
    private val minDistance = 72 * resources.displayMetrics.density

    private var downX = 0f
    private var downY = 0f
    private var dragging = false
    private var tracker: VelocityTracker? = null

    private fun track(e: MotionEvent) {
        val t = tracker ?: VelocityTracker.obtain().also { tracker = it }
        t.addMovement(e)
    }

    private fun startsDrag(e: MotionEvent): Boolean {
        val dx = abs(e.x - downX)
        val dy = abs(e.y - downY)
        return dx > slop && dx > dy * 1.5f
    }

    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.x; downY = e.y; dragging = false
                tracker?.clear()
                track(e)
            }
            MotionEvent.ACTION_MOVE -> {
                track(e)
                if (!dragging && startsDrag(e)) {
                    dragging = true
                    parent?.requestDisallowInterceptTouchEvent(true)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> dragging = false
        }
        return dragging
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        track(e)
        when (e.actionMasked) {
            // Reached only when nothing under the finger took the touch (empty space).
            MotionEvent.ACTION_DOWN -> { downX = e.x; downY = e.y; dragging = false }
            MotionEvent.ACTION_MOVE -> {
                if (!dragging && startsDrag(e)) {
                    dragging = true
                    parent?.requestDisallowInterceptTouchEvent(true)
                }
                if (dragging) follow(e.x - downX)
            }
            MotionEvent.ACTION_UP -> {
                if (dragging) release(e.x - downX)
                dragging = false
                recycle()
            }
            MotionEvent.ACTION_CANCEL -> {
                if (dragging) springBack()
                dragging = false
                recycle()
            }
        }
        return true
    }

    /** Content trails the finger at a third of its speed and fades a little. */
    private fun follow(dx: Float) {
        val t = target ?: return
        t.animate().cancel()
        t.translationX = dx / 3f
        t.alpha = 1f - (abs(dx) / width.coerceAtLeast(1)).coerceAtMost(0.6f)
    }

    private fun release(dx: Float) {
        val vx = tracker?.let { it.computeCurrentVelocity(1000); it.xVelocity } ?: 0f
        val flung = abs(vx) > minFling && (vx < 0) == (dx < 0)
        if (abs(dx) > minDistance || flung) onSwipe?.invoke(if (dx < 0) 1 else -1) else springBack()
    }

    private fun springBack() {
        target?.animate()?.translationX(0f)?.alpha(1f)?.setDuration(Motion.MEDIUM)?.setInterpolator(Motion.ease)?.start()
    }

    private fun recycle() {
        tracker?.recycle()
        tracker = null
    }
}
