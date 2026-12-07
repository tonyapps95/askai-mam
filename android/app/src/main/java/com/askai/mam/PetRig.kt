package com.askai.mam

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * "Con rối" làm từ ảnh đầu thú cưng đã tách nền: phần cằm dưới miệng tách riêng,
 * hạ xuống để lộ khoang miệng, lưỡi và hai răng nanh, như con vật đang há miệng ăn.
 * mx, my: tâm miệng (0..1 theo ảnh), mw: nửa bề ngang miệng (0..1).
 */
class PetRig(val image: Bitmap, val mx: Float, val my: Float, val mw: Float) {

    private val s = image.width.toFloat()
    private val cx = mx * s
    private val cy = my * s
    private val rx = mw * s
    private val ry = rx * 0.84f
    private val arch = ry * 0.10f

    /** Phần trên (mặt bị khoét cằm) và phần cằm, tính sẵn một lần. */
    val upper: Bitmap
    val jaw: Bitmap

    private val cavityPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#50161C") }
    private val tonguePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#EC7882") }
    private val toothPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FCFAF5") }
    private val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

    /** Bộ lọc màu cho ảnh (vd làm xám khi Măm buồn). */
    var filter: android.graphics.ColorFilter?
        get() = bmpPaint.colorFilter
        set(v) { bmpPaint.colorFilter = v }
    private val path = Path()

    init {
        val region = jawPath(0f)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        upper = image.copy(Bitmap.Config.ARGB_8888, true)
        Canvas(upper).drawPath(region, Paint(fill).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) })
        jaw = Bitmap.createBitmap(image.width, image.height, Bitmap.Config.ARGB_8888)
        Canvas(jaw).apply {
            drawPath(region, fill)
            drawBitmap(image, 0f, 0f, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN) })
        }
    }

    /** Đường môi trên: hơi cong lên ở giữa. */
    private fun lip(x: Float): Float { val u = (x - cx) / rx; return cy - arch * (1 - u * u) }

    /** Vùng cằm: dưới đường môi, nửa dưới hình elip; extra kéo dài xuống (dùng cho khoang miệng). */
    private fun jawPath(extra: Float, out: Path = Path()): Path {
        out.reset()
        val n = 24
        for (k in 0..n) {
            val x = cx - rx + 2 * rx * k / n
            if (k == 0) out.moveTo(x, lip(x)) else out.lineTo(x, lip(x))
        }
        for (k in 0..n) {
            val t = PI * k / n
            out.lineTo(cx + rx * cos(t).toFloat(), cy + (ry + extra) * sin(t).toFloat())
        }
        out.close()
        return out
    }

    /** Vẽ vào khung vuông (0,0)-(size,size). open: 0 = ngậm, 1 = há to nhất. */
    fun draw(canvas: Canvas, size: Float, open: Float) {
        canvas.save()
        canvas.scale(size / s, size / s)
        val o = open.coerceIn(0f, 1.1f)
        if (o < 0.03f) {
            canvas.drawBitmap(image, 0f, 0f, bmpPaint)
            canvas.restore(); return
        }
        val dy = o * ry * 1.15f
        // Khoang miệng tối + lưỡi
        jawPath(dy, path)
        canvas.drawPath(path, cavityPaint)
        canvas.save()
        canvas.clipPath(path)
        val ty = cy + dy * 0.55f
        canvas.drawOval(cx - rx * 0.5f, ty, cx + rx * 0.5f, ty + dy * 0.9f + ry * 0.4f, tonguePaint)
        canvas.restore()
        // Mặt
        canvas.drawBitmap(upper, 0f, 0f, bmpPaint)
        // Răng nanh
        val fang = min(dy * 0.5f, ry * 0.35f)
        for (side in intArrayOf(-1, 1)) {
            val x0 = cx + side * rx * 0.5f; val y0 = lip(x0); val w = rx * 0.13f
            path.reset(); path.moveTo(x0 - w, y0 - 2); path.lineTo(x0 + w, y0 - 2); path.lineTo(x0, y0 + fang); path.close()
            canvas.drawPath(path, toothPaint)
        }
        // Cằm hạ xuống
        canvas.drawBitmap(jaw, 0f, dy, bmpPaint)
        canvas.restore()
    }
}
