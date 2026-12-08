package com.askai.mam

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.os.SystemClock
import android.view.View
import android.view.animation.AccelerateInterpolator
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Lớp phủ toàn màn hình, không nhận chạm: tô viền thứ Măm sắp ăn,
 * và vẽ hoạt ảnh món ăn bay vào miệng Măm.
 */
class HighlightView(context: Context) : View(context) {
    private val d = resources.displayMetrics.density
    private val loc = IntArray(2)

    /** Khung mục tiêu, toạ độ màn hình. */
    var target: Rect? = null
        set(v) { field = v; invalidate() }

    /** Nhãn nhỏ trên khung mục tiêu: "Hình" hoặc "Chữ". */
    var label: String? = null
        set(v) { if (field != v) { field = v; invalidate() } }

    /** Lời nhắc lần đầu cạnh Măm: khung Măm (toạ độ màn hình) và Măm đang nằm mép phải hay trái. */
    private var coachAnchor: Rect? = null
    private var coachOnRight = true
    private val coachText = "Kéo mình thả lên hình\nhoặc chữ nhé! 😋"

    fun showCoach(anchor: Rect?, mamOnRight: Boolean) {
        coachAnchor = anchor; coachOnRight = mamOnRight; invalidate()
    }

    /** Tiến độ "giữ để ăn" (0..1) của khung mục tiêu khi đang kéo. */
    var progress = 0f
        set(v) { if (field != v) { field = v; invalidate() } }

    /** Bong bóng đếm món khi đang gom món. */
    private var trayAnchor: Rect? = null
    private var trayOnRight = true
    private var trayText = ""

    fun showTray(anchor: Rect?, mamOnRight: Boolean, text: String?) {
        trayAnchor = anchor; trayOnRight = mamOnRight; trayText = text ?: ""; invalidate()
    }

    /** Nút ✕ dưới đáy để kéo Măm vào ẩn nhanh (như bong bóng Messenger): tâm (toạ độ màn hình) và trạng thái. */
    private var dismissX = 0f
    private var dismissY = 0f
    /** 0 = ẩn, 1 = đang hiện, 2 = Măm đang đè lên (sắp ẩn). */
    private var dismissState = 0
    private var dismissSince = 0L

    fun showDismiss(cx: Float, cy: Float, state: Int) {
        if (state == dismissState && cx == dismissX && cy == dismissY) return
        if ((state == 0) != (dismissState == 0)) dismissSince = SystemClock.uptimeMillis()
        dismissX = cx; dismissY = cy; dismissState = state; invalidate()
    }

