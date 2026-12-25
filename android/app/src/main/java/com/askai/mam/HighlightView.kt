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
    private val coachText = tr("Kéo mình thả lên hình\nhoặc chữ nhé! 😋")

    /** Lời nhắc chỉ hiện 8 giây mỗi lần Măm chạy, rồi tự tắt (không che nội dung, không giữ lớp phủ hiện mãi). */
    private var coachExpired = false
    private val expireCoach = Runnable { coachExpired = true; coachAnchor = null; invalidate() }

    fun showCoach(anchor: Rect?, mamOnRight: Boolean) {
        if (anchor != null && coachExpired) return
        if (anchor != null && coachAnchor == null) { removeCallbacks(expireCoach); postDelayed(expireCoach, 8000) }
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
        canvas.drawText(if (on) tr("Thả tay để ẩn Măm") else tr("Kéo vào đây để ẩn"), dismissX, cy + r + 20 * d, dismissText)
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

    fun burst(x: Float, y: Float, words: List<String> = listOf(tr("Măm măm!"), tr("Ngon quá!"), "Nom nom!", tr("Ực!"), "Yummy!")) {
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
            Hero.Style.FIRE -> 1900f * animScale
            Hero.Style.WIND -> 2300f * animScale
            Hero.Style.EARTH -> 2100f * animScale
            Hero.Style.LIGHT -> 2000f * animScale
            Hero.Style.DARK -> 2100f * animScale
            Hero.Style.CHOMP -> flyMs
        }
        if (style == Hero.Style.GRAVITY) makeShards()
        if (style == Hero.Style.WATER) makeShards(from.exactCenterX(), from.exactCenterY())
        if (style == Hero.Style.FIRE) makeAsh(RectF(from), bitmap)
        if (style == Hero.Style.WIND) { makeShards(from.exactCenterX(), from.exactCenterY()); makeLeaves(RectF(from)) }
        if (style == Hero.Style.EARTH) makeRocks(RectF(from), bitmap)
        if (style == Hero.Style.LIGHT) makeMotes(RectF(from), bitmap)
        if (style == Hero.Style.DARK) makeTendrils(RectF(from))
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

    private fun makeShards(ox: Float = flyToX, oy: Float = flyToY) {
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
            val dist = kotlin.math.hypot(cx - ox, cy - oy) / kotlin.math.hypot(from.width(), from.height())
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

    // ---- Thổ Cầu: đất nứt, hoá đá, vỡ thành tảng lăn về miệng ----
    private class Rock(val src: Rect, val cx: Float, val cy: Float, val w: Float, val h: Float, val delay: Float,
                       val spin: Float, val vx: Float, val vy: Float, val shape: android.graphics.Path)
    private val rocks = ArrayList<Rock>()
    private class Crack(val x0: Float, val y0: Float, val x1: Float, val y1: Float, val at: Float, val w: Float)
    private val cracks = ArrayList<Crack>()
    private val stonePaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply {
        val m = android.graphics.ColorMatrix().apply { setSaturation(0.1f) }
        m.postConcat(android.graphics.ColorMatrix(floatArrayOf(
            0.5f, 0f, 0f, 0f, 72f,
            0f, 0.46f, 0f, 0f, 58f,
            0f, 0f, 0.4f, 0f, 44f,
            0f, 0f, 0f, 1f, 0f)))
        colorFilter = android.graphics.ColorMatrixColorFilter(m)
    }
    private val earthPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val earthLine = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }

    private fun bgFill(canvas: Canvas, r: RectF) {
        if (fireBg == 0) return
        earthPaint.color = fireBg; earthPaint.alpha = 255; canvas.drawRect(r, earthPaint)
    }

    private fun makeRocks(from: RectF, bmp: Bitmap?) {
        rocks.clear(); cracks.clear()
        fireBg = bmp?.let { runCatching { it.getPixel(2, 2) }.getOrNull() } ?: 0
        val rnd = java.util.Random()
        // Vết nứt: toả từ giữa mép dưới lên trên, rẽ nhánh.
        fun branch(x: Float, y: Float, ang: Float, len: Float, at: Float, w: Float, depth: Int) {
            var cx = x; var cy = y
            val steps = 6 + rnd.nextInt(3)
            for (i in 0 until steps) {
                val a = ang + (if (i % 2 == 0) 1f else -1f) * (0.35f + 0.45f * rnd.nextFloat())
                val seg = len / steps * (0.7f + 0.6f * rnd.nextFloat())
                val nx = cx + seg * kotlin.math.cos(a); val ny = cy + seg * kotlin.math.sin(a)
                cracks += Crack(cx, cy, nx, ny, at + 0.6f * i / steps * (1f - at), w * (1f - 0.12f * i))
                if (depth < 2 && rnd.nextFloat() < 0.35f) branch(nx, ny, a + (if (rnd.nextBoolean()) 0.8f else -0.8f), len * 0.45f, at + 0.6f * i / steps * (1f - at), w * 0.6f, depth + 1)
                cx = nx; cy = ny
            }
        }
        val span = minOf(from.height() * 1.05f, from.width() * 0.5f).coerceAtLeast(30 * d)
        for (k in 0 until 5) {
            val bx = from.centerX() + (k - 2) * from.width() * 0.18f
            branch(bx, from.bottom, -1.5708f + (k - 2) * 0.3f, span * (0.6f + 0.35f * rnd.nextFloat()), 0f, 3.4f * d, 0)
        }
        if (bmp == null) return
        // Tảng đá: lưới ô, mỗi ô cắt theo hình đa giác méo.
        val cols = 7
        val tw = from.width() / cols
        val rows = (from.height() / tw).toInt().coerceIn(1, 12)
        val th = from.height() / rows
        val bsx = bmp.width / from.width(); val bsy = bmp.height / from.height()
        for (r in 0 until rows) for (c in 0 until cols) {
            val l = c * tw; val t = r * th
            val src = Rect((l * bsx).toInt(), (t * bsy).toInt(), ((l + tw) * bsx).toInt(), ((t + th) * bsy).toInt())
            val w = tw * 1.15f; val h = th * 1.15f
            val shape = android.graphics.Path()
            val n = 6 + rnd.nextInt(3)
            for (i in 0 until n) {
                val a = i * 6.2832f / n + rnd.nextFloat() * 0.3f
                val rr = 0.78f + 0.25f * rnd.nextFloat()
                val px = kotlin.math.cos(a) * w / 2 * rr; val py = kotlin.math.sin(a) * h / 2 * rr
                if (i == 0) shape.moveTo(px, py) else shape.lineTo(px, py)
            }
            shape.close()
            val cx = from.left + l + tw / 2; val cy = from.top + t + th / 2
            rocks += Rock(src, cx, cy, w, h, rnd.nextFloat() * 0.35f, (rnd.nextFloat() - 0.5f) * 540f,
                (cx - from.centerX()) / from.width() * 260 * d + (rnd.nextFloat() - 0.5f) * 120 * d,
                -(160 + 260 * rnd.nextFloat()) * d, shape)
        }
    }

    /**
     * Thổ Cầu (~2.1 giây): 0–0.3 đất rung, vết nứt chạy từ mép dưới lên; 0.12–0.4 món hoá đá từ dưới lên;
     * 0.42 vỡ "ầm" thành từng tảng bắn lên rồi rơi xuống nền, bụi đất tung; 0.62–1 tảng đá lăn lộc cộc về miệng.
     */
    private fun drawEarth(canvas: Canvas, from: RectF, p: Float) {
        val bmp = flyBitmap
        val brk = 0.42f
        val floor = from.bottom + 6 * d
        // Rung: mạnh dần tới lúc vỡ.
        val shakeAmp = if (p < brk) 5 * d * (0.3f + 0.7f * p / brk) else 0f
        val sx = shakeAmp * sin(p * 260f); val sy = shakeAmp * 0.5f * sin(p * 330f + 1f)

        // Bụi đất ở mép dưới ngay từ đầu.
        val dustA = if (p < brk) p / brk else (1f - (p - brk) / 0.4f).coerceIn(0f, 1f)
        if (dustA > 0f) {
            for (k in 0 until 9) {
                val ph = (k * 0.37f + p * 3f) % 1f
                val px = from.left + from.width() * ((k + 0.5f) / 9f) + 10 * d * sin(k * 2.3f + p * 9f)
                val py = from.bottom - ph * 34 * d
                earthPaint.color = if (k % 2 == 0) 0xFFB08A5E.toInt() else 0xFF8C6A45.toInt()
                earthPaint.alpha = (150 * dustA * (1f - ph)).toInt()
                canvas.drawCircle(px, py, (6 + 10 * ph) * d, earthPaint)
            }
        }

        if (p < brk) {
            bgFill(canvas, from)
            canvas.save(); canvas.translate(sx, sy)
            if (bmp != null) canvas.drawBitmap(bmp, null, from, bmpPaint.apply { alpha = 255 }) else drawItem(canvas, from)
            // Hoá đá từ dưới lên.
            val stone = ((p - 0.1f) / 0.28f).coerceIn(0f, 1f)
            if (stone > 0f && bmp != null) {
                val sy0 = from.bottom - from.height() * stone
                canvas.save(); canvas.clipRect(from.left, sy0, from.right, from.bottom)
                canvas.drawBitmap(bmp, null, from, stonePaint)
                canvas.restore()
                // Mép hoá đá gồ ghề.
                earthLine.color = 0xFF6E5540.toInt(); earthLine.alpha = 200; earthLine.strokeWidth = 2 * d
                canvas.drawLine(from.left, sy0, from.right, sy0, earthLine)
            }
            // Vết nứt.
            val cp = (p / 0.32f).coerceIn(0f, 1f)
            canvas.save(); canvas.clipRect(from.left - 4 * d, from.top - 4 * d, from.right + 4 * d, from.bottom + 4 * d)
            for (c in cracks) {
                if (c.at > cp) continue
                val f = ((cp - c.at) / 0.12f).coerceIn(0f, 1f)
                val ex = c.x0 + (c.x1 - c.x0) * f; val ey = c.y0 + (c.y1 - c.y0) * f
                earthLine.color = 0xFF3B2614.toInt(); earthLine.alpha = 240; earthLine.strokeWidth = c.w
                canvas.drawLine(c.x0, c.y0, ex, ey, earthLine)
                earthLine.color = 0xFFE8C9A0.toInt(); earthLine.alpha = 150; earthLine.strokeWidth = c.w * 0.35f
                canvas.drawLine(c.x0 + c.w * 0.6f, c.y0, ex + c.w * 0.6f, ey, earthLine)
            }
            canvas.restore()
            canvas.restore()
            return
        }

        // Tung bụi lúc vỡ.
        val boom = ((p - brk) / 0.25f).coerceIn(0f, 1f)
        if (boom < 1f) {
            for (k in 0 until 7) {
                val px = from.left + from.width() * (k / 6f)
                val rr = (20 + 50 * boom) * d * (0.7f + 0.3f * (k % 3))
                earthPaint.color = 0xFFC9A57A.toInt(); earthPaint.alpha = (130 * (1f - boom)).toInt()
                canvas.drawCircle(px, floor - rr * 0.4f, rr, earthPaint)
            }
        }
        if (bmp == null) { drawFlying(canvas, from, ((p - brk) / (1f - brk)), 25f); return }
        bgFill(canvas, from)
        val T = 2.1f
        for (rk in rocks) {
            // Pha rơi: bắn lên rồi rơi xuống nền (nảy nhẹ).
            val tau = ((p - brk) * T).coerceAtLeast(0f)
            val g = 2200 * d
            var x = rk.cx + rk.vx * minOf(tau, 0.5f)
            var y = rk.cy + rk.vy * tau + g * tau * tau
            val rest = floor - rk.h * 0.35f
            if (y > rest) y = rest - kotlin.math.abs(sin(tau * 14f)) * 10 * d * (1f - ((tau - 0.3f) / 0.3f).coerceIn(0f, 1f))
            var rot = rk.spin * minOf(tau, 0.45f)
            // Pha lăn về miệng.
            val q = ((p - 0.6f - rk.delay * 0.28f) / 0.3f).coerceIn(0f, 1f)
            if (q >= 1f) continue
            var sc = 1f
            if (q > 0f) {
                val e = q * q * (3 - 2 * q)
                x += (flyToX - x) * e
                y += (flyToY - y) * e - sin(e * 3.1416f) * 70 * d
                rot += e * 720f * (if (rk.vx > 0) 1 else -1)
                sc = 1f - 0.8f * e
            }
            canvas.save(); canvas.translate(x, y); canvas.rotate(rot); canvas.scale(sc, sc)
            canvas.save(); canvas.clipPath(rk.shape)
            shardDst.set(-rk.w / 2, -rk.h / 2, rk.w / 2, rk.h / 2)
            canvas.drawBitmap(bmp, rk.src, shardDst, stonePaint)
            canvas.restore()
            earthPaint.color = 0x33FFF0D8; canvas.drawCircle(-rk.w * 0.15f, -rk.h * 0.15f, minOf(rk.w, rk.h) * 0.22f, earthPaint)
            earthLine.color = 0xFF4E3B2B.toInt(); earthLine.alpha = 230; earthLine.strokeWidth = 1.8f * d
            canvas.drawPath(rk.shape, earthLine)
            canvas.restore()
        }
    }

    // ---- Quang Cầu: luồng sáng chiếu xuống, món tan thành hạt sáng ----
    private class Mote(val x: Float, val y: Float, val color: Int, val delay: Float, val size: Float, val wob: Float, val star: Boolean)
    private val motes = ArrayList<Mote>()
    private val lightPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun makeMotes(from: RectF, bmp: Bitmap?) {
        motes.clear()
        fireBg = bmp?.let { runCatching { it.getPixel(2, 2) }.getOrNull() } ?: 0
        val rnd = java.util.Random()
        val cols = 16
        val cell = from.width() / cols
        val rows = (from.height() / cell).toInt().coerceIn(2, 30)
        for (r in 0 until rows) for (c in 0 until cols) {
            val x = from.left + (c + rnd.nextFloat()) * cell; val y = from.top + (r + rnd.nextFloat()) * from.height() / rows
            var col = 0xFFFFE680.toInt()
            if (bmp != null) {
                val px = runCatching { bmp.getPixel(((x - from.left) / from.width() * bmp.width).toInt().coerceIn(0, bmp.width - 1),
                    ((y - from.top) / from.height() * bmp.height).toInt().coerceIn(0, bmp.height - 1)) }.getOrDefault(0)
                // Pha màu món với vàng sáng để hạt nào cũng rực.
                val rr = (Color.red(px) + 3 * 255) / 4; val gg = (Color.green(px) + 3 * 190) / 4; val bb = (Color.blue(px) + 3 * 40) / 4
                col = Color.rgb(rr, gg, bb)
            }
            motes += Mote(x, y, col, (r.toFloat() / rows) * 0.16f + rnd.nextFloat() * 0.05f, (2.2f + 2.5f * rnd.nextFloat()) * d,
                rnd.nextFloat() * 6.28f, rnd.nextFloat() < 0.08f)
        }
    }

    private fun sparkle(canvas: Canvas, x: Float, y: Float, s: Float, alpha: Int) {
        val pth = android.graphics.Path()
        pth.moveTo(x, y - s); pth.quadTo(x, y, x + s, y); pth.quadTo(x, y, x, y + s); pth.quadTo(x, y, x - s, y); pth.quadTo(x, y, x, y - s); pth.close()
        lightPaint.color = Color.WHITE; lightPaint.alpha = alpha
        canvas.drawPath(pth, lightPaint)
    }

    /**
     * Quang Cầu (~2 giây): 0–0.2 cột sáng từ trên chiếu xuống món; 0.15–0.45 món rực sáng, tia sáng xoay phía sau;
     * 0.42–0.6 món tan thành hạt sáng từ trên xuống; 0.5–0.92 hạt sáng bay vòng cung vào miệng; cuối chớp sáng.
     */
    private fun drawLight(canvas: Canvas, from: RectF, p: Float) {
        val bmp = flyBitmap
        val top = loc[1].toFloat()
        val cx = from.centerX(); val cy = from.centerY()
        // Ánh vàng ấm nhẹ cả màn hình.
        val warm = when { p < 0.15f -> p / 0.15f; p < 0.7f -> 1f; else -> (1f - (p - 0.7f) / 0.3f).coerceAtLeast(0f) }
        lightPaint.color = 0xFFFFF2C0.toInt(); lightPaint.alpha = (45 * warm).toInt()
        canvas.drawRect(loc[0].toFloat(), top, loc[0] + width.toFloat(), top + height, lightPaint)

        // Tia sáng xoay sau món.
        val rays = when { p < 0.15f -> 0f; p < 0.3f -> (p - 0.15f) / 0.15f; p < 0.6f -> 1f; else -> (1f - (p - 0.6f) / 0.15f).coerceAtLeast(0f) }
        if (rays > 0f) {
            val R = kotlin.math.hypot(from.width(), from.height()) * 0.5f * (0.6f + 0.4f * rays)
            lightPaint.shader = android.graphics.RadialGradient(cx, cy, R, intArrayOf(0x99FFF3B0.toInt(), 0x44FFD54F, 0x00FFD54F), floatArrayOf(0f, 0.45f, 1f), android.graphics.Shader.TileMode.CLAMP)
            lightPaint.alpha = (255 * rays).toInt()
            val rot = p * 120f
            val pth = android.graphics.Path()
            for (k in 0 until 14) {
                val a = Math.toRadians((rot + k * 360f / 14).toDouble())
                val w = Math.toRadians(7.0)
                pth.moveTo(cx, cy)
                pth.lineTo(cx + R * kotlin.math.cos(a - w).toFloat(), cy + R * kotlin.math.sin(a - w).toFloat())
                pth.lineTo(cx + R * kotlin.math.cos(a + w).toFloat(), cy + R * kotlin.math.sin(a + w).toFloat())
                pth.close()
            }
            canvas.drawPath(pth, lightPaint)
            lightPaint.shader = null
        }

        // Cột sáng chiếu từ trên xuống.
        val beamIn = (p / 0.2f).coerceIn(0f, 1f)
        val beamOut = (1f - (p - 0.55f) / 0.2f).coerceIn(0f, 1f)
        val beam = beamIn * beamOut
        if (beam > 0f) {
            val bw = from.width() * (0.25f + 0.3f * beamIn) / 2
            val bottom = top + (from.bottom - top) * beamIn
            lightPaint.shader = android.graphics.LinearGradient(cx - bw, 0f, cx + bw, 0f,
                intArrayOf(0x00FFE680, 0x99FFE680.toInt(), 0xEEFFFFFF.toInt(), 0x99FFE680.toInt(), 0x00FFE680),
                floatArrayOf(0f, 0.3f, 0.5f, 0.7f, 1f), android.graphics.Shader.TileMode.CLAMP)
            lightPaint.alpha = (230 * beam).toInt()
            canvas.drawRect(cx - bw, top, cx + bw, bottom, lightPaint)
            lightPaint.shader = null
        }

        // Món rực sáng, rồi tan dần từ trên xuống.
        val glow = ((p - 0.12f) / 0.3f).coerceIn(0f, 1f)
        val dissolve = ((p - 0.42f) / 0.18f).coerceIn(0f, 1f)
        if (p > 0.42f) bgFill(canvas, from)
        if (dissolve < 1f) {
            val cutY = from.top + from.height() * dissolve
            canvas.save(); canvas.clipRect(from.left - 20 * d, cutY, from.right + 20 * d, from.bottom + 20 * d)
            for (k in 3 downTo 1) {
                glowPaint.style = Paint.Style.STROKE; glowPaint.color = 0xFFFFD54F.toInt()
                glowPaint.alpha = (70 * glow / k).toInt(); glowPaint.strokeWidth = k * 7 * d
                canvas.drawRoundRect(from, 12 * d, 12 * d, glowPaint)
            }
            if (bmp != null) canvas.drawBitmap(bmp, null, from, bmpPaint.apply { alpha = 255 }) else drawItem(canvas, from)
            glowPaint.style = Paint.Style.FILL; glowPaint.color = 0xFFFFFBE6.toInt(); glowPaint.alpha = (200 * glow).toInt()
            canvas.drawRoundRect(from, 10 * d, 10 * d, glowPaint)
            // Viền đang tan sáng loá.
            if (dissolve > 0f) {
                glowPaint.shader = android.graphics.LinearGradient(0f, cutY, 0f, cutY + 16 * d, 0xFFFFFFFF.toInt(), 0x00FFF3B0, android.graphics.Shader.TileMode.CLAMP)
                glowPaint.alpha = 255
                canvas.drawRect(from.left, cutY, from.right, cutY + 16 * d, glowPaint)
                glowPaint.shader = null
            }
            canvas.restore()
        }

        // Hạt sáng: bung ra, lơ lửng lấp lánh, rồi bay vòng cung vào miệng.
        for (m in motes) {
            val born = 0.42f + m.delay
            if (p < born) continue
            val q = ((p - 0.52f - m.delay * 1.4f) / 0.36f).coerceIn(0f, 1f)
            if (q >= 1f) continue
            val lift = ((p - born) / 0.25f).coerceIn(0f, 1f)
            val fx = m.x + 10 * d * sin(m.wob + p * 12f) * lift
            val fy = m.y - 22 * d * lift
            val e = q * q * (3 - 2 * q)
            val ctrlX = (fx + flyToX) / 2 + 60 * d * sin(m.wob); val ctrlY = minOf(fy, flyToY) - 90 * d
            val u = 1f - e
            val x = u * u * fx + 2 * u * e * ctrlX + e * e * flyToX
            val y = u * u * fy + 2 * u * e * ctrlY + e * e * flyToY
            val tw = 0.65f + 0.35f * sin(m.wob * 3f + p * 40f)
            val s = m.size * (1f - 0.6f * e) * tw
            glowPaint.style = Paint.Style.FILL; glowPaint.color = m.color; glowPaint.alpha = (60 * (1f - 0.5f * e)).toInt()
            canvas.drawCircle(x, y, s * 2.2f, glowPaint)
            glowPaint.alpha = (120 * (1f - 0.5f * e)).toInt()
            canvas.drawCircle(x, y, s * 1.5f, glowPaint)
            glowPaint.alpha = 255; canvas.drawCircle(x, y, s, glowPaint)
            lightPaint.color = Color.WHITE; lightPaint.alpha = 230; canvas.drawCircle(x, y, s * 0.5f, lightPaint)
            if (m.star) sparkle(canvas, x, y, s * 4f * tw, (230 * (1f - e)).toInt())
        }

        // Chớp sáng ở miệng.
        val flash = ((p - 0.86f) / 0.14f).coerceIn(0f, 1f)
        if (flash > 0f) {
            val a = sin(flash * 3.1416f)
            lightPaint.shader = android.graphics.RadialGradient(flyToX, flyToY, 70 * d, intArrayOf(0xFFFFFFFF.toInt(), 0x88FFE680.toInt(), 0x00FFE680), floatArrayOf(0f, 0.4f, 1f), android.graphics.Shader.TileMode.CLAMP)
            lightPaint.alpha = (255 * a).toInt()
            canvas.drawCircle(flyToX, flyToY, 70 * d, lightPaint)
            lightPaint.shader = null
            sparkle(canvas, flyToX, flyToY, 40 * d * a, (255 * a).toInt())
        }
    }

    // ---- Ám Cầu: bóng tối loang, xúc tu kéo món chìm xuống, hoá khói tím ----
    private class Tendril(val x: Float, val len: Float, val delay: Float, val phase: Float, val w: Float, val lean: Float)
    private val tendrils = ArrayList<Tendril>()
    private val darkPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val darkLine = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }

    private fun hash(k: Int): Float { val x = kotlin.math.sin(k * 12.9898f + 78.233f) * 43758.547f; return x - kotlin.math.floor(x) }

    private fun makeTendrils(from: RectF) {
        tendrils.clear()
        fireBg = flyBitmap?.let { runCatching { it.getPixel(2, 2) }.getOrNull() } ?: 0
        val rnd = java.util.Random()
        val n = 11
        for (k in 0 until n) {
            val f = (k + 0.5f) / n
            val x = from.left - from.width() * 0.04f + from.width() * 1.08f * f
            val edge = kotlin.math.abs(f - 0.5f) * 2f   // xúc tu ở mép dài hơn, quấn lên hai bên
            tendrils += Tendril(x, from.height() * (0.4f + 0.5f * edge) + 14 * d * rnd.nextFloat(), rnd.nextFloat() * 0.08f,
                rnd.nextFloat() * 6.28f, (10 + 7 * rnd.nextFloat()) * d, -(f - 0.5f) * 0.9f)
        }
    }

    /**
     * Ám Cầu (~2.1 giây): 0–0.25 vũng bóng tối loang dưới món; 0.1–0.45 xúc tu đen trườn lên quấn món, bóng tối ăn dần từ mép vào;
     * 0.48–0.72 món bị kéo chìm vào vũng (gợn tròn tím); 0.7–1 vũng hoá làn khói tím uốn lượn bay vào miệng.
     */
    private fun drawDark(canvas: Canvas, from: RectF, p: Float) {
        val bmp = flyBitmap
        val poolY = from.bottom
        val cx = from.centerX()
        val spread = (p / 0.25f).coerceIn(0f, 1f)
        val lift = ((p - 0.7f) / 0.3f).coerceIn(0f, 1f)
        val poolW = from.width() * 0.72f * (1f - (1f - spread) * (1f - spread)) * (1f - lift)
        val poolH = maxOf(poolW * 0.2f, 1f)

        // Bóng tối phủ nhẹ xung quanh.
        val dim = when { p < 0.2f -> p / 0.2f; p < 0.75f -> 1f; else -> (1f - (p - 0.75f) / 0.25f).coerceAtLeast(0f) }
        darkPaint.color = 0xFF0B0614.toInt(); darkPaint.alpha = (70 * dim).toInt()
        canvas.drawRect(loc[0].toFloat(), loc[1].toFloat(), loc[0] + width.toFloat(), loc[1] + height.toFloat(), darkPaint)

        // Vũng bóng tối.
        fun pool() {
            if (poolW < 2f) return
            darkPaint.shader = android.graphics.RadialGradient(cx, poolY, poolW, intArrayOf(0xFF050208.toInt(), 0xEE1A0B2E.toInt(), 0x663A1660, 0x003A1660),
                floatArrayOf(0f, 0.55f, 0.8f, 1f), android.graphics.Shader.TileMode.CLAMP)
            canvas.save(); canvas.scale(1f, poolH / poolW, cx, poolY)
            canvas.drawCircle(cx, poolY, poolW, darkPaint)
            canvas.restore(); darkPaint.shader = null
        }
        pool()

        // Món: bóng tối ăn dần từ mép vào, rồi bị kéo chìm.
        val sink = ((p - 0.48f) / 0.24f).coerceIn(0f, 1f)
        if (sink < 1f) {
            val se = sink * sink
            val dy = from.height() * se
            val r = RectF(from.left + from.width() * 0.08f * se, from.top + dy, from.right - from.width() * 0.08f * se, from.bottom + dy)
            canvas.save(); canvas.clipRect(from.left - 40 * d, from.top - 40 * d, from.right + 40 * d, poolY)
            bgFill(canvas, from)
            if (bmp != null) canvas.drawBitmap(bmp, null, r, bmpPaint.apply { alpha = 255 }) else drawItem(canvas, r)
            val eat = ((p - 0.15f) / 0.35f).coerceIn(0f, 1f)
            if (eat > 0f) {
                // Mực bóng tối loang từ mép vào, mép loang có viền tím.
                canvas.save(); canvas.clipRect(r)
                val maxR = minOf(r.width(), r.height()) * 0.75f + r.width() * 0.12f
                for (pass in 0..1) {
                    for (k in 0 until 40) {
                        val f = (k + 0.5f * hash(k * 7 + 3)) / 40f
                        val per = f * 2 * (r.width() + r.height())
                        val (ex, ey) = when {
                            per < r.width() -> r.left + per to r.top
                            per < r.width() + r.height() -> r.right to r.top + per - r.width()
                            per < 2 * r.width() + r.height() -> r.right - (per - r.width() - r.height()) to r.bottom
                            else -> r.left to r.bottom - (per - 2 * r.width() - r.height())
                        }
                        val rr = maxR * eat * (0.35f + 0.75f * hash(k)) + (if (pass == 0) 4 * d else 0f)
                        if (pass == 0) { darkPaint.color = 0xFF7B4FD0.toInt(); darkPaint.alpha = 150 } else { darkPaint.color = 0xFF0B0614.toInt(); darkPaint.alpha = 245 }
                        canvas.drawCircle(ex, ey, rr, darkPaint)
                    }
                }
                canvas.restore()
            }
            canvas.restore()
        }

        // Xúc tu: trườn lên từ vũng, uốn éo, rút xuống theo món.
        val grow = ((p - 0.08f) / 0.32f).coerceIn(0f, 1f)
        val retract = ((p - 0.5f) / 0.25f).coerceIn(0f, 1f)
        for (tn in tendrils) {
            val g = ((grow - tn.delay) / (1f - tn.delay)).coerceIn(0f, 1f) * (1f - retract)
            if (g <= 0.01f) continue
            val L = tn.len * (1f - (1f - g) * (1f - g))
            val segs = 18
            val xs = FloatArray(segs + 1); val ys = FloatArray(segs + 1)
            xs[0] = tn.x; ys[0] = poolY
            for (i in 1..segs) {
                val f = i.toFloat() / segs
                // Càng lên cao càng cong vào giữa món (quấn lấy), uốn éo theo thời gian.
                val ang = tn.lean * f * 1.6f + 0.5f * sin(tn.phase + f * 4.5f + p * 14f) * f
                xs[i] = xs[i - 1] + kotlin.math.sin(ang) * L / segs
                ys[i] = ys[i - 1] - kotlin.math.cos(ang) * L / segs
            }
            val left = android.graphics.Path(); val right = ArrayList<FloatArray>()
            for (i in 0..segs) {
                val f = i.toFloat() / segs
                val j = minOf(i, segs - 1)
                val dx = xs[j + 1] - xs[j]; val dy = ys[j + 1] - ys[j]
                val len = kotlin.math.hypot(dx, dy).coerceAtLeast(0.01f)
                val w = tn.w * (1f - 0.92f * f) / 2
                val nx = -dy / len * w; val ny = dx / len * w
                if (i == 0) left.moveTo(xs[i] + nx, ys[i] + ny) else left.lineTo(xs[i] + nx, ys[i] + ny)
                right += floatArrayOf(xs[i] - nx, ys[i] - ny)
            }
            for (i in right.indices.reversed()) left.lineTo(right[i][0], right[i][1])
            left.close()
            darkLine.color = 0xFF9B6BFF.toInt(); darkLine.alpha = 210; darkLine.strokeWidth = 2.6f * d; darkLine.strokeJoin = Paint.Join.ROUND
            canvas.drawPath(left, darkLine)
            darkPaint.color = 0xFF221038.toInt(); darkPaint.alpha = 255
            canvas.drawPath(left, darkPaint)
            val px = xs[segs]; val py = ys[segs]
            // Đốm tím sáng ở đầu xúc tu.
            darkPaint.color = 0xFFB98CFF.toInt(); darkPaint.alpha = (200 * g).toInt()
            canvas.drawCircle(px, py, 1.8f * d, darkPaint)
        }

        // Gợn sóng tím trên vũng khi món chìm.
        if (sink > 0f && sink < 1f || (p in 0.72f..0.8f)) {
            for (k in 0 until 3) {
                val ph = ((sink * 1.5f + k * 0.33f) % 1f)
                darkLine.color = 0xFF9B6BFF.toInt(); darkLine.alpha = (160 * (1f - ph)).toInt(); darkLine.strokeWidth = 2 * d
                val rw = from.width() * (0.15f + 0.45f * ph); val rh = rw * 0.16f
                canvas.drawOval(cx - rw, poolY - rh, cx + rw, poolY + rh, darkLine)
            }
        }

        // Đốm tím bay lên lơ lửng.
        if (p > 0.15f && p < 0.85f) {
            for (k in 0 until 10) {
                val ph = ((p - 0.15f) * 2.2f + k * 0.1f) % 1f
                val ex = from.left + from.width() * ((k * 0.618f) % 1f)
                val ey = poolY - ph * from.height() * 1.1f
                darkPaint.color = if (k % 2 == 0) 0xFF8E5CFF.toInt() else 0xFF3A1660.toInt(); darkPaint.alpha = (180 * (1f - ph) * dim).toInt()
                canvas.drawCircle(ex + 6 * d * sin(ph * 9f + k), ey, (2 + 2 * (k % 3)) * d, darkPaint)
            }
        }

        // Khói tím: vũng bốc thành dải khói uốn lượn bay vào miệng.
        if (lift > 0f) {
            val n = 90
            val smoke = android.graphics.Path(); var started = false
            for (i in 0 until n) {
                val u = (lift * 1.35f - i * 0.004f).coerceIn(0f, 1f)
                if (u <= 0f || u >= 1f) continue
                val w = 1f - u
                val ctrlX = (cx + flyToX) / 2 + 80 * d * sin(i * 0.05f + p * 8f)
                val ctrlY = minOf(poolY, flyToY) - 60 * d
                val x = w * w * cx + 2 * w * u * ctrlX + u * u * flyToX + (1f - u) * from.width() * 0.18f * sin(i * 0.12f + p * 6f)
                val y = w * w * poolY + 2 * w * u * ctrlY + u * u * flyToY
                if (!started) { smoke.moveTo(x, y); started = true } else smoke.lineTo(x, y)
            }
            if (started) {
                darkLine.strokeJoin = Paint.Join.ROUND
                for ((col, wd, al) in listOf(Triple(0xFF1A0B2E.toInt(), 30f, 50), Triple(0xFF2A1048.toInt(), 18f, 110), Triple(0xFF6B35B8.toInt(), 8f, 150), Triple(0xFFC9A8FF.toInt(), 2.5f, 160))) {
                    darkLine.color = col; darkLine.alpha = (al * (1f - 0.5f * lift)).toInt(); darkLine.strokeWidth = wd * d * (1f - 0.5f * lift)
                    canvas.drawPath(smoke, darkLine)
                }
            }
            // Mắt khói tím loé ở miệng lúc nuốt.
            val fl = ((p - 0.9f) / 0.1f).coerceIn(0f, 1f)
            if (fl > 0f) {
                darkPaint.shader = android.graphics.RadialGradient(flyToX, flyToY, 60 * d, intArrayOf(0xCC9B6BFF.toInt(), 0x003A1660), null, android.graphics.Shader.TileMode.CLAMP)
                darkPaint.alpha = (255 * sin(fl * 3.1416f)).toInt()
                canvas.drawCircle(flyToX, flyToY, 60 * d, darkPaint); darkPaint.shader = null
            }
        }
    }


    // ---- Gió lốc của Phong Cầu ----
    private class Leaf(val y: Float, val delay: Float, val speed: Float, val size: Float, val spin: Float, val color: Int, val wob: Float)
    private val leaves = ArrayList<Leaf>()
    private val windPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val gustPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val leafPath = android.graphics.Path()

    private fun makeLeaves(from: RectF) {
        leaves.clear()
        val rnd = java.util.Random()
        val cols = intArrayOf(0xFF5DBB63.toInt(), 0xFF8BCF5A.toInt(), 0xFF3E9C5A.toInt(), 0xFFF2C14E.toInt(), 0xFFE8873A.toInt())
        for (k in 0 until 22) leaves += Leaf(from.top + from.height() * rnd.nextFloat(), 0.3f * rnd.nextFloat(), 0.8f + 0.7f * rnd.nextFloat(),
            (7 + 6 * rnd.nextFloat()) * d, (rnd.nextFloat() - 0.5f) * 1400f, cols[rnd.nextInt(cols.size)], rnd.nextFloat() * 6.28f)
    }

    /** Chiếc lá hình thoi bo tròn có gân giữa, tâm (x, y), nghiêng [rot] độ. */
    private fun leaf(canvas: Canvas, x: Float, y: Float, s: Float, rot: Float, color: Int, alpha: Int) {
        canvas.save(); canvas.rotate(rot, x, y)
        leafPath.reset()
        leafPath.moveTo(x - s, y)
        leafPath.quadTo(x - s * 0.2f, y - s * 0.75f, x + s, y)
        leafPath.quadTo(x - s * 0.2f, y + s * 0.75f, x - s, y)
        leafPath.close()
        windPaint.color = color; windPaint.alpha = alpha
        canvas.drawPath(leafPath, windPaint)
        gustPaint.color = 0xFF2E6B3A.toInt(); gustPaint.alpha = alpha / 2; gustPaint.strokeWidth = 1.1f * d
        canvas.drawLine(x - s * 0.9f, y, x + s * 0.8f, y, gustPaint)
        canvas.restore()
    }

    /**
     * Phong Cầu (~2.3 giây): 0–0.4 cơn gió quét ngang (vệt gió trắng, lá bay, chữ rung rinh);
     * 0.25–0.55 lốc xoáy thành hình giữa vùng; 0.42 đôi mắt sáng rực mở ra trong lốc;
     * 0.5–0.88 chữ/hình vỡ mảnh và lá bị hút xoắn vào lốc; 0.85–1 lốc chạy về miệng.
     */
    private fun drawWind(canvas: Canvas, from: RectF, p: Float) {
        val T = flyMsCur / 1000f
        val t = p * T
        val bmp = flyBitmap
        val vx0 = from.centerX(); val vy0 = from.centerY()
        val go = interp.getInterpolation(((p - 0.85f) / 0.15f).coerceIn(0f, 1f))
        val ox = vx0 + (flyToX - vx0) * go; val oy = vy0 + (flyToY - vy0) * go
        val form = ((p - 0.25f) / 0.3f).coerceIn(0f, 1f)
        val suck = ((p - 0.5f) / 0.38f).coerceIn(0f, 1f)
        val baseR = minOf(from.width() * 0.32f, from.height() * 0.4f).coerceAtLeast(40 * d)
        val R = baseR * (0.2f + 0.8f * (1f - (1f - form) * (1f - form))) * (1f - 0.88f * go)

        // Nội dung: rung rinh trong gió, rồi màn sương gió phủ dần chỗ cũ.
        canvas.save(); canvas.clipRect(from)
        if (suck == 0f && bmp != null) {
            val shake = 4 * d * sin(t * 30f) * (p / 0.4f).coerceAtMost(1f)
            canvas.drawBitmap(bmp, null, RectF(from.left + shake, from.top, from.right + shake, from.bottom), null)
        } else if (suck == 0f) drawItem(canvas, from)
        val mist = ((p - 0.2f) / 0.35f).coerceIn(0f, 1f) * (1f - go)
        if (mist > 0f) {
            windPaint.shader = android.graphics.RadialGradient(vx0, vy0, kotlin.math.hypot(from.width(), from.height()) * 0.6f,
                intArrayOf(Color.argb((235 * mist).toInt(), 214, 232, 226), Color.argb((215 * mist).toInt(), 236, 246, 242)), null, android.graphics.Shader.TileMode.CLAMP)
            canvas.drawRect(from, windPaint); windPaint.shader = null
        }
        canvas.restore()

        // Vệt gió quét ngang: các đường cong trắng lướt từ trái sang phải.
        val gust = (p / 0.55f).coerceIn(0f, 1f)
        if (gust < 1f) {
            for (k in 0 until 9) {
                val gy = from.top + from.height() * ((k + 0.5f) / 9f) + 10 * d * sin(k * 1.7f)
                val head = from.left - 120 * d + (from.width() + 240 * d) * ((gust * 1.4f - k * 0.05f).coerceIn(0f, 1.2f))
                val len = (90 + 50 * (k % 3)) * d
                val sp = android.graphics.Path()
                sp.moveTo(head - len, gy)
                sp.cubicTo(head - len * 0.6f, gy - 14 * d, head - len * 0.3f, gy + 12 * d, head, gy - 4 * d)
                gustPaint.color = Color.WHITE; gustPaint.alpha = (210 * (1f - gust)).toInt(); gustPaint.strokeWidth = (2.5f + (k % 2)) * d
                canvas.drawPath(sp, gustPaint)
                gustPaint.color = 0xFF9FD6C8.toInt(); gustPaint.alpha = (150 * (1f - gust)).toInt(); gustPaint.strokeWidth = 1.2f * d
                canvas.drawPath(sp, gustPaint)
            }
        }

        // Mảnh chữ/hình bị hút xoắn vào lốc.
        if (bmp != null && suck > 0f) {
            val sx = from.width() / bmp.width; val sy = from.height() / bmp.height
            for (sh in shards) {
                val q = ((suck - sh.delay) / (1f - sh.delay)).coerceIn(0f, 1f)
                if (q >= 1f) continue
                val e = q * q * (3 - 2 * q)
                val dx = sh.cx - vx0; val dy = sh.cy - vy0
                val r0 = kotlin.math.hypot(dx, dy); val a0 = kotlin.math.atan2(dy, dx)
                val a = a0 + e * 9f
                val rr = r0 * (1 - e)
                val cxs = vx0 + (ox - vx0) * e; val cys = vy0 + (oy - vy0) * e
                val px = cxs + rr * kotlin.math.cos(a); val py = cys + rr * (1f - 0.5f * e) * sin(a)
                val sc = 1f - 0.9f * e
                if (sc < 0.08f) continue
                val w = sh.src.width() * sx * sc; val h = sh.src.height() * sy * sc
                canvas.save(); canvas.rotate(sh.spin * e, px, py)
                shardDst.set(px - w / 2, py - h / 2, px + w / 2, py + h / 2)
                bmpPaint.alpha = (255 * (1f - 0.3f * e)).toInt()
                canvas.drawBitmap(bmp, sh.src, shardDst, bmpPaint)
                canvas.restore()
            }
        }

        // Lốc xoáy gió: phễu xám trắng trong suốt, vệt gió xoắn quanh thân.
        if (R > 3 * d) {
            val funnelH = R * 2.1f
            val topY = oy - funnelH * 0.55f; val botY = oy + funnelH * 0.45f
            val sway = R * 0.22f * sin(t * 4f)
            val funnel = android.graphics.Path().apply {
                moveTo(ox - R, topY)
                cubicTo(ox - R * 0.7f, topY + funnelH * 0.5f, ox - R * 0.18f + sway, botY - funnelH * 0.2f, ox + sway * 1.5f, botY)
                cubicTo(ox + R * 0.18f + sway, botY - funnelH * 0.2f, ox + R * 0.7f, topY + funnelH * 0.5f, ox + R, topY)
                close()
            }
            windPaint.shader = android.graphics.LinearGradient(ox - R, 0f, ox + R, 0f,
                intArrayOf(0xAA8FA3A8.toInt(), 0xCCE9F3F1.toInt(), 0xAA6E8389.toInt()), floatArrayOf(0f, 0.45f, 1f), android.graphics.Shader.TileMode.CLAMP)
            canvas.drawPath(funnel, windPaint); windPaint.shader = null
            canvas.save(); canvas.clipPath(funnel)
            val spin = t * 1100f
            for (k in 0 until 11) {
                val f = k / 10f
                val yy = topY + funnelH * f
                val rx = R * (1.05f - 0.92f * f); val ry = maxOf(rx * 0.26f, 2 * d)
                val xx = ox + sway * 1.5f * f * f
                val ov = RectF(xx - rx, yy - ry, xx + rx, yy + ry)
                gustPaint.color = Color.WHITE; gustPaint.alpha = 230; gustPaint.strokeWidth = (3.2f - 1.6f * f) * d
                canvas.drawArc(ov, (spin * (1 + f)) % 360f, 120f, false, gustPaint)
                gustPaint.color = 0xFF5F7479.toInt(); gustPaint.alpha = 140; gustPaint.strokeWidth = 1.4f * d
                canvas.drawArc(ov, (spin * (1 + f) + 190f) % 360f, 70f, false, gustPaint)
            }
            canvas.restore()
            // Đôi mắt sáng rực trong lốc: mở dần, chớp một cái, lấp lánh.
            val eyeOpen = when {
                p < 0.42f -> 0f
                p < 0.5f -> (p - 0.42f) / 0.08f
                p in 0.64f..0.68f -> 1f - kotlin.math.abs(p - 0.66f) / 0.02f * 0f - (1f - kotlin.math.abs(p - 0.66f) / 0.02f).coerceIn(0f, 1f) * 0.9f
                else -> 1f
            } * (1f - go)
            if (eyeOpen > 0.02f) {
                val ey = topY + funnelH * 0.3f
                val ew = R * 0.26f; val eh = R * 0.13f * eyeOpen
                for (sgn in floatArrayOf(-1f, 1f)) {
                    val ex = ox + sgn * R * 0.3f + sway * 0.4f
                    windPaint.shader = android.graphics.RadialGradient(ex, ey, ew * 2.6f,
                        intArrayOf(0xEEFFF6B0.toInt(), 0x88FFE066.toInt(), 0x00FFE066), floatArrayOf(0f, 0.35f, 1f), android.graphics.Shader.TileMode.CLAMP)
                    windPaint.alpha = (255 * eyeOpen).toInt()
                    canvas.drawCircle(ex, ey, ew * 2.6f, windPaint); windPaint.shader = null
                    // Mắt xếch hình hạt dừa, lõi trắng.
                    val ep = android.graphics.Path()
                    ep.moveTo(ex - ew, ey + sgn * 0f)
                    ep.quadTo(ex, ey - eh * 1.4f - sgn * 0f, ex + ew, ey - sgn * eh * 0.5f)
                    ep.quadTo(ex, ey + eh * 1.2f, ex - ew, ey)
                    ep.close()
                    windPaint.color = 0xFFFFF4C2.toInt(); windPaint.alpha = 255
                    canvas.drawPath(ep, windPaint)
                    windPaint.color = Color.WHITE
                    canvas.drawCircle(ex, ey - eh * 0.1f, eh * 0.45f, windPaint)
                }
            }
        }

        // Lá bay: bị gió thổi ngang qua rồi cuốn vào lốc.
        for ((i, lf) in leaves.withIndex()) {
            val q0 = ((p - lf.delay) / 0.5f).coerceIn(0f, 1f)
            if (q0 <= 0f) continue
            var x = from.left - 40 * d + (from.width() + 80 * d) * (q0 * lf.speed).coerceAtMost(1.1f)
            var y = lf.y + 22 * d * sin(t * 4f + lf.wob)
            val q = ((p - 0.45f - lf.delay * 0.4f) / 0.45f).coerceIn(0f, 1f)
            if (q >= 1f) continue
            if (q > 0f) {
                val e = q * q
                val ang = lf.wob + e * 10f
                val rr = R * 1.4f * (1f - e)
                x += (ox + rr * kotlin.math.cos(ang) - x) * minOf(1f, e * 1.5f)
                y += (oy + rr * 0.4f * sin(ang) - y) * minOf(1f, e * 1.5f)
            }
            leaf(canvas, x, y, lf.size * (1f - 0.7f * q), lf.spin * t + i * 40f, lf.color, (255 * (1f - q * 0.5f)).toInt())
        }
    }

    // ---- Lửa của Hoả Cầu ----
    /** kind: 0 = đốm lửa, 1 = tàn tro (vảy đen/xám), 2 = khói. */
    private class Ash(val x: Float, val y: Float, val ts: Float, val vx: Float, val rise: Float, val size: Float,
                      val kind: Int, val spin: Float, val delay: Float, val color: Int)
    private val ash = ArrayList<Ash>()
    private var fireBg = 0
    private val firePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fPath = android.graphics.Path()

    private fun makeAsh(from: RectF, bmp: Bitmap?) {
        ash.clear()
        val rnd = java.util.Random()
        fireBg = bmp?.let { runCatching { it.getPixel(2, 2) }.getOrNull() } ?: 0
        val n = (from.width() * from.height() / (d * d * 260f)).toInt().coerceIn(40, 140)
        for (k in 0 until n) {
            val x = from.left + from.width() * rnd.nextFloat()
            val y = from.top + from.height() * rnd.nextFloat()
            val ts = (from.bottom - y) / from.height() * 0.48f + 0.04f * rnd.nextFloat()
            val roll = rnd.nextFloat()
            val kind = when { roll < 0.4f -> 0; roll < 0.86f -> 1; else -> 2 }
            // Tàn tro lấy màu từ chính chữ/hình chỗ đó (chữ đen thành vảy than đen).
            var col = 0xFF3A3A3A.toInt()
            if (bmp != null && kind == 1) {
                val px = (((x - from.left) / from.width()) * (bmp.width - 1)).toInt().coerceIn(0, bmp.width - 1)
                val py = (((y - from.top) / from.height()) * (bmp.height - 1)).toInt().coerceIn(0, bmp.height - 1)
                val c = runCatching { bmp.getPixel(px, py) }.getOrDefault(col)
                val lum = (Color.red(c) * 0.3f + Color.green(c) * 0.59f + Color.blue(c) * 0.11f)
                col = if (lum < 120) 0xFF1E1A18.toInt() else Color.rgb((Color.red(c) * 0.45f + 60).toInt(), (Color.green(c) * 0.4f + 55).toInt(), (Color.blue(c) * 0.35f + 50).toInt())
            }
            ash += Ash(x, y, ts, (rnd.nextFloat() - 0.5f) * 40 * d, (50 + 90 * rnd.nextFloat()) * d,
                (if (kind == 2) 5 + 5 * rnd.nextFloat() else 2.5f + 3.5f * rnd.nextFloat()) * d,
                kind, (rnd.nextFloat() - 0.5f) * 900f, 0.22f * rnd.nextFloat(), col)
        }
    }

    /** Một lưỡi lửa: chân rộng ở (x, base), chóp nhọn ở trên, lắc lư. */
    private fun flame(canvas: Canvas, x: Float, base: Float, w: Float, h: Float, sway: Float, color: Int, alpha: Int) {
        fPath.reset()
        fPath.moveTo(x - w, base)
        fPath.cubicTo(x - w, base - h * 0.45f, x + sway - w * 0.3f, base - h * 0.7f, x + sway, base - h)
        fPath.cubicTo(x + sway + w * 0.3f, base - h * 0.7f, x + w, base - h * 0.45f, x + w, base)
        fPath.close()
        firePaint.color = color; firePaint.alpha = alpha
        canvas.drawPath(fPath, firePaint)
    }

    /**
     * Hoả Cầu (~1.9 giây): 0–0.5 lửa bén từ đáy món lên đỉnh, phần đã cháy hoá tro; tàn lửa, vảy tro, khói
     * bốc lên từ chỗ vừa cháy; 0.6–1 tất cả tro khói bị hít xoáy vào miệng.
     */
    private fun drawFire(canvas: Canvas, from: RectF, p: Float) {
        val T = flyMsCur / 1000f
        val burn = (p / 0.5f).coerceIn(0f, 1f)
        val lineY = from.bottom - (from.height() + 14 * d) * burn
        val t = p * T
        val inten = when { p < 0.5f -> 1f; else -> (1f - (p - 0.5f) / 0.14f).coerceIn(0f, 1f) }

        // Phần chưa cháy (phía trên vạch lửa) vẫn còn; phần dưới đã thành tro: phủ màu nền.
        canvas.save()
        canvas.clipRect(from)
        if (fireBg != 0) { firePaint.color = fireBg; firePaint.alpha = 255; canvas.drawRect(from.left, lineY, from.right, from.bottom, firePaint) }
        // Vệt cháy xém ám khói trên nền vừa cháy.
        val soot = ((1f - p) * 0x50).toInt().coerceAtLeast(0)
        firePaint.shader = android.graphics.LinearGradient(0f, lineY, 0f, lineY + 18 * d, (soot shl 24) or 0x301A10, 0x00301A10, android.graphics.Shader.TileMode.CLAMP)
        canvas.drawRect(from.left, lineY, from.right, minOf(from.bottom, lineY + 18 * d), firePaint); firePaint.shader = null
        canvas.save(); canvas.clipRect(from.left, from.top, from.right, lineY)
        drawItem(canvas, from)
        // Mép giấy cháy sém: nâu đen sát vạch lửa.
        firePaint.shader = android.graphics.LinearGradient(0f, lineY - 22 * d, 0f, lineY, 0x00000000, 0xEE2A1206.toInt(), android.graphics.Shader.TileMode.CLAMP)
        canvas.drawRect(from.left, lineY - 22 * d, from.right, lineY, firePaint); firePaint.shader = null
        canvas.restore()
        canvas.restore()

        // Viền than hồng + lưỡi lửa dọc vạch cháy.
        if (inten > 0f && burn > 0f) {
            val ly = maxOf(lineY, from.top)
            firePaint.shader = android.graphics.LinearGradient(0f, ly - 30 * d, 0f, ly + 8 * d,
                intArrayOf(0x00FF7A00, 0x99FF7A00.toInt(), 0xFFFFD27A.toInt()), floatArrayOf(0f, 0.7f, 1f), android.graphics.Shader.TileMode.CLAMP)
            firePaint.alpha = (255 * inten).toInt()
            canvas.drawRect(from.left, ly - 30 * d, from.right, ly + 4 * d, firePaint); firePaint.shader = null
            val step = 15 * d
            var x = from.left + step / 2; var k = 0
            while (x < from.right) {
                val fl = 0.65f + 0.35f * sin(t * 17f + k * 1.7f) * sin(t * 7f + k)
                val h = (26 + 22 * ((k * 37 % 11) / 10f)) * d * fl * inten
                val sway = 6 * d * sin(t * 9f + k * 0.9f)
                flame(canvas, x, ly + 4 * d, step * 0.75f, h * 1.25f, sway, 0xFFE8381A.toInt(), (220 * inten).toInt())
                flame(canvas, x, ly + 4 * d, step * 0.55f, h * 0.95f, sway * 0.8f, 0xFFFF8A1E.toInt(), (235 * inten).toInt())
                flame(canvas, x, ly + 4 * d, step * 0.32f, h * 0.55f, sway * 0.6f, 0xFFFFE27A.toInt(), (240 * inten).toInt())
                x += step; k++
            }
        }

        // Tàn lửa, vảy tro, khói bốc lên rồi bị hít vào miệng.
        for ((i, a) in ash.withIndex()) {
            if (p < a.ts) continue
            val age = (p - a.ts) * T
            var px = a.x + a.vx * age + 9 * d * sin(age * 3.2f + i)
            var py = a.y - a.rise * age - (if (a.kind == 2) 25 * d * age else 0f)
            val q = ((p - 0.6f - a.delay) / 0.3f).coerceIn(0f, 1f)
            if (q >= 1f) continue
            val e = q * q
            // Bị hút xoáy: vừa lại gần miệng vừa xoay quanh.
            if (q > 0f) {
                val ang = e * 5f + i
                val sw = (1 - e) * 30 * d * q
                px = px + (flyToX - px) * e + sw * kotlin.math.cos(ang)
                py = py + (flyToY - py) * e + sw * sin(ang)
            }
            val shrink = 1f - 0.85f * e
            when (a.kind) {
                0 -> {
                    val flick = 0.6f + 0.4f * sin(t * 25f + i * 2.3f)
                    val life = (1f - age / (T * 0.9f)).coerceIn(0.35f, 1f)
                    firePaint.shader = android.graphics.RadialGradient(px, py, a.size * 2.6f * shrink,
                        intArrayOf(0xFFFFF1B0.toInt(), 0xCCFF8A1E.toInt(), 0x00FF5A00), floatArrayOf(0f, 0.4f, 1f), android.graphics.Shader.TileMode.CLAMP)
                    firePaint.alpha = (255 * flick * life).toInt()
                    canvas.drawCircle(px, py, a.size * 2.6f * shrink, firePaint); firePaint.shader = null
                }
                1 -> {
                    canvas.save(); canvas.rotate(a.spin * age, px, py)
                    firePaint.color = a.color; firePaint.alpha = 235
                    val s = a.size * shrink
                    canvas.drawRect(px - s, py - s * 0.6f, px + s, py + s * 0.6f, firePaint)
                    // Mép tro còn hồng lửa lúc mới bay lên.
                    if (age < 0.35f) { firePaint.color = 0xFFFF6A1A.toInt(); firePaint.alpha = (200 * (1 - age / 0.35f)).toInt(); canvas.drawRect(px - s, py + s * 0.3f, px + s, py + s * 0.6f, firePaint) }
                    canvas.restore()
                }
                else -> {
                    val r = a.size * (1f + age * 0.9f) * shrink
                    val al = (70 * (1f - (age / (T * 1.1f))).coerceIn(0.2f, 1f) * (1f - 0.5f * e)).toInt()
                    firePaint.shader = android.graphics.RadialGradient(px, py, r, (al shl 24) or 0x6B6460, 0x006B6460, android.graphics.Shader.TileMode.CLAMP)
                    canvas.drawCircle(px, py, r, firePaint); firePaint.shader = null
                }
            }
        }
        firePaint.alpha = 255
    }

    // ---- Lốc xoáy nước của Thuỷ Cầu ----
    private val waterPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val streamPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }

    private val tintPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = android.graphics.LightingColorFilter(0xFFB8E4F0.toInt(), 0x00002A3A)
    }

    /**
     * Thuỷ Cầu – lốc xoáy nước (~1.7 giây):
     * 0–0.2 nước loang ra và lốc xoáy thành hình giữa vùng; 0.12–0.8 chữ/hình vỡ thành mảnh, bị cuốn vòng vòng
     * vào tâm lốc; 0.78–1 cả cột lốc chạy về miệng, nhỏ dần rồi bắn bọt "tõm".
     */
    private fun drawWater(canvas: Canvas, from: RectF, p: Float) {
        val t = p * flyMsCur / 1000f
        val bmp = flyBitmap
        val form = (p / 0.2f).coerceIn(0f, 1f)
        val suck = ((p - 0.12f) / 0.68f).coerceIn(0f, 1f)
        val go = interp.getInterpolation(((p - 0.78f) / 0.22f).coerceIn(0f, 1f))
        val vx0 = from.centerX(); val vy0 = from.centerY()
        val ox = vx0 + (flyToX - vx0) * go; val oy = vy0 + (flyToY - vy0) * go
        val baseR = minOf(from.width(), from.height()) * 0.42f
        val R = baseR * (0.25f + 0.75f * form) * (1f - 0.85f * go)

        // Nền nước loang ra phủ vùng bị cuốn (đậm ở tâm lốc), nhạt dần khi lốc rời đi.
        val cover = (form * 1.3f).coerceAtMost(1f) * (1f - go)
        if (cover > 0f) {
            canvas.save()
            canvas.clipPath(android.graphics.Path().apply { addRoundRect(from, 10 * d, 10 * d, android.graphics.Path.Direction.CW) })
            if (bmp != null && suck == 0f) canvas.drawBitmap(bmp, null, from, null)
            val reach = kotlin.math.hypot(from.width(), from.height()) * (0.15f + 0.85f * form)
            waterPaint.shader = android.graphics.RadialGradient(vx0, vy0, reach,
                intArrayOf(Color.argb((235 * cover).toInt(), 8, 84, 140), Color.argb((225 * cover).toInt(), 26, 150, 200), Color.argb((205 * cover).toInt(), 110, 214, 238)),
                floatArrayOf(0f, 0.45f, 1f), android.graphics.Shader.TileMode.CLAMP)
            canvas.drawRect(from, waterPaint); waterPaint.shader = null
            // Gợn sóng tròn lan ra trên mặt nước.
            for (k in 0..2) {
                val q = ((t * 0.9f + k / 3f) % 1f)
                ringPaint.strokeWidth = 2 * d; ringPaint.color = Color.argb((120 * (1 - q) * cover).toInt(), 255, 255, 255)
                canvas.drawCircle(vx0, vy0, baseR * (0.6f + 1.6f * q), ringPaint)
            }
            canvas.restore()
        }

        // Chữ và hình vỡ thành mảnh, bị cuốn xoắn ốc vào tâm lốc.
        if (bmp != null && suck > 0f) {
            val sx = from.width() / bmp.width; val sy = from.height() / bmp.height
            for (sh in shards) {
                val q = ((suck - sh.delay) / (1f - sh.delay)).coerceIn(0f, 1f)
                val e = q * q * (3 - 2 * q)
                val dx = sh.cx - vx0; val dy = sh.cy - vy0
                val r0 = kotlin.math.hypot(dx, dy)
                val a0 = kotlin.math.atan2(dy, dx)
                val a = a0 + e * 7.5f + q * 2f            // xoáy nhiều vòng
                val rr = r0 * (1 - e)
                val cxs = vx0 + (ox - vx0) * e; val cys = vy0 + (oy - vy0) * e
                val px = cxs + rr * kotlin.math.cos(a); val py = cys + rr * (1f - 0.45f * e) * kotlin.math.sin(a) - e * (1 - e) * 60 * d
                val sc = 1f - 0.92f * e
                if (sc < 0.08f || q >= 1f) continue
                val w = sh.src.width() * sx * sc; val h = sh.src.height() * sy * sc
                canvas.save(); canvas.rotate(a * 57.3f * 0.6f * e + sh.spin * 0.2f * e, px, py)
                shardDst.set(px - w / 2, py - h / 2, px + w / 2, py + h / 2)
                tintPaint.alpha = (255 * (1f - 0.35f * e)).toInt()
                canvas.drawBitmap(bmp, sh.src, shardDst, if (q > 0.05f) tintPaint else bmpPaint.apply { alpha = 255 })
                canvas.restore()
            }
        }

        // Lốc xoáy nước: các vòng elip chồng lên nhau xoay tít (phễu), tay xoắn bọt trắng, mắt lốc sâu.
        if (R > 2 * d) {
            val spin = t * 900f
            val funnelH = R * 1.35f
            val topY = oy - funnelH * 0.5f; val botY = oy + funnelH * 0.5f
            val sway = R * 0.18f * sin(t * 5f)
            // Thân phễu nước: rộng trên, nhọn dưới, đuôi lắc lư.
            val funnel = android.graphics.Path().apply {
                moveTo(ox - R, topY)
                cubicTo(ox - R * 0.75f, topY + funnelH * 0.45f, ox - R * 0.25f + sway, botY - funnelH * 0.25f, ox + sway * 1.4f, botY)
                cubicTo(ox + R * 0.25f + sway, botY - funnelH * 0.25f, ox + R * 0.75f, topY + funnelH * 0.45f, ox + R, topY)
                close()
            }
            waterPaint.shader = android.graphics.LinearGradient(ox - R, 0f, ox + R, 0f,
                intArrayOf(0xCC2BA6D9.toInt(), 0xEE7FDDF5.toInt(), 0xCC0E6FA8.toInt()), floatArrayOf(0f, 0.4f, 1f), android.graphics.Shader.TileMode.CLAMP)
            canvas.drawPath(funnel, waterPaint); waterPaint.shader = null
            // Vệt nước xoáy chạy vòng quanh thân phễu.
            canvas.save(); canvas.clipPath(funnel)
            for (k in 0 until 9) {
                val f = k / 8f
                val yy = topY + funnelH * f
                val rx = R * (1.05f - 0.9f * f); val ry = maxOf(rx * 0.28f, 2 * d)
                val xx = ox + sway * 1.4f * f * f
                ringPaint.strokeWidth = (4f - 2f * f) * d
                ringPaint.color = Color.argb(235, 255, 255, 255)
                canvas.save(); canvas.rotate(0f, xx, yy)
                val ov = RectF(xx - rx, yy - ry, xx + rx, yy + ry)
                canvas.drawArc(ov, (spin * (1 + f)) % 360f, 110f, false, ringPaint)
                ringPaint.color = Color.argb(160, 200, 245, 255); ringPaint.strokeWidth = 1.6f * d
                canvas.drawArc(ov, (spin * (1 + f) + 180f) % 360f, 80f, false, ringPaint)
                canvas.restore()
            }
            canvas.restore()
            // Miệng phễu trên cùng: vành nước trắng xoáy.
            ringPaint.strokeWidth = 3.5f * d; ringPaint.color = Color.argb(240, 255, 255, 255)
            val lip = RectF(ox - R, topY - R * 0.3f, ox + R, topY + R * 0.3f)
            canvas.drawArc(lip, (spin * 1.3f) % 360f, 220f, false, ringPaint)
            ringPaint.strokeWidth = 2.5f * d; ringPaint.color = Color.argb(220, 63, 182, 224)
            canvas.drawArc(lip, (spin * 1.3f + 220f) % 360f, 140f, false, ringPaint)
            // Tay xoắn ốc bọt nước toả ra trên mặt.
            streamPaint.color = Color.argb(200, 225, 250, 255)
            for (arm in 0 until 3) {
                val sp = android.graphics.Path()
                for (i in 0..24) {
                    val u = i / 24f
                    val ang = arm * 2.094f + u * 5.5f - t * 14f
                    val rr = R * 1.25f * (1f - u)
                    val x = ox + rr * kotlin.math.cos(ang); val y = topY + rr * 0.3f * kotlin.math.sin(ang)
                    if (i == 0) sp.moveTo(x, y) else sp.lineTo(x, y)
                }
                streamPaint.strokeWidth = 2.4f * d
                canvas.drawPath(sp, streamPaint)
            }
            // Mắt lốc.
            waterPaint.shader = android.graphics.RadialGradient(ox, topY, R * 0.35f,
                intArrayOf(0xEE04304F.toInt(), 0x8804304F.toInt(), 0x0004304F), floatArrayOf(0f, 0.6f, 1f), android.graphics.Shader.TileMode.CLAMP)
            canvas.drawOval(RectF(ox - R * 0.4f, topY - R * 0.12f, ox + R * 0.4f, topY + R * 0.12f), waterPaint)
            waterPaint.shader = null
            // Giọt nước văng ra quanh lốc.
            val rnd = java.util.Random(7)
            waterPaint.color = Color.parseColor("#8FE6F7")
            for (k in 0 until 14) {
                val ang = rnd.nextFloat() * 6.28f + t * (3f + rnd.nextFloat() * 3f)
                val dist = R * (1.1f + 0.5f * ((t * 1.3f + rnd.nextFloat()) % 1f))
                waterPaint.alpha = (220 * (1f - go)).toInt()
                canvas.drawCircle(ox + dist * kotlin.math.cos(ang), oy + dist * 0.45f * kotlin.math.sin(ang), (2 + 2.5f * rnd.nextFloat()) * d, waterPaint)
            }
            waterPaint.alpha = 255
        }

        // Tõm! Bọt nước bắn ra ở miệng lúc nuốt.
        if (p > 0.9f) {
            val k = (p - 0.9f) / 0.1f
            waterPaint.color = Color.parseColor("#6FDCF2"); waterPaint.alpha = (230 * (1f - k)).toInt()
            for (i in 0 until 8) {
                val a = i * 0.785f - 1.57f
                val dist = (10 + 34 * k) * d
                canvas.drawCircle(flyToX + dist * kotlin.math.cos(a), flyToY + dist * kotlin.math.sin(a) - 10 * d * k, (5 - 3 * k) * d, waterPaint)
            }
            waterPaint.alpha = 255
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

    // ---- Tự ẩn lớp phủ khi không có gì để vẽ ----
    // Lớp phủ trong suốt toàn màn hình mà cứ hiện thì máy phải ghép thêm một lớp cho MỌI khung hình của mọi app
    // → máy yếu bị lag. Không có gì để vẽ thì cho ẩn (INVISIBLE: hệ thống bỏ qua cửa sổ này), cần vẽ thì tự hiện lại.
    private val hideIfIdle = Runnable { if (!hasContent()) visibility = INVISIBLE }
    private fun hasContent() = target != null || coachAnchor != null || trayAnchor != null || dismissState != 0 || netTrail != null

    init { visibility = INVISIBLE }

    override fun invalidate() {
        removeCallbacks(hideIfIdle)
        if (visibility != VISIBLE) visibility = VISIBLE
        super.invalidate()
    }

    override fun draw(canvas: Canvas) {
        super.draw(canvas)
        // Hoạt ảnh nào còn chạy thì sẽ gọi invalidate() ở khung sau và huỷ lệnh ẩn này.
        removeCallbacks(hideIfIdle)
        postDelayed(hideIfIdle, 700)
    }

    override fun onDraw(canvas: Canvas) {
        getLocationOnScreen(loc)
        canvas.translate(-loc[0].toFloat(), -loc[1].toFloat())

        target?.let {
            val r = RectF(it)
            canvas.drawRoundRect(r, 10 * d, 10 * d, fill)
            canvas.drawRoundRect(r, 10 * d, 10 * d, stroke)
            label?.let { l -> drawLabel(canvas, r, if (progress > 0f) tr("Giữ để ăn…") else l) }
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
            Hero.Style.FIRE -> drawFire(canvas, from, p)
            Hero.Style.WIND -> drawWind(canvas, from, p)
            Hero.Style.EARTH -> drawEarth(canvas, from, p)
            Hero.Style.LIGHT -> drawLight(canvas, from, p)
            Hero.Style.DARK -> drawDark(canvas, from, p)
            else -> drawFlying(canvas, from, p, spin = if (flyStyle == Hero.Style.SWAT) 540f else 25f)
        }
        if (p < 1f) postInvalidateOnAnimation() else {
            flyFrom = null; flyBitmap = null
            val cb = flyDone; flyDone = null
            invalidate(); cb?.invoke()
        }
    }
}
