package com.askai.mam

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import java.util.Random

/** Pháo giấy rơi khắp màn hình để ăn mừng (vd làm xong hết các bước cài đặt). */
class Confetti(context: Context) : View(context) {
    private class Piece(val x: Float, val vx: Float, val vy: Float, val spin: Float, val w: Float, val h: Float, val color: Int, val delay: Float)

    private val d = resources.displayMetrics.density
    private val rnd = Random()
    private val colors = intArrayOf(
        Color.parseColor("#FF7A59"), Color.parseColor("#FF5C8A"), Color.parseColor("#FFB23F"),
        Color.parseColor("#34D399"), Color.parseColor("#60A5FA"), Color.parseColor("#A78BFA")
    )
    private var pieces: List<Piece> = emptyList()
    private val start = SystemClock.uptimeMillis()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val life = 2.8f

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        pieces = List(90) {
            Piece(rnd.nextFloat() * w, (rnd.nextFloat() - 0.5f) * 120 * d, (260 + rnd.nextFloat() * 260) * d,
                (rnd.nextFloat() - 0.5f) * 720f, (5 + rnd.nextFloat() * 5) * d, (8 + rnd.nextFloat() * 8) * d,
                colors[rnd.nextInt(colors.size)], rnd.nextFloat() * 0.6f)
        }
    }

    override fun onDraw(canvas: Canvas) {
        val t = (SystemClock.uptimeMillis() - start) / 1000f
        if (t > life + 0.6f) { (parent as? ViewGroup)?.removeView(this); return }
        for (p in pieces) {
            val e = t - p.delay
            if (e < 0) continue
            val y = -20 * d + p.vy * e
            val x = p.x + p.vx * e + 14 * d * kotlin.math.sin(e * 5 + p.x).toFloat()
            paint.color = p.color
            paint.alpha = (255 * (1f - (t / (life + 0.6f))).coerceIn(0f, 1f)).toInt()
            canvas.save(); canvas.rotate(p.spin * e, x, y)
            canvas.drawRect(x - p.w / 2, y - p.h / 2, x + p.w / 2, y + p.h / 2, paint)
            canvas.restore()
        }
        postInvalidateOnAnimation()
    }

    companion object {
        fun show(root: FrameLayout) {
            root.addView(Confetti(root.context).apply { isClickable = false },
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
    }
}
