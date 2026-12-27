package com.walkalarm.app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import kotlin.math.min

/**
 * Draws text as round dots on a 5×7 grid, with unlit dots shown faintly.
 * Supports digits, ':', '.', '-' and space. The view's height sets the dot size.
 */
class DotMatrixView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    var text: String = ""
        set(v) {
            if (field != v) {
                field = v
                requestLayout()
                invalidate()
            }
        }

    var litColor: Int = 0xFFFFFFFF.toInt()
        set(v) { field = v; lit.color = v; invalidate() }

    var dimColor: Int = 0x22FFFFFF
        set(v) { field = v; dim.color = v; invalidate() }

    private val lit = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = litColor }
    private val dim = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = dimColor }

    init {
        contentDescription = ""
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val h = MeasureSpec.getSize(heightMeasureSpec).takeIf {
            MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED
        } ?: (resources.displayMetrics.density * 96).toInt()
        val pitch = (h - paddingTop - paddingBottom) / ROWS.toFloat()
        val w = (columnsFor(text) * pitch).toInt() + paddingLeft + paddingRight
        setMeasuredDimension(resolveSize(w, widthMeasureSpec), h)
    }

    override fun onDraw(canvas: Canvas) {
        val availH = (height - paddingTop - paddingBottom).toFloat()
        val availW = (width - paddingLeft - paddingRight).toFloat()
        val cols = columnsFor(text)
        if (cols == 0) return
        val pitch = min(availH / ROWS, availW / cols)
        val r = pitch * 0.38f
        var x0 = paddingLeft + (availW - cols * pitch) / 2f
        val y0 = paddingTop + (availH - ROWS * pitch) / 2f

        for ((i, ch) in text.withIndex()) {
            val g = GLYPHS[ch] ?: GLYPHS[' ']!!
            val gw = g[0].length
            for (row in 0 until ROWS) {
                for (col in 0 until gw) {
                    val on = g[row][col] == '#'
                    canvas.drawCircle(
                        x0 + col * pitch + pitch / 2f,
                        y0 + row * pitch + pitch / 2f,
                        r,
                        if (on) lit else dim,
                    )
                }
            }
            x0 += gw * pitch
            if (i < text.length - 1) x0 += pitch // one-dot gap between glyphs
        }
    }

    private fun columnsFor(s: String): Int {
        if (s.isEmpty()) return 0
        return s.sumOf { (GLYPHS[it] ?: GLYPHS[' ']!!)[0].length } + (s.length - 1)
    }

    private companion object {
        const val ROWS = 7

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
            ':' to arrayOf(".", ".", "#", ".", "#", ".", "."),
            '.' to arrayOf(".", ".", ".", ".", ".", ".", "#"),
            '-' to arrayOf("...", "...", "...", "###", "...", "...", "..."),
            ' ' to arrayOf("..", "..", "..", "..", "..", "..", ".."),
        )
    }
}
