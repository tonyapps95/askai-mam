package com.askai.gridchecker

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import kotlin.math.min

/** Hình vẽ thu nhỏ: bức tường, cách xếp miếng, miếng phải cắt (vàng) và cửa. */
class WallPreview(context: Context, private val wall: Wall, private val m: Material) : View(context) {
    private val d = resources.displayMetrics.density
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = d; color = context.getColor(R.color.card) }

    override fun onMeasure(ws: Int, hs: Int) {
        val w = MeasureSpec.getSize(ws)
        setMeasuredDimension(w, min(w * wall.h / wall.w, 180.0 * d).toInt().coerceAtLeast((24 * d).toInt()))
    }

    override fun onDraw(c: Canvas) {
        val k = min(width / wall.w, height / wall.h).toFloat()
        val ox = (width - wall.w.toFloat() * k) / 2
        fun rect(x: Double, y: Double, w: Double, h: Double, paint: Paint) = c.drawRect(
            ox + x.toFloat() * k, height - (y + h).toFloat() * k, ox + (x + w).toFloat() * k, height - y.toFloat() * k, paint)
        c.clipRect(ox, height - wall.h.toFloat() * k, ox + wall.w.toFloat() * k, height.toFloat())

        val ph = if (m.kind == Kind.TILE) m.h / 100 else wall.h
        val g = Calc.grid(wall, m.w / 100, ph)
        // Miếng quá nhỏ so với hình thì đường kẻ chỉ làm rối.
        val showLines = min(g.pw, g.ph) * k > 4 * d
        if (g.cols.toLong() * g.rows > 4000) { p.color = context.getColor(R.color.full); rect(0.0, 0.0, wall.w, wall.h, p) }
        else for (r in 0 until g.rows) for (col in 0 until g.cols) {
            p.color = context.getColor(if (g[col, r] == Calc.Cell.CUT) R.color.cut else R.color.full)
            rect(col * g.pw, r * g.ph, g.pw, g.ph, p)
            if (showLines) rect(col * g.pw, r * g.ph, g.pw, g.ph, line)
        }
        p.color = context.getColor(R.color.muted)
        for (o in wall.openings) rect(o.x, o.y, o.w, o.h, p)
    }
}
