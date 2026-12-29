package com.walkalarm.app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import com.walkalarm.shared.R
import kotlin.math.min

/**
 * Draws text as round dots on a 5×7 grid, with unlit dots shown faintly.
 * Digits, capital letters (lower case is shown as capitals), basic punctuation,
 * and '\n' for more lines. The view's height sets the dot size; text shrinks to fit the width.
 */
class DotMatrixView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    var text: String = ""
        set(v) {
            val nv = v.uppercase()
            if (field == nv) return
            val oldShape = shapeOf(field)
            field = nv
            // Only re-measure when the grid size changes (stopwatch updates ~30×/s).
            if (shapeOf(nv) != oldShape) requestLayout()
            invalidate()
        }

    var litColor: Int
        get() = lit.color
        set(v) { lit.color = v; invalidate() }

    var dimColor: Int
        get() = dim.color
        set(v) { dim.color = v; invalidate() }

    /** Draw the unlit dots too. */
    var showDim: Boolean = true
        set(v) { field = v; invalidate() }

    var alignStart: Boolean = false
        set(v) { field = v; invalidate() }

    private val lit = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
    private val dim = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x22FFFFFF }

    init {
        if (attrs != null) {
            val a = context.obtainStyledAttributes(attrs, R.styleable.DotMatrixView)
            a.getString(R.styleable.DotMatrixView_dmText)?.let { text = it }
            lit.color = a.getColor(R.styleable.DotMatrixView_dmLitColor, lit.color)
            dim.color = a.getColor(R.styleable.DotMatrixView_dmDimColor, dim.color)
            alignStart = a.getInt(R.styleable.DotMatrixView_dmAlign, 0) == 1
            a.recycle()
        }
    }

    private fun lines(s: String = text) = s.split('\n')

    /** Columns per line and line count: what decides the layout size. */
    private fun shapeOf(s: String): List<Int> = s.split('\n').map { columnsFor(it) }

    private fun gridRows(n: Int) = n * ROWS + (n - 1) * LINE_GAP

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val ls = lines()
        val rows = gridRows(ls.size)
        val h = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.UNSPECIFIED) {
            (resources.displayMetrics.density * 96).toInt()
        } else {
            MeasureSpec.getSize(heightMeasureSpec)
        }
        val pitch = (h - paddingTop - paddingBottom) / rows.toFloat()
        val cols = ls.maxOf { columnsFor(it) }
        val w = (cols * pitch).toInt() + paddingLeft + paddingRight
        setMeasuredDimension(resolveSize(w, widthMeasureSpec), h)
    }

    override fun onDraw(canvas: Canvas) {
        val ls = lines()
        val cols = ls.maxOf { columnsFor(it) }
        if (cols == 0) return
        val rows = gridRows(ls.size)
        val availH = (height - paddingTop - paddingBottom).toFloat()
        val availW = (width - paddingLeft - paddingRight).toFloat()
        val pitch = min(availH / rows, availW / cols)
        val r = pitch * 0.38f
        var y0 = paddingTop + (availH - rows * pitch) / 2f

        for (line in ls) {
            val lineW = columnsFor(line) * pitch
            var x0 = if (alignStart) paddingLeft.toFloat() else paddingLeft + (availW - lineW) / 2f
            for ((i, ch) in line.withIndex()) {
                val g = glyph(ch)
                val gw = g[0].length
                for (row in 0 until ROWS) {
                    for (col in 0 until gw) {
                        val on = g[row][col] == '#'
                        if (!on && !showDim) continue
                        canvas.drawCircle(
                            x0 + col * pitch + pitch / 2f,
                            y0 + row * pitch + pitch / 2f,
                            r,
                            if (on) lit else dim,
                        )
                    }
                }
                x0 += gw * pitch
                if (i < line.length - 1) x0 += pitch // one-dot gap between glyphs
            }
            y0 += (ROWS + LINE_GAP) * pitch
        }
    }

    private fun columnsFor(s: String): Int {
        if (s.isEmpty()) return 0
        return s.sumOf { glyph(it)[0].length } + (s.length - 1)
    }

    private fun glyph(c: Char): Array<String> = GLYPHS[c] ?: GLYPHS[' ']!!

    private companion object {
        const val ROWS = 7
        const val LINE_GAP = 3

        val GLYPHS: Map<Char, Array<String>> = mapOf(
            '0' to arrayOf(".###.", "#...#", "#..##", "#.#.#", "##..#", "#...#", ".###."),
            '1' to arrayOf("..#..", ".##..", "..#..", "..#..", "..#..", "..#..", ".###."),
            '2' to arrayOf(".###.", "#...#", "....#", "...#.", "..#..", ".#...", "#####"),
            '3' to arrayOf("####.", "....#", "....#", ".###.", "....#", "....#", "####."),
            '4' to arrayOf("...#.", "..##.", ".#.#.", "#..#.", "#####", "...#.", "...#."),
            '5' to arrayOf("#####", "#....", "####.", "....#", "....#", "#...#", ".###."),
            '6' to arrayOf("..##.", ".#...", "#....", "####.", "#...#", "#...#", ".###."),
            '7' to arrayOf("#####", "....#", "...#.", "..#..", ".#...", ".#...", ".#..."),
            '8' to arrayOf(".###.", "#...#", "#...#", ".###.", "#...#", "#...#", ".###."),
            '9' to arrayOf(".###.", "#...#", "#...#", ".####", "....#", "...#.", ".##.."),
            'A' to arrayOf(".###.", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"),
            'B' to arrayOf("####.", "#...#", "#...#", "####.", "#...#", "#...#", "####."),
            'C' to arrayOf(".###.", "#...#", "#....", "#....", "#....", "#...#", ".###."),
            'D' to arrayOf("####.", "#...#", "#...#", "#...#", "#...#", "#...#", "####."),
            'E' to arrayOf("#####", "#....", "#....", "####.", "#....", "#....", "#####"),
            'F' to arrayOf("#####", "#....", "#....", "####.", "#....", "#....", "#...."),
            'G' to arrayOf(".###.", "#...#", "#....", "#.###", "#...#", "#...#", ".####"),
            'H' to arrayOf("#...#", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"),
            'I' to arrayOf(".###.", "..#..", "..#..", "..#..", "..#..", "..#..", ".###."),
            'J' to arrayOf("..###", "...#.", "...#.", "...#.", "...#.", "#..#.", ".##.."),
            'K' to arrayOf("#...#", "#..#.", "#.#..", "##...", "#.#..", "#..#.", "#...#"),
            'L' to arrayOf("#....", "#....", "#....", "#....", "#....", "#....", "#####"),
            'M' to arrayOf("#...#", "##.##", "#.#.#", "#.#.#", "#...#", "#...#", "#...#"),
            'N' to arrayOf("#...#", "#...#", "##..#", "#.#.#", "#..##", "#...#", "#...#"),
            'O' to arrayOf(".###.", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."),
            'P' to arrayOf("####.", "#...#", "#...#", "####.", "#....", "#....", "#...."),
            'Q' to arrayOf(".###.", "#...#", "#...#", "#...#", "#.#.#", "#..#.", ".##.#"),
            'R' to arrayOf("####.", "#...#", "#...#", "####.", "#.#..", "#..#.", "#...#"),
            'S' to arrayOf(".####", "#....", "#....", ".###.", "....#", "....#", "####."),
            'T' to arrayOf("#####", "..#..", "..#..", "..#..", "..#..", "..#..", "..#.."),
            'U' to arrayOf("#...#", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."),
            'V' to arrayOf("#...#", "#...#", "#...#", "#...#", "#...#", ".#.#.", "..#.."),
            'W' to arrayOf("#...#", "#...#", "#...#", "#.#.#", "#.#.#", "#.#.#", ".#.#."),
            'X' to arrayOf("#...#", "#...#", ".#.#.", "..#..", ".#.#.", "#...#", "#...#"),
            'Y' to arrayOf("#...#", "#...#", ".#.#.", "..#..", "..#..", "..#..", "..#.."),
            'Z' to arrayOf("#####", "....#", "...#.", "..#..", ".#...", "#....", "#####"),
            ':' to arrayOf(".", ".", "#", ".", "#", ".", "."),
            '.' to arrayOf(".", ".", ".", ".", ".", ".", "#"),
            ',' to arrayOf(".", ".", ".", ".", ".", "#", "#"),
            '!' to arrayOf("#", "#", "#", "#", "#", ".", "#"),
            '\'' to arrayOf("#", "#", ".", ".", ".", ".", "."),
            '-' to arrayOf("...", "...", "...", "###", "...", "...", "..."),
            '+' to arrayOf(".....", "..#..", "..#..", "#####", "..#..", "..#..", "....."),
            '/' to arrayOf("....#", "....#", "...#.", "..#..", ".#...", "#....", "#...."),
            '<' to arrayOf(".....", "..#..", ".#...", "#####", ".#...", "..#..", "....."),
            '\u2139' to arrayOf(".#.", "...", "##.", ".#.", ".#.", ".#.", "###"), // ℹ info
            ' ' to arrayOf("..", "..", "..", "..", "..", "..", ".."),
        )
    }
}