    private val dismissShade = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dismissCircle = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dismissRing = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Color.WHITE }
    private val dismissX1 = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; strokeCap = Paint.Cap.ROUND; style = Paint.Style.STROKE }
    private val dismissText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textAlign = Paint.Align.CENTER; textSize = 13 * d; typeface = MamTheme.font(context, 800)
        setShadowLayer(4 * d, 0f, 1 * d, 0x99000000.toInt())
    }

    private fun drawDismiss(canvas: Canvas) {
        if (dismissState == 0) return
        val a = ((SystemClock.uptimeMillis() - dismissSince) / 180f).coerceIn(0f, 1f)
        val on = dismissState == 2
        // Nền tối mờ dần từ đáy lên, cho nút ✕ nổi trên mọi app.
        val top = dismissY - 150 * d
        dismissShade.shader = android.graphics.LinearGradient(0f, top, 0f, dismissY + 120 * d,
            0x00000000, (0x88 * a).toInt() shl 24, android.graphics.Shader.TileMode.CLAMP)
        canvas.drawRect(-10000f, top, 10000f, dismissY + 400 * d, dismissShade)
        val r = (if (on) 36 else 28) * d * (0.6f + 0.4f * a)
        val cy = dismissY + (1 - a) * 40 * d
        dismissCircle.color = if (on) Color.parseColor("#E5484D") else 0xCC2B2220.toInt()
        canvas.drawCircle(dismissX, cy, r, dismissCircle)
        dismissRing.strokeWidth = 2 * d; dismissRing.alpha = if (on) 255 else 150
        canvas.drawCircle(dismissX, cy, r, dismissRing)
        val k = r * 0.32f
        dismissX1.strokeWidth = 3.2f * d
        canvas.drawLine(dismissX - k, cy - k, dismissX + k, cy + k, dismissX1)
        canvas.drawLine(dismissX + k, cy - k, dismissX - k, cy + k, dismissX1)
        dismissText.alpha = (255 * a).toInt()
        canvas.drawText(if (on) "Thả tay để ẩn Măm" else "Kéo vào đây để ẩn", dismissX, cy + r + 20 * d, dismissText)
        if (a < 1f) postInvalidateOnAnimation()
    }

    private val progressBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x55FFFFFF }
    private val progressFg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FF5C8A") }

    private val labelBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FF7A59") }
    private val labelText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textSize = 13 * d; typeface = MamTheme.font(context, 900)
    }
    private val coachBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#2B2220"); setShadowLayer(6 * d, 0f, 2 * d, 0x55000000)
    }
    private val coachPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 14.5f * d; typeface = MamTheme.font(context, 800) }

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33FF7A59 }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FF7A59"); style = Paint.Style.STROKE; strokeWidth = 3 * d
        pathEffect = DashPathEffect(floatArrayOf(10 * d, 6 * d), 0f)
    }
    private val textCard = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FFE3D9") }
    private val textLine = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E0B2A3") }

    // Hoạt ảnh bay vào miệng
    private var flyFrom: RectF? = null
    private var flyToX = 0f
    private var flyToY = 0f
    private var flyBitmap: Bitmap? = null
    private var flyStart = 0L
    private var flyDone: (() -> Unit)? = null
    private val flyMs = 420f
    private val interp = AccelerateInterpolator(1.6f)

    // ---- Pháo vụn khi Măm ăn xong: vụn bánh bắn ra + chữ "Măm măm!" bay lên ----
    private class Crumb(var x: Float, var y: Float, val vx: Float, val vy: Float, val r: Float, val color: Int)
    private val crumbs = ArrayList<Crumb>()
    private var burstStart = 0L
    private var burstX = 0f; private var burstY = 0f
    private var burstWord = ""
    private val crumbPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val wordPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER; typeface = MamTheme.font(context, 900); textSize = 22 * d
    }
    private val wordStroke = Paint(wordPaint).apply { style = Paint.Style.STROKE; strokeWidth = 5 * d; color = Color.WHITE; strokeJoin = Paint.Join.ROUND }
    private val burstColors = intArrayOf(
        Color.parseColor("#FF7A59"), Color.parseColor("#FF5C8A"), Color.parseColor("#FFB23F"),
        Color.parseColor("#8FE3C8"), Color.parseColor("#9CCBFF"), Color.parseColor("#C7B8FF")
    )

    fun burst(x: Float, y: Float, words: List<String> = listOf("Măm măm!", "Ngon quá!", "Nom nom!", "Ực!", "Yummy!")) {
        val rnd = java.util.Random()
        crumbs.clear()
        repeat(16) {
            val a = rnd.nextFloat() * 2 * Math.PI
            val sp = (220 + rnd.nextFloat() * 260) * d
            crumbs += Crumb(x, y, (kotlin.math.cos(a) * sp).toFloat(), (kotlin.math.sin(a) * sp).toFloat() - 160 * d,
                (2.5f + rnd.nextFloat() * 3.5f) * d, burstColors[rnd.nextInt(burstColors.size)])
        }
        burstWord = words.random()
        burstX = x; burstY = y; burstStart = SystemClock.uptimeMillis()
        invalidate()
    }

    private fun drawBurst(canvas: Canvas) {
        if (burstStart == 0L) return
        val el = (SystemClock.uptimeMillis() - burstStart) / 1000f
        if (el > 1.1f) { burstStart = 0L; return }
        val fade = (1f - el / 1.1f).coerceIn(0f, 1f)
        for (c in crumbs) {
            crumbPaint.color = c.color; crumbPaint.alpha = (255 * fade).toInt()
            val px = c.x + c.vx * el; val py = c.y + c.vy * el + 600 * d * el * el
            canvas.drawCircle(px, py, c.r, crumbPaint)
        }
        // Chữ nảy lên rồi bay lên mờ dần
        val pop = if (el < 0.18f) el / 0.18f * 1.25f else 1.25f - 0.25f * ((el - 0.18f) / 0.2f).coerceAtMost(1f)
        val wy = burstY - 46 * d - el * 40 * d
        canvas.save(); canvas.scale(pop, pop, burstX, wy)
        wordStroke.alpha = (255 * fade).toInt()
        wordPaint.color = Color.parseColor("#FF5C8A"); wordPaint.alpha = (255 * fade).toInt()
        val x = burstX.coerceIn(70 * d, width - 70 * d)
        canvas.drawText(burstWord, x, wy, wordStroke)
        canvas.drawText(burstWord, x, wy, wordPaint)
        canvas.restore()
        postInvalidateOnAnimation()
    }

    private var flyStyle = Hero.Style.CHOMP
    private var flyMsCur = flyMs

    fun fly(from: Rect, bitmap: Bitmap?, toX: Float, toY: Float, style: Hero.Style = Hero.Style.CHOMP, onDone: () -> Unit) {
        target = null; label = null; netTrail = null
        flyFrom = RectF(from); flyBitmap = bitmap; flyToX = toX; flyToY = toY
        flyStart = SystemClock.uptimeMillis(); flyDone = onDone
        flyStyle = style
        flyMsCur = when (style) {
            Hero.Style.SWAT -> 330f
            Hero.Style.NET -> 700f
            Hero.Style.HUG -> 760f
            Hero.Style.GRAVITY -> 1500f
            Hero.Style.ZAP -> 500f
            Hero.Style.WATER -> 1700f * animScale
            Hero.Style.CHOMP -> flyMs
        }
        if (style == Hero.Style.GRAVITY) makeShards()
        invalidate()
    }

    // ---- Sét giật dây chuyền của Lôi Cầu ----
    private class ZapItem(val r: RectF, val bmp: Bitmap?)
    private var zapItems: List<ZapItem> = emptyList()
    private var zapStart = 0L
    private var zapX = 0f; private var zapY = 0f
    private var zapDone: (() -> Unit)? = null
    /** Theo "Tỉ lệ thời lượng hoạt ảnh" của máy (tắt hoạt ảnh thì chạy nhanh hơn). */
    private val animScale get() = runCatching {
        android.provider.Settings.Global.getFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    }.getOrDefault(1f).coerceIn(0.3f, 10f)
    private var zapHop = 140f          // ms giữa hai lần giật lan
    private var zapPull = 480f         // ms kéo các món về miệng
    private val zapMs get() = zapHop * zapItems.size + 380f * zapHop / 140f + zapPull
    private val boltGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; color = Color.parseColor("#FFB300")
    }
    private val boltMid = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; color = Color.parseColor("#FFD60A")
    }
    private val boltCore = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; color = Color.WHITE
    }
    private val boltEdge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; color = Color.parseColor("#C77700")
    }
    private val zapFill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val zapPath = android.graphics.Path()

    /** Sét đánh từ miệng (toX, toY) xuống món đầu, giật lan lần lượt sang các món sau rồi kéo hết về miệng. */
    fun zap(items: List<Pair<Rect, Bitmap?>>, toX: Float, toY: Float, onDone: () -> Unit) {
        target = null; label = null; netTrail = null
        zapItems = items.map { ZapItem(RectF(it.first), it.second) }
        zapX = toX; zapY = toY; zapDone = onDone
        animScale.let { k -> zapHop = 140f * k; zapPull = 480f * k }
        zapStart = SystemClock.uptimeMillis()
        invalidate()
    }

    /** Một tia sét gấp khúc từ (x0,y0) tới (x1,y1); seed đổi theo khung hình để sét "nhảy". */
    private fun bolt(canvas: Canvas, x0: Float, y0: Float, x1: Float, y1: Float, seed: Long, w: Float, alpha: Int) {
        val rnd = java.util.Random(seed)
        val len = hypot(x1 - x0, y1 - y0)
        val n = (len / (13 * d)).toInt().coerceIn(4, 24)
        val nx = -(y1 - y0) / len.coerceAtLeast(1f); val ny = (x1 - x0) / len.coerceAtLeast(1f)
        zapPath.reset(); zapPath.moveTo(x0, y0)
        for (i in 1 until n) {
            val f = i.toFloat() / n
            val off = (rnd.nextFloat() - 0.5f) * 2f * minOf(16 * d, len * 0.14f)
            val px = x0 + (x1 - x0) * f + nx * off; val py = y0 + (y1 - y0) * f + ny * off
            zapPath.lineTo(px, py)
            // Nhánh rẽ nhỏ.
            if (rnd.nextFloat() < 0.22f) {
                val bx = px + nx * (rnd.nextFloat() - 0.5f) * 50 * d + (x1 - x0) * 0.06f
                val by = py + ny * (rnd.nextFloat() - 0.5f) * 50 * d + (y1 - y0) * 0.06f
                boltCore.alpha = alpha / 2; boltCore.strokeWidth = w * 0.35f
                canvas.drawLine(px, py, bx, by, boltCore)
                zapPath.moveTo(px, py)
            }
        }
        zapPath.lineTo(x1, y1)
        // Sét vàng xen trắng sáng: mỗi lần nhá đổi qua lại giữa lõi vàng và lõi trắng loá.
        val white = (seed / 3) % 2 == 0L
        boltGlow.alpha = (alpha * (if (white) 0.55f else 0.4f)).toInt(); boltGlow.strokeWidth = w * (if (white) 5.5f else 4.5f)
        canvas.drawPath(zapPath, boltGlow)
        boltEdge.alpha = (alpha * 0.8f).toInt(); boltEdge.strokeWidth = w * 2.6f
        canvas.drawPath(zapPath, boltEdge)
        boltMid.color = if (white) Color.WHITE else Color.parseColor("#FFD60A")
        boltMid.alpha = alpha; boltMid.strokeWidth = w * 2f
        canvas.drawPath(zapPath, boltMid)
        boltCore.color = if (white) Color.parseColor("#FFF6B0") else Color.WHITE
        boltCore.alpha = alpha; boltCore.strokeWidth = w * 0.9f
        canvas.drawPath(zapPath, boltCore)
    }

    private fun drawZap(canvas: Canvas): Boolean {
        if (zapItems.isEmpty()) return false
        val el = (SystemClock.uptimeMillis() - zapStart).toFloat()
        val frame = (el / (45f * zapHop / 140f)).toLong()
        val pullStart = zapMs - zapPull
        val pull = ((el - pullStart) / zapPull).coerceIn(0f, 1f)
        val ease = pull * pull * (3 - 2 * pull)

        // Chớp sáng cả màn hình lúc sét đánh xuống.
        if (el < 160f) {
            zapFill.color = Color.WHITE; zapFill.alpha = (90 * (1f - el / 160f)).toInt()
            canvas.drawRect(loc[0].toFloat(), loc[1].toFloat(), loc[0] + width.toFloat(), loc[1] + height.toFloat(), zapFill)
        }
        val centers = ArrayList<FloatArray>()
        zapItems.forEachIndexed { i, it ->
            val hitAt = i * zapHop
            if (el < hitAt) return@forEachIndexed
            val since = el - hitAt
            // Món bị kéo dần về miệng.
            val r = RectF(it.r)
            if (ease > 0f) {
                val k = 1f - 0.9f * ease
                val cx = it.r.centerX() + (zapX - it.r.centerX()) * ease
                val cy = it.r.centerY() + (zapY - it.r.centerY()) * ease
                r.set(cx - it.r.width() / 2 * k, cy - it.r.height() / 2 * k, cx + it.r.width() / 2 * k, cy + it.r.height() / 2 * k)
            }
            // Khung điện xanh quanh món, rung nhẹ.
            val jit = if (ease == 0f) (((frame + i) % 3) - 1) * 1.5f * d else 0f
            r.offset(jit, 0f)
            it.bmp?.let { b -> zapFill.alpha = (255 * (1f - 0.6f * ease)).toInt(); canvas.drawBitmap(b, null, r, zapFill.apply { isFilterBitmap = true }) }
            val flash = (1f - since / (220f * zapHop / 140f)).coerceIn(0f, 1f)
            zapFill.color = Color.parseColor("#FFE066"); zapFill.alpha = ((30 + 110 * flash) * (1f - ease)).toInt()
            canvas.drawRoundRect(r, 10 * d, 10 * d, zapFill)
            boltGlow.alpha = (220 * (1f - ease)).toInt(); boltGlow.strokeWidth = 6 * d
            canvas.drawRoundRect(r, 10 * d, 10 * d, boltGlow)
            boltCore.alpha = (255 * (1f - ease)).toInt(); boltCore.strokeWidth = 1.6f * d
            canvas.drawRoundRect(r, 10 * d, 10 * d, boltCore)
            // Điện lách tách quanh mép món đang bị giật.
            if (ease == 0f) {
                val rr = java.util.Random(frame * 131 + i)
                repeat(3) {
                    val side = rr.nextInt(4)
                    val f = rr.nextFloat()
                    val (ex, ey) = when (side) {
                        0 -> r.left + r.width() * f to r.top
                        1 -> r.right to r.top + r.height() * f
                        2 -> r.left + r.width() * f to r.bottom
                        else -> r.left to r.top + r.height() * f
                    }
                    val ang = rr.nextFloat() * 6.283f
                    val l = (14 + 16 * rr.nextFloat()) * d
                    bolt(canvas, ex, ey, ex + l * kotlin.math.cos(ang), ey + l * kotlin.math.sin(ang), rr.nextLong(), 1.4f * d, 230)
                }
            }
            // Tia sét từ món gần nhất đã bị giật (món đầu: từ miệng) tới món này: tia mới đánh thì dày, sau mảnh dần.
            val tx = r.centerX(); val ty = r.centerY()
            val src = centers.minByOrNull { c -> hypot(c[0] - tx, c[1] - ty) }
            val px = src?.get(0) ?: zapX; val py = src?.get(1) ?: zapY
            val a = when {
                ease > 0f -> (230 * (1f - ease)).toInt()
                since < 120f * zapHop / 140f -> 255
                else -> if ((frame + i) % 4 == 0L) 120 else 210
            }
            if (a > 8) bolt(canvas, px, py, tx, ty, frame * 7919 + i, (if (since < 120f * zapHop / 140f) 3.6f else 2.4f) * d, a)
            centers += floatArrayOf(tx, ty)
        }
        // Lóe sáng ở miệng lúc nuốt.
        if (ease > 0f) {
            zapFill.color = Color.parseColor("#FFF3B0"); zapFill.alpha = (200 * sin(Math.PI * ease).toFloat()).toInt().coerceAtLeast(0)
            canvas.drawCircle(zapX, zapY, (18 + 30 * ease) * d, zapFill)
        }
        if (el < zapMs) { postInvalidateOnAnimation(); return true }
        zapItems = emptyList()
        val cb = zapDone; zapDone = null
        invalidate(); cb?.invoke()
        return true
    }

    // ---- Vệt lưới của Ông Ba khi đang kéo vẽ vòng ----
    private var netTrail: List<Float>? = null
    private var netClosed = false
    private val rope = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#2F5674"); style = Paint.Style.STROKE; strokeWidth = 3.5f * d
        strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val mesh = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#3E6B8A"); style = Paint.Style.STROKE; strokeWidth = 1.6f * d }
    private val netFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x223E6B8A }

    /** Vệt kéo (x0,y0,x1,y1,…) toạ độ màn hình; closed = đã khép vòng. */
    fun showNetTrail(points: List<Float>?, closed: Boolean) { netTrail = points; netClosed = closed; invalidate() }

    private fun drawNetTrail(canvas: Canvas) {
        val pts = netTrail ?: return
        if (pts.size < 4) return
        val p = android.graphics.Path()
        p.moveTo(pts[0], pts[1])
        var i = 2
        while (i < pts.size) { p.lineTo(pts[i], pts[i + 1]); i += 2 }
        if (netClosed) {
            p.close()
            canvas.drawPath(p, netFill)
            canvas.save(); canvas.clipPath(p)
            val b = RectF(); p.computeBounds(b, true)
            drawMesh(canvas, b, 18 * d)
            canvas.restore()
        }
        rope.alpha = 255
        canvas.drawPath(p, rope)
    }

    private fun drawMesh(canvas: Canvas, b: RectF, step: Float) {
        var x = b.left - b.height()
        while (x < b.right + b.height()) {
            canvas.drawLine(x, b.top, x + b.height(), b.bottom, mesh)
            canvas.drawLine(x, b.bottom, x + b.height(), b.top, mesh)
            x += step
        }
    }

    // ---- Hố đen của Hắc Tinh ----
    private class Shard(val src: Rect, val cx: Float, val cy: Float, val delay: Float, val spin: Float)
    private val shards = ArrayList<Shard>()
    private val shardDst = RectF()
    private val voidPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG)

    private fun makeShards() {
        shards.clear()
        val bmp = flyBitmap ?: return
        val from = flyFrom ?: return
        val cols = 9
        val tw = bmp.width / cols.toFloat()
        val rows = (bmp.height / tw).toInt().coerceIn(1, 20)
        val th = bmp.height / rows.toFloat()
        val sx = from.width() / bmp.width; val sy = from.height() / bmp.height
        val rnd = java.util.Random()
        for (r in 0 until rows) for (c in 0 until cols) {
            val src = Rect((c * tw).toInt(), (r * th).toInt(), ((c + 1) * tw).toInt(), ((r + 1) * th).toInt())
            val cx = from.left + (src.exactCenterX()) * sx; val cy = from.top + src.exactCenterY() * sy
            // Mảnh càng xa tâm hố đen càng bị hút muộn.
            val dist = kotlin.math.hypot(cx - flyToX, cy - flyToY) / kotlin.math.hypot(from.width(), from.height())
            shards += Shard(src, cx, cy, (dist * 0.45f + rnd.nextFloat() * 0.12f).coerceAtMost(0.55f), (rnd.nextFloat() - 0.5f) * 720f)
        }
    }

    /** p: 0..1 cho cả hiệu ứng (~1.5 giây): 0–0.23 sóng xung kích đẩy ra, 0.23–0.95 hút vào xoáy, cuối cùng chớp sáng. */
    private fun drawGravity(canvas: Canvas, p: Float) {
        val from = flyFrom ?: return
        val bmp = flyBitmap
        val ox = flyToX; val oy = flyToY
        val maxR = kotlin.math.hypot(width.toFloat(), height.toFloat())
        val shock = (p / 0.23f).coerceIn(0f, 1f)
        val suck = ((p - 0.23f) / 0.72f).coerceIn(0f, 1f)
        // Rung màn hình lúc xung kích
        if (shock < 1f) canvas.translate(8 * d * kotlin.math.sin(p * 190f) * (1 - shock), 6 * d * kotlin.math.cos(p * 150f) * (1 - shock))

        // Nền: mọi thứ tối dần thành khoảng không vũ trụ.
        val dark = (suck * 3.5f).coerceAtMost(1f)
        voidPaint.shader = android.graphics.RadialGradient(ox, oy, maxR * 0.8f,
            intArrayOf(Color.argb((255 * dark).toInt(), 6, 0, 16), Color.argb((255 * dark).toInt(), 30, 14, 70)), null, android.graphics.Shader.TileMode.CLAMP)
        if (dark > 0f) canvas.drawRect(from, voidPaint)
        voidPaint.shader = null

        // Các mảnh nội dung bị hút xoáy vào tâm.
        if (bmp != null && suck > 0f) {
            val sx = from.width() / bmp.width; val sy = from.height() / bmp.height
            for (sh in shards) {
                val q = ((suck - sh.delay) / (1f - sh.delay)).coerceIn(0f, 1f)
                val e = q * q
                val dx = sh.cx - ox; val dy = sh.cy - oy
                val r0 = kotlin.math.hypot(dx, dy)
                val a0 = kotlin.math.atan2(dy, dx)
                val a = a0 + e * 4.2f
                val rr = r0 * (1 - e)
                val px = ox + rr * kotlin.math.cos(a); val py = oy + rr * kotlin.math.sin(a)
                val sc = 1f - 0.95f * e
                val w = sh.src.width() * sx * sc; val h = sh.src.height() * sy * sc
                if (sc < 0.06f) continue
                canvas.save(); canvas.rotate(sh.spin * e, px, py)
                shardDst.set(px - w / 2, py - h / 2, px + w / 2, py + h / 2)
                bmpPaint.alpha = (255 * (1f - e * 0.4f)).toInt()
                canvas.drawBitmap(bmp, sh.src, shardDst, bmpPaint)
                canvas.restore()
            }
        } else if (bmp != null) {
            canvas.drawBitmap(bmp, null, from, bmpPaint.apply { alpha = 255 })
        }

        // Sóng xung kích: 3 vòng sáng loang ra.
        if (shock < 1f) {
            for (k in 0..2) {
                val q = (shock * 1.2f - k * 0.12f).coerceIn(0f, 1f)
                if (q <= 0f) continue
                ringPaint.strokeWidth = (26 - 18 * q) * d
                ringPaint.color = Color.argb((210 * (1 - q)).toInt(), 214, 196, 255)
                canvas.drawCircle(ox, oy, q * maxR * 0.7f, ringPaint)
            }
        }
        // Hố đen ở tâm: lớn dần, vành sáng xoay.
        val hr = (14 + 40 * kotlin.math.sin(Math.PI.toFloat() * suck.coerceAtMost(0.98f))) * d * (if (p > 0.95f) (1 - (p - 0.95f) / 0.05f) else 1f)
        if (hr > 0) {
            voidPaint.shader = android.graphics.RadialGradient(ox, oy, hr * 2.4f,
                intArrayOf(0xFFFFFFFF.toInt(), 0xCCB79CFF.toInt(), 0x00B79CFF), floatArrayOf(0.38f, 0.5f, 1f), android.graphics.Shader.TileMode.CLAMP)
            canvas.drawCircle(ox, oy, hr * 2.4f, voidPaint); voidPaint.shader = null
            voidPaint.color = Color.BLACK; canvas.drawCircle(ox, oy, hr, voidPaint)
            ringPaint.strokeWidth = 3 * d; ringPaint.color = Color.argb(220, 235, 225, 255)
            canvas.save(); canvas.rotate(p * 900f, ox, oy)
            val ov = RectF(ox - hr * 1.9f, oy - hr * 0.5f, ox + hr * 1.9f, oy + hr * 0.5f)
            canvas.drawArc(ov, 0f, 300f, false, ringPaint)
            canvas.restore()
        }
        // Chớp sáng khi sập lại.
        if (p > 0.93f) {
            val f = 1f - kotlin.math.abs((p - 0.965f) / 0.035f)
            voidPaint.color = Color.argb((180 * f.coerceIn(0f, 1f)).toInt(), 255, 255, 255)
            canvas.drawCircle(ox, oy, 90 * d, voidPaint)
        }
    }

    /** Món bay vào miệng: thu nhỏ dần, xoay nhẹ (bà Tư: xoay tít vì bị vợt đập). */
    private fun drawFlying(canvas: Canvas, from: RectF, p: Float, spin: Float) {
        val e = interp.getInterpolation(p)
        val s = 1f - 0.92f * e
        val cx = from.centerX() + (flyToX - from.centerX()) * e
        val cy = from.centerY() + (flyToY - from.centerY()) * e
        val w = from.width() * s
        val h = from.height() * s
        val r = RectF(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2)
        canvas.save()
        canvas.rotate(-spin * e, cx, cy)
        drawItem(canvas, r)
        canvas.restore()
    }

    private fun drawItem(canvas: Canvas, r: RectF) {
        val bmp = flyBitmap
        if (bmp != null) {
            canvas.drawBitmap(bmp, null, r, null)
        } else {
            canvas.drawRoundRect(r, 8 * d, 8 * d, textCard)
            val lh = r.height() / 6
            for (i in 1..4) canvas.drawRect(r.left + lh, r.top + i * lh, r.right - lh * (if (i == 4) 3 else 1), r.top + i * lh + lh * 0.45f, textLine)
        }
    }

    // ---- Nước dâng của Thuỷ Cầu ----
    private val waterPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val foamPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; color = Color.WHITE
    }
    private val bubblePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Color.WHITE }
    private val streamPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val wPath = android.graphics.Path()

    /** Mặt nước gợn sóng ở độ cao [level] trong khung [r], kín xuống đáy khung. */
    private fun waterBody(r: RectF, level: Float, t: Float, amp: Float): android.graphics.Path {
        wPath.reset()
        wPath.moveTo(r.left, r.bottom)
        var x = r.left
        val step = 8 * d
        while (x <= r.right + step) {
            val xx = minOf(x, r.right)
            val y = level + amp * sin(xx / (38 * d) + t * 7f) + amp * 0.5f * sin(xx / (17 * d) - t * 11f)
            wPath.lineTo(xx, y)
            x += step
        }
        wPath.lineTo(r.right, r.bottom); wPath.close()
        return wPath
    }

    /**
     * Thuỷ Cầu: (1) nước xanh dâng từ đáy lên phủ kín vùng, bong bóng nổi lên;
     * (2) cả khối nước (cùng nội dung bên trong) xoáy lại thành giọt, chảy thành dòng vào miệng.
     */
    private fun drawWater(canvas: Canvas, from: RectF, p: Float) {
        val t = p * flyMsCur / 1000f
        val rise = (p / 0.42f).coerceIn(0f, 1f)
        val pull = ((p - 0.5f) / 0.5f).coerceIn(0f, 1f)
        val eRise = 1f - (1f - rise) * (1f - rise)
        val e = interp.getInterpolation(pull)
        // Khung đang bị cuốn đi: co dần, bay về miệng, hơi xoay.
        val s = 1f - 0.93f * e
        val cx = from.centerX() + (flyToX - from.centerX()) * e
        val cy = from.centerY() + (flyToY - from.centerY()) * e
        val r = RectF(cx - from.width() * s / 2, cy - from.height() * s / 2, cx + from.width() * s / 2, cy + from.height() * s / 2)
        val round = (8 + 120 * e) * d * minOf(1f, s * 2)

        // Dòng nước nối khối nước với miệng khi đang cuốn.
        if (pull > 0f && pull < 0.95f) {
            streamPaint.color = Color.parseColor("#3FC8E8"); streamPaint.alpha = (200 * (1f - pull)).toInt()
            streamPaint.strokeWidth = (18 * (1f - pull) + 4) * d
            val sp = android.graphics.Path()
            sp.moveTo(r.centerX(), r.top + r.height() * 0.2f)
            sp.quadTo((r.centerX() + flyToX) / 2 + 40 * d * sin(t * 6f), minOf(r.top, flyToY) - 50 * d, flyToX, flyToY)
            canvas.drawPath(sp, streamPaint)
        }

        canvas.save()
        canvas.rotate(-25f * e, cx, cy)
        val clip = android.graphics.Path().apply { addRoundRect(r, round, round, android.graphics.Path.Direction.CW) }
        canvas.clipPath(clip)
        if (pull > 0f) drawItem(canvas, r)
        // Mặt nước: dâng lên rồi giữ kín khung.
        val level = r.bottom - (r.height() + 14 * d) * eRise
        val amp = (5 + 3 * (1f - eRise)) * d * (1f - e)
        val body = waterBody(r, level, t, amp)
        waterPaint.shader = android.graphics.LinearGradient(0f, r.top, 0f, r.bottom,
            intArrayOf(0x8846D2F0.toInt(), 0xAA1597C9.toInt(), 0xCC0B5E9C.toInt()), floatArrayOf(0f, 0.55f, 1f), android.graphics.Shader.TileMode.CLAMP)
        canvas.drawPath(body, waterPaint); waterPaint.shader = null
        // Vệt bọt trắng ở mặt nước.
        if (e < 0.6f) {
            foamPaint.alpha = (230 * (1f - e / 0.6f)).toInt(); foamPaint.strokeWidth = 3 * d
            val fp = android.graphics.Path()
            var x = r.left; var first = true
            while (x <= r.right) {
                val y = level + amp * sin(x / (38 * d) + t * 7f) + amp * 0.5f * sin(x / (17 * d) - t * 11f)
                if (first) { fp.moveTo(x, y); first = false } else fp.lineTo(x, y)
                x += 8 * d
            }
            canvas.drawPath(fp, foamPaint)
        }
        // Bong bóng nổi lên trong nước.
        val rnd = java.util.Random(42)
        for (k in 0 until 26) {
            val bx = r.left + r.width() * rnd.nextFloat()
            val speed = (0.35f + 0.5f * rnd.nextFloat()) * r.height()
            val ph = rnd.nextFloat()
            val by = r.bottom - ((ph * r.height() + speed * t) % r.height())
            if (by < level + 4 * d) continue
            val br = (2.5f + 5f * rnd.nextFloat()) * d * s.coerceAtLeast(0.3f)
            bubblePaint.strokeWidth = 1.4f * d; bubblePaint.alpha = 200
            canvas.drawCircle(bx + 4 * d * sin(t * 5f + k), by, br, bubblePaint)
        }
        canvas.restore()

        // Tõm! Bọt nước bắn ra ở miệng lúc nuốt.
        if (pull > 0.8f) {
            val k = (pull - 0.8f) / 0.2f
            waterPaint.color = Color.parseColor("#6FDCF2"); waterPaint.alpha = (230 * (1f - k)).toInt()
            for (i in 0 until 8) {
                val a = i * 0.785f - 1.57f
                val dist = (10 + 34 * k) * d
                canvas.drawCircle(flyToX + dist * kotlin.math.cos(a), flyToY + dist * kotlin.math.sin(a) - 10 * d * k, (5 - 3 * k) * d, waterPaint)
            }
        }
    }

    private val armPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F2678F"); style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND
    }
    private val handPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FFB3C7") }

    /** Bé Mũm: hai tay vòng ra ôm trọn khung, bóp tròn lại rồi kéo vào lòng. */
    private fun drawHug(canvas: Canvas, from: RectF, p: Float) {
        val grab = (p / 0.45f).coerceIn(0f, 1f)
        val pull = ((p - 0.45f) / 0.55f).coerceIn(0f, 1f)
        // ôm: khung bị bóp lại (hẹp + tròn hơn), rồi bay vào miệng
        val squeeze = 1f - 0.35f * grab
        val e = interp.getInterpolation(pull)
        val s = squeeze * (1f - 0.9f * e)
        val cx = from.centerX() + (flyToX - from.centerX()) * e
        val cy = from.centerY() + (flyToY - from.centerY()) * e
        val w = from.width() * s; val h = from.height() * (1f - 0.15f * grab) * (1f - 0.9f * e)
        val r = RectF(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2)
        canvas.save()
        canvas.clipPath(android.graphics.Path().apply { addRoundRect(r, 30 * d * grab, 30 * d * grab, android.graphics.Path.Direction.CW) })
        drawItem(canvas, r)
        canvas.restore()
        // hai cánh tay: vòng cung từ hai bên ôm lại
        if (pull < 0.6f) {
            val a = (1f - pull / 0.6f)
            armPaint.strokeWidth = (14 + 10 * grab) * d; armPaint.alpha = (255 * a).toInt(); handPaint.alpha = (255 * a).toInt()
            val pad = 14 * d
            val ov = RectF(r.left - pad, r.top - pad, r.right + pad, r.bottom + pad)
            val sweep = 20f + 120f * grab
            canvas.drawArc(ov, 180f - sweep / 2, sweep, false, armPaint)
            canvas.drawArc(ov, -sweep / 2, sweep, false, armPaint)
            // bàn tay ở đầu cung
            for (ang in floatArrayOf(180f + sweep / 2, -sweep / 2, 180f - sweep / 2, sweep / 2)) {
                val rad = Math.toRadians(ang.toDouble())
                val hx = ov.centerX() + ov.width() / 2 * kotlin.math.cos(rad).toFloat()
                val hy = ov.centerY() + ov.height() / 2 * kotlin.math.sin(rad).toFloat()
                canvas.drawCircle(hx, hy, armPaint.strokeWidth * 0.75f, handPaint)
            }
        }
    }

    /** Ông Ba: lưới chụp lên khung, túm miệng lưới lại rồi kéo về phía ông. */
    private fun drawNetHaul(canvas: Canvas, from: RectF, p: Float) {
        val drop = (p / 0.3f).coerceIn(0f, 1f)
        val haul = ((p - 0.3f) / 0.7f).coerceIn(0f, 1f)
        val e = interp.getInterpolation(haul)
        val s = 1f - 0.9f * e
        val cx = from.centerX() + (flyToX - from.centerX()) * e
        val cy = from.centerY() + (flyToY - from.centerY()) * e
        val w = from.width() * s * (1f - 0.25f * haul); val h = from.height() * s
        val r = RectF(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2)
        canvas.save()
        canvas.rotate(10f * kotlin.math.sin(haul * 18f) * (1 - haul), cx, cy)
        drawItem(canvas, r)
        // lưới rơi xuống phủ lên (từ trên xuống), lúc kéo thì túm lại
        canvas.save()
        canvas.clipRect(r.left - 6 * d, r.top - 6 * d, r.right + 6 * d, r.top + (r.height() + 12 * d) * drop)
        canvas.drawRoundRect(r, 14 * d * (1 + haul * 3), 14 * d * (1 + haul * 3), netFill)
        drawMesh(canvas, RectF(r.left - 6 * d, r.top - 6 * d, r.right + 6 * d, r.bottom + 6 * d), (16 - 6 * haul) * d)
        canvas.restore()
        rope.alpha = 255
        canvas.drawRoundRect(r, 14 * d * (1 + haul * 3), 14 * d * (1 + haul * 3), rope)
        canvas.restore()
        // dây kéo từ miệng lưới về ông
        if (drop >= 1f) canvas.drawLine(r.centerX(), r.top, flyToX, flyToY, rope)
    }

    private fun drawLabel(canvas: Canvas, r: RectF, l: String) {
        val padH = 10 * d; val h = 24 * d
        val w = labelText.measureText(l) + padH * 2
        // Đặt nhãn trên mép khung; nếu sát đỉnh màn hình thì đặt vào trong.
        val top = if (r.top - h - 4 * d > 0) r.top - h - 4 * d else r.top + 4 * d
        val left = r.left.coerceAtLeast(4 * d)
        val box = RectF(left, top, left + w, top + h)
        canvas.drawRoundRect(box, h / 2, h / 2, labelBg)
        canvas.drawText(l, box.left + padH, box.centerY() - (labelText.descent() + labelText.ascent()) / 2, labelText)
    }

    private fun drawCoach(canvas: Canvas, a: Rect, text: String = coachText, onRight: Boolean = coachOnRight) {
        val coachOnRight = onRight
        val lines = text.split("\n")
        val pad = 12 * d; val lh = 19 * d
        val w = lines.maxOf { coachPaint.measureText(it) } + pad * 2
        val h = lh * lines.size + pad * 2 - (lh - 14 * d)
        val tail = 8 * d
        val cy = a.exactCenterY()
        val left = if (coachOnRight) a.left - w - tail else a.right + tail
        val box = RectF(left, cy - h / 2, left + w, cy + h / 2)
        canvas.drawRoundRect(box, 14 * d, 14 * d, coachBg)
        val path = android.graphics.Path().apply {
            if (coachOnRight) { moveTo(box.right - 1, cy - tail); lineTo(box.right + tail, cy); lineTo(box.right - 1, cy + tail) }
            else { moveTo(box.left + 1, cy - tail); lineTo(box.left - tail, cy); lineTo(box.left + 1, cy + tail) }
            close()
        }
        canvas.drawPath(path, coachBg)
        lines.forEachIndexed { i, s ->
            canvas.drawText(s, box.left + pad, box.top + pad + 14 * d * 0.85f + i * lh, coachPaint)
        }
    }

    override fun onDraw(canvas: Canvas) {
        getLocationOnScreen(loc)
        canvas.translate(-loc[0].toFloat(), -loc[1].toFloat())

        target?.let {
            val r = RectF(it)
            canvas.drawRoundRect(r, 10 * d, 10 * d, fill)
            canvas.drawRoundRect(r, 10 * d, 10 * d, stroke)
            label?.let { l -> drawLabel(canvas, r, if (progress > 0f) "Giữ để ăn…" else l) }
            if (progress > 0f) {
                // Thanh "giữ để ăn" chạy dọc mép trên khung: đầy là Măm đớp, không cần thả tay.
                val bh = 6 * d
                val bar = RectF(r.left + 6 * d, r.bottom - bh - 6 * d, r.right - 6 * d, r.bottom - 6 * d)
                canvas.drawRoundRect(bar, bh / 2, bh / 2, progressBg)
                canvas.drawRoundRect(RectF(bar.left, bar.top, bar.left + bar.width() * progress, bar.bottom), bh / 2, bh / 2, progressFg)
            }
        }
        coachAnchor?.let { drawCoach(canvas, it) }
        if (coachAnchor == null) trayAnchor?.let { drawCoach(canvas, it, trayText, trayOnRight) }
        drawBurst(canvas)
        drawDismiss(canvas)

        drawNetTrail(canvas)
        drawZap(canvas)
        val from = flyFrom ?: return
        val p = ((SystemClock.uptimeMillis() - flyStart) / flyMsCur).coerceIn(0f, 1f)
        when (flyStyle) {
            Hero.Style.GRAVITY -> { canvas.save(); drawGravity(canvas, p); canvas.restore() }
            Hero.Style.HUG -> drawHug(canvas, from, p)
            Hero.Style.NET -> drawNetHaul(canvas, from, p)
            Hero.Style.WATER -> drawWater(canvas, from, p)
            else -> drawFlying(canvas, from, p, spin = if (flyStyle == Hero.Style.SWAT) 540f else 25f)
        }
        if (p < 1f) postInvalidateOnAnimation() else {
            flyFrom = null; flyBitmap = null
            val cb = flyDone; flyDone = null
            invalidate(); cb?.invoke()
        }
    }
}
