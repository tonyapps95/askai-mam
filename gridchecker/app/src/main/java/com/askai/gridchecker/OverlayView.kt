package com.askai.gridchecker

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.View

/** Những gì cần vẽ đè lên camera ở một khung hình. Bất biến, tạo ở luồng GL, vẽ ở luồng giao diện. */
class Scene(
    val lines: List<Line> = emptyList(),
    val fills: List<Fill> = emptyList(),
    val dots: List<FloatArray> = emptyList(),
    val labels: List<Label> = emptyList(),
    val aimed: Boolean = false,
) {
    class Line(val p: FloatArray, val live: Boolean)
    class Fill(val pts: List<FloatArray>, val hole: Boolean)
    class Label(val x: Float, val y: Float, val text: String)
}

class OverlayView(context: Context) : View(context) {
    var scene = Scene()
        set(v) { field = v; invalidate() }

    private val d = resources.displayMetrics.density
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
            fill.color = if (f.hole) 0x80B3261E.toInt() else 0x4D3FBF93
            c.drawPath(path, fill)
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
            val half = text.measureText(l.text) / 2 + 10 * d
            val lx = if (width > 2 * half) l.x.coerceIn(half, width - half) else l.x
            fill.color = 0xF2FFFFFF.toInt()
            c.drawRoundRect(lx - half, l.y - 15 * d, lx + half, l.y + 15 * d, 8 * d, 8 * d, fill)
            c.drawText(l.text, lx, l.y - (text.ascent() + text.descent()) / 2, text)
        }
    }
}
