package com.geminidate.app.ui

import android.os.Build
import android.transition.AutoTransition
import android.transition.TransitionManager
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.animation.PathInterpolator

/**
 * The app's motion and haptics in one place, so everything moves alike:
 * 150–250 ms, decelerating, no bounce.
 */
object Motion {

    const val SHORT = 150L
    const val MEDIUM = 220L

    /** Fast out, slow in: the curve every movement uses. */
    val ease = PathInterpolator(0.2f, 0f, 0f, 1f)
    private val decel = DecelerateInterpolator(1.6f)

    private fun dp(v: View, x: Float) = x * v.resources.displayMetrics.density

    /** A newly shown tab fades in and rises slightly. */
    fun enterTab(v: View) {
        v.animate().cancel()
        v.alpha = 0f
        v.translationY = dp(v, 14f)
        v.animate().alpha(1f).translationY(0f).setDuration(MEDIUM).setInterpolator(ease).start()
    }

    /** A panel slides up from below while the overlay fades in. */
    fun enterPanel(v: View) {
        v.translationY = dp(v, 56f)
        v.alpha = 0f
        v.animate().translationY(0f).alpha(1f).setDuration(MEDIUM).setInterpolator(ease).start()
    }

    /** Slides a panel back down, then runs [end] (which hides the overlay). */
    fun exitPanel(v: View, end: () -> Unit) {
        v.animate().cancel()
        v.animate().translationY(dp(v, 40f)).alpha(0f).setDuration(SHORT).setInterpolator(decel)
            .withEndAction(end).start()
    }

    /**
     * Swaps a page's content sideways: [dir] is +1 to go forward (content leaves
     * to the left), −1 to go back. [swap] rebuilds the content at the midpoint.
     */
    fun slideSwap(v: View, dir: Int, swap: () -> Unit) {
        val dist = dp(v, 36f)
        v.animate().cancel()
        v.animate().translationX(-dir * dist).alpha(0f).setDuration(110).setInterpolator(decel)
            .withEndAction {
                swap()
                v.translationX = dir * dist
                v.animate().translationX(0f).alpha(1f).setDuration(MEDIUM).setInterpolator(ease).start()
            }.start()
    }

    /** Animate the next layout change in [root]: rows moving, appearing, leaving. */
    fun list(root: ViewGroup) {
        TransitionManager.beginDelayedTransition(root, AutoTransition().apply {
            duration = MEDIUM
            interpolator = ease
            ordering = AutoTransition.ORDERING_TOGETHER
        })
    }

    /** Light tick: selection changed, page changed. */
    fun tick(v: View) {
        v.performHapticFeedback(
            if (Build.VERSION.SDK_INT >= 27) HapticFeedbackConstants.KEYBOARD_PRESS
            else HapticFeedbackConstants.VIRTUAL_KEY
        )
    }

    /** Firmer confirm: something was added or ticked off. */
    fun confirm(v: View) {
        v.performHapticFeedback(
            if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM
            else HapticFeedbackConstants.LONG_PRESS
        )
    }

    /** A small press-down when touched, released on lift. Applied to tappable rows and pills. */
    fun pressable(v: View) {
        v.setOnTouchListener { view, ev ->
            when (ev.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN ->
                    view.animate().scaleX(0.97f).scaleY(0.97f).setDuration(90).setInterpolator(ease).start()
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL ->
                    view.animate().scaleX(1f).scaleY(1f).setDuration(SHORT).setInterpolator(ease).start()
            }
            false
        }
    }
}
