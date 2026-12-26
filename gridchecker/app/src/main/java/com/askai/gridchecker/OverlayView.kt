package com.askai.gridchecker

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import kotlin.math.hypot

class OverlayView(context: Context) : View(context) {
    var scene = Scene()
        set(v) { field = v; invalidate() }

    private val d = resources.displayMetrics.density
    private val sp = resources.displayMetrics.scaledDensity
    private val small = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; isFakeBoldText = true
        color = Color.WHITE; setShadowLayer(3 * resources.displayMetrics.density, 0f, 0f, Color.BLACK)   // rõ trên cả tường trắng lẫn phòng tối
    }
    private val amber = Color.parseColor("#F6C667")
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#17231E"); textSize = 15 * resources.displayMetrics.scaledDensity
        textAlign = Paint.Align.CENTER; isFakeBoldText = true
    }

    override fun onDraw(c: Canvas) {
        val s = scene
        for (f in s.fills) {
            val path = Path()
            f.pts.forEachIndexed { i, p -> if (i == 0) path.moveTo(p[0], p[1]) else path.lineTo(p[0], p[1]) }
            path.close()
            val col = when (f.paint) { Scene.Paint.CELL -> 0xFF7A1A; Scene.Paint.CUT -> 0xFFC93C; Scene.Paint.HOLE -> 0x2B3530 }
            fill.color = col or ((if (f.paint == Scene.Paint.HOLE) 0xE6 else (f.alpha * 0x8C).toInt()) shl 24); c.drawPath(path, fill)
            stroke.color = col or ((f.alpha * 0xFF).toInt() shl 24); stroke.strokeWidth = 2 * d; c.drawPath(path, stroke)
            cellText(c, f)
        }
        for (l in s.lines) {
            // Viền tối bên dưới để đường vẫn rõ trên tường trắng.
            stroke.color = 0x80000000.toInt(); stroke.strokeWidth = 6 * d
            c.drawLine(l.p[0], l.p[1], l.p[2], l.p[3], stroke)
            stroke.color = if (l.live) amber else Color.WHITE; stroke.strokeWidth = 3 * d
            c.drawLine(l.p[0], l.p[1], l.p[2], l.p[3], stroke)
        }
        for (p in s.dots) {
            fill.color = 0x80000000.toInt(); c.drawCircle(p[0], p[1], 8 * d, fill)
            fill.color = Color.WHITE; c.drawCircle(p[0], p[1], 6 * d, fill)
        }
        // Tâm ngắm
        val x = width / 2f; val y = height / 2f; val r = 18 * d
        for ((w, col) in listOf(5f to 0x80000000.toInt(), 2.5f to if (s.aimed) amber else 0x99FFFFFF.toInt())) {
            stroke.strokeWidth = w * d; stroke.color = col
            c.drawCircle(x, y, r, stroke)
            c.drawLine(x - 5 * d, y, x + 5 * d, y, stroke); c.drawLine(x, y - 5 * d, x, y + 5 * d, stroke)
        }
        for (l in s.labels) {
            val rows = l.text.split('\n')
            val half = rows.maxOf { text.measureText(it) } / 2 + 10 * d
            val lead = 20 * d; val tall = 5 * d + rows.size * lead / 2
            val lx = if (width > 2 * half) l.x.coerceIn(half, width - half) else l.x
            fill.color = 0xF2FFFFFF.toInt()
            c.drawRoundRect(lx - half, l.y - tall, lx + half, l.y + tall, 8 * d, 8 * d, fill)
            rows.forEachIndexed { i, r ->
                c.drawText(r, lx, l.y + (i - (rows.size - 1) / 2f) * lead - (text.ascent() + text.descent()) / 2, text)
            }
        }
    }

    /** Ghi kích thước vào giữa ô, thu nhỏ cho vừa; ô quá nhỏ trên màn hình thì bỏ. */
    private fun cellText(c: Canvas, f: Scene.Fill) {
        if (f.text.isEmpty() || f.alpha < 0.5f) return
        val p = f.pts
        fun mid(a: Int, b: Int, k: Int) = (p[a][k] + p[b][k]) / 2
        val room = hypot(mid(1, 2, 0) - mid(0, 3, 0), mid(1, 2, 1) - mid(0, 3, 1)) * 0.86f
        val tall = hypot(mid(2, 3, 0) - mid(0, 1, 0), mid(2, 3, 1) - mid(0, 1, 1)) * 0.6f
        small.textSize = 100f
        val size = minOf(room / small.measureText(f.text) * 100f, tall, 15 * sp)
        if (size < 9 * sp) return
        small.textSize = size
        c.drawText(f.text, p.sumOf { it[0].toDouble() }.toFloat() / 4, p.sumOf { it[1].toDouble() }.toFloat() / 4 - (small.ascent() + small.descent()) / 2, small)
    }
}
