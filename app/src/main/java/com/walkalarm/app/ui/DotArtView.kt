package com.walkalarm.app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View

/**
 * A small picture made of dots, like OhanPass's keyhole. Each string is a row:
 * '#' is a lit dot, '+' a softer one, '-' a faint one, anything else is empty.
 */
class DotArtView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    var art: List<String> = emptyList()
        set(v) { field = v; invalidate() }

    private val lit = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
    private val soft = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFA0A0A4.toInt() }
    private val faint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33FFFFFF }

    var litColor: Int
        get() = lit.color
        set(v) { lit.color = v; invalidate() }

    var softColor: Int
        get() = soft.color
        set(v) { soft.color = v; invalidate() }

    override fun onDraw(canvas: Canvas) {
        if (art.isEmpty()) return
        val cols = art.maxOf { it.length }
        val rows = art.size
        val availW = (width - paddingLeft - paddingRight).toFloat()
        val availH = (height - paddingTop - paddingBottom).toFloat()
        val pitch = minOf(availW / cols, availH / rows)
        val r = pitch * 0.38f
        val x0 = paddingLeft + (availW - pitch * cols) / 2f
        val y0 = paddingTop + (availH - pitch * rows) / 2f
        for ((ri, row) in art.withIndex()) {
            for ((ci, c) in row.withIndex()) {
                val p = when (c) {
                    '#' -> lit
                    '+' -> soft
                    '-' -> faint
                    else -> null
                } ?: continue
                canvas.drawCircle(x0 + ci * pitch + pitch / 2f, y0 + ri * pitch + pitch / 2f, r, p)
            }
        }
    }
}

/** The pictures Walk Clock draws with [DotArtView]. */
object DotArt {
    val WALK = listOf(
        "....###....",
        "....###....",
        "...........",
        "...#####...",
        "..#######..",
        ".##.###.##.",
        "....###....",
        "...##.##...",
        "..##...##..",
        ".##.....##.",
        "##.......##",
    )
    val SUMS = listOf(
        "..#....#...#",
        "..#.....#.#.",
        "#####....#..",
        "..#.....#.#.",
        "..#....#...#",
        "............",
        "............",
        ".......#####",
        "#####.......",
        ".......#####",
    )
    val GENTLE = listOf(
        ".....#.....",
        ".#.......#.",
        "...#####...",
        "..#######..",
        "#.#######.#",
        "..#######..",
        "...........",
        "###########",
        "...........",
        "..+++++++..",
        "....+++....",
    )
    val ALARM = listOf(
        "..##.....##..",
        ".##.......##.",
        "....#####....",
        "..##.....##..",
        "..#...#...#..",
        ".#....#....#.",
        ".#....#....#.",
        ".#....###..#.",
        ".#.........#.",
        "..#.......#..",
        "..##.....##..",
        "....#####....",
        "..#.......#..",
    )
    val BELL = listOf(
        "......#......",
        ".....###.....",
        "....#####....",
        "...#######...",
        "...#######...",
        "...#######...",
        "..#########..",
        "..#########..",
        ".###########.",
        ".............",
        ".....###.....",
        "......#......",
    )
    val SCREEN = listOf(
        "..#########..",
        "..#.......#..",
        "..#.+++++.#..",
        "..#.+###+.#..",
        "..#.+###+.#..",
        "..#.+++++.#..",
        "..#.......#..",
        "..#.#####.#..",
        "..#.......#..",
        "..#...#...#..",
        "..#########..",
    )
    val LAYERS = listOf(
        "......#......",
        "....##.##....",
        "..##.....##..",
        "##.........##",
        "..##.....##..",
        "+...##.##...+",
        ".++...#...++.",
        "...++...++...",
        ".....+++.....",
    )
    val BATTERY = listOf(
        ".....###.....",
        "...#######...",
        "...#.....#...",
        "...#.###.#...",
        "...#.###.#...",
        "...#.###.#...",
        "...#.###.#...",
        "...#.###.#...",
        "...#.###.#...",
        "...#######...",
    )
    val POWER = listOf(
        "......#......",
        "..#...#...#..",
        ".#....#....#.",
        "#.....#.....#",
        "#...........#",
        "#...........#",
        ".#.........#.",
        "..##.....##..",
        "....#####....",
    )
    val LOCK = listOf(
        "....#####....",
        "...#.....#...",
        "...#.....#...",
        "...#.....#...",
        ".###########.",
        ".###########.",
        ".#####.#####.",
        ".####...####.",
        ".#####.#####.",
        ".#####.#####.",
        ".###########.",
    )
    val CLOCK_CHECK = listOf(
        "....#####....",
        "..##.....##..",
        ".#.........#.",
        ".#.......#.#.",
        "#.......#...#",
        "#..#...#....#",
        "#...#.#.....#",
        ".#...#.....#.",
        ".#.........#.",
        "..##.....##..",
        "....#####....",
    )
    val CHECK = listOf(
        "...........##",
        "..........##.",
        ".........##..",
        "........##...",
        "##.....##....",
        ".##...##.....",
        "..##.##......",
        "...###.......",
        "....#........",
    )
}
