package com.geminidate.app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.MotionEvent
import kotlin.math.abs
import android.view.View
import com.geminidate.app.core.Agenda
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

/**
 * A month as a 7-column grid. Today's number is red, the selected day sits in
 * a white disc, and days with anything on get a small dot underneath.
 */
class MonthGridView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {

    var onPick: ((LocalDate) -> Unit)? = null

    var month: YearMonth = YearMonth.now()
        set(v) { field = v; cells = Agenda.monthCells(v, firstDay); requestLayout(); invalidate() }

    var selected: LocalDate? = null
        set(v) { field = v; invalidate() }

    var today: LocalDate = LocalDate.now()
        set(v) { field = v; invalidate() }

    var busy: Set<LocalDate> = emptySet()
        set(v) { field = v; invalidate() }

    private val firstDay: DayOfWeek = WeekFields.of(Locale.getDefault()).firstDayOfWeek
    private var cells: List<LocalDate?> = Agenda.monthCells(month, firstDay)

    private val d = resources.displayMetrics.density
    private val headH = 28 * d
    private val rowH = 44 * d

    private val num = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = context.resources.getFont(com.geminidate.app.R.font.space_grotesk)
        textSize = 14 * resources.displayMetrics.scaledDensity
        textAlign = Paint.Align.CENTER
    }
    private val head = Paint(num).apply {
        textSize = 10 * resources.displayMetrics.scaledDensity
        color = GREY
        letterSpacing = 0.1f
    }
    private val disc = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = WHITE }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val h = headH + rowH * (cells.size / 7)
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), resolveSize(h.toInt(), heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        val colW = width / 7f
        for (i in 0 until 7) {
            val dow = firstDay.plus(i.toLong())
            val label = dow.getDisplayName(TextStyle.NARROW, Locale.getDefault()).uppercase()
            canvas.drawText(label, colW * (i + 0.5f), headH * 0.6f, head)
        }
        val textOff = (num.descent() + num.ascent()) / 2
        cells.forEachIndexed { i, date ->
            if (date == null) return@forEachIndexed
            val cx = colW * (i % 7 + 0.5f)
            val cy = headH + rowH * (i / 7) + rowH * 0.45f
            val isSel = date == selected
            // Selected today keeps its red, as a red disc.
            if (isSel) {
                disc.color = if (date == today) RED else WHITE
                canvas.drawCircle(cx, cy, 16 * d, disc)
            }
            num.color = when {
                isSel && date == today -> WHITE
                isSel -> BLACK
                date == today -> RED
                date.isBefore(today) -> GREY
                else -> WHITE
            }
            canvas.drawText(date.dayOfMonth.toString(), cx, cy - textOff, num)
            if (date in busy) {
                dot.color = if (isSel && date == today) WHITE else if (isSel) BLACK else if (date == today) RED else WHITE
                canvas.drawCircle(cx, cy + (if (isSel) 10 else 13) * d, 1.8f * d, dot)
            }
        }
    }

    /** A sideways swipe on the grid: +1 for the next month, −1 for the previous one. */
    var onSwipe: ((dir: Int) -> Unit)? = null

    private var downX = 0f
    private var downY = 0f
    private var swiping = false
    private val touchSlop = android.view.ViewConfiguration.get(context).scaledTouchSlop

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { downX = e.x; downY = e.y; swiping = false; return true }
            MotionEvent.ACTION_MOVE -> {
                val dx = e.x - downX
                if (!swiping && onSwipe != null && abs(dx) > touchSlop * 2 && abs(dx) > abs(e.y - downY) * 1.5f) {
                    swiping = true
                    // Keep the scrolling list around the grid from taking over.
                    parent?.requestDisallowInterceptTouchEvent(true)
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> { swiping = false; return true }
        }
        if (e.actionMasked != MotionEvent.ACTION_UP) return super.onTouchEvent(e)
        if (swiping) {
            swiping = false
            val dx = e.x - downX
            if (abs(dx) > 48 * resources.displayMetrics.density) onSwipe?.invoke(if (dx < 0) 1 else -1)
            return true
        }
        if (abs(e.x - downX) > touchSlop || abs(e.y - downY) > touchSlop) return true
        if (e.y < headH) return true
        val col = (e.x / (width / 7f)).toInt().coerceIn(0, 6)
        val row = ((e.y - headH) / rowH).toInt()
        val date = cells.getOrNull(row * 7 + col) ?: return true
        selected = date
        Motion.tick(this)
        onPick?.invoke(date)
        performClick()
        return true
    }

    override fun performClick(): Boolean = super.performClick()

    private companion object {
        const val WHITE = 0xFFFFFFFF.toInt()
        const val BLACK = 0xFF000000.toInt()
        const val GREY = 0xFF8A8A8A.toInt()
        const val RED = 0xFFD71921.toInt()
    }
}
