package com.askai.mam

import android.content.Context
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.view.View
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Linh vật Măm: thân tròn màu cam san hô, miệng hình nêm mở/khép, vẽ hoàn toàn bằng Canvas. */
class MamView(context: Context) : View(context) {

    enum class Mood { IDLE, DRAG, HUNGRY, CHOMP, CHEW, HAPPY, SAD, ANGRY, SUSPICIOUS }

    var mood: Mood = Mood.IDLE
        set(v) {
            if (field != v) {
                field = v; moodStart = SystemClock.uptimeMillis(); invalidate()
            }
        }
    /** Miệng quay sang trái (khi Măm nằm ở mép phải) hay sang phải. */
    var facingLeft = true
        set(v) { field = v; invalidate() }
    /** Biểu tượng nhỏ của tính cách (💢, 🔎, 🎓…), hiện khi Măm đang nhập vai sau khi ăn. */
    var badge: String? = null
        set(v) { field = v; invalidate() }
    /** Nhân vật để vẽ (null = theo cài đặt). Dùng cho ô xem thử. */
    var heroOverride: String? = null
        set(v) { field = v; invalidate() }
    /** Nhân vật đang thiết kế dở trong Xưởng (chưa lưu). */
    var heroDraft: Hero? = null
        set(v) { field = v; invalidate() }

    private fun currentHero(): Hero = heroDraft ?: heroOverride?.let { Hero.resolve(context, it) } ?: Store.currentHero(context)

    /** Số món đang nằm trong bụng. */
    var bellyCount = 0
        set(v) { field = v; invalidate() }

    private var moodStart = SystemClock.uptimeMillis()
    private val d = resources.displayMetrics.density

    private val body = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33000000 }
    private val eye = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#3A2A2A") }
    private val eyeLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#3A2A2A"); style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND
    }
    private val shine = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val cheek = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FFB3A1") }
    private val mouthInside = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#8C2F1F") }
    private val bellyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#2E7DF6") }
    private val badgeText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textAlign = Paint.Align.CENTER; isFakeBoldText = true
    }
    private val oval = RectF()
    private val zPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#5B3FD1"); typeface = MamTheme.font(context, 900)
        setShadowLayer(3 * resources.displayMetrics.density, 0f, 0f, Color.WHITE)
    }

    /** Nằm im lâu quá thì Măm ngủ gật. */
    private fun asleep(t: Float) = mood == Mood.IDLE && t > 45f

    // Hình riêng (ảnh thú cưng…)
    private val photo = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    /** Viền ảnh riêng theo màu nhân vật (Thuỷ Cầu xanh, Hoả Cầu đỏ…). */
    private var ringColor = Color.parseColor("#FF7A59")
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FF7A59"); style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND
    }
    private val photoMatrix = Matrix()
    private var shaderFor: android.graphics.Bitmap? = null
    private val emojiPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val steam = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#CFC8C6") }
    private val angryRed = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#B3122A") }
    private val gray = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0.15f) })
    private val prefs = context.getSharedPreferences("mam", Context.MODE_PRIVATE)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val s = (72 * d).toInt()
        setMeasuredDimension(s, s)
    }

    override fun onDraw(canvas: Canvas) {
        val now = SystemClock.uptimeMillis()
        val t = (now - moodStart) / 1000f
        val cx = width / 2f
        var cy = height / 2f
        var r = min(width, height) / 2f - 6 * d
        val hero = currentHero()
        val look = hero.look
        // Ảnh riêng: nhân vật có sẵn dùng "Hình của Măm" và bỏ trang phục; nhân vật tự tạo dùng ảnh riêng của Xưởng
        // (tuỳ chọn "dùng ảnh"), vẫn đội mũ, cầm dụng cụ.
        val slot: PhotoSlot = if (hero.isCustom) StudioPhoto else Avatar
        val avatar = if (hero.isCustom && !look.photo) null else slot.get(context)
        val usePhoto = avatar != null
        // Ảnh riêng vẫn đội trang phục của nhân vật (nón, lưới, quả cầu…), chỉ bỏ phần mặt.
        val costume = !look.isPlain
        ringColor = Color.parseColor(Hero.body(look.body).dark)
        if (costume) {
            // Chừa chỗ cho nón, búi tóc, vợt…
            r *= if (look.tallHat) 0.8f else 0.86f
            cy += if (look.tallHat) 0.2f * r else 0.1f * r
        }

        // Độ mở nửa miệng (độ) và độ "phồng" thân theo tâm trạng.
        var half: Float
        var scale = 1f
        when (mood) {
            Mood.IDLE -> half = if (asleep(t)) 3f else 14f + 12f * max(0f, sin(t * 1.6f).toFloat())
            Mood.DRAG -> half = 26f
            Mood.HUNGRY -> { half = 46f + 6f * sin(t * 14f); scale = 1.08f }
            Mood.CHOMP -> {
                // 3 cú đớp trong 0.5 giây rồi chuyển sang nhai.
                val p = min(1f, t / 0.5f)
                half = 50f * abs(cos(p * 3 * PI)).toFloat() * (1f - p * 0.6f)
                scale = 1f + 0.15f * sin(p * PI).toFloat()
                if (p >= 1f) mood = Mood.CHEW
            }
            Mood.CHEW -> { half = 4f + 10f * abs(sin(t * 9f)); scale = 1f + 0.03f * abs(sin(t * 9f)) }
            Mood.HAPPY -> half = 22f
            Mood.SAD -> half = 6f
            Mood.ANGRY -> { half = 12f + 5f * abs(sin(t * 30f)); scale = 1.04f + 0.02f * sin(t * 6f) }
            Mood.SUSPICIOUS -> half = 5f
        }
        r *= scale

        canvas.save()
        if (mood == Mood.ANGRY) canvas.translate(1.3f * d * sin(t * 47f), 0.8f * d * sin(t * 31f))
        if (mood == Mood.SUSPICIOUS) canvas.rotate(7f * sin(t * 1.6f), cx, cy + r)

        if (usePhoto) {
            if (costume) Costume.behind(canvas, look, cx, cy, r, facingLeft, mood, t, d)
            val rig = slot.rig(context)
            if (rig != null) drawRig(canvas, rig, cx, cy, r / scale, half, t)
            else drawPhoto(canvas, avatar!!, cx, cy, r / scale, half, t)
            if (costume) {
                Costume.shade = Color.parseColor(Hero.body(look.body).dark)
                Costume.front(canvas, look, cx, cy, r, facingLeft, mood, t, d, cx, cy - r * 0.45f, r * 0.13f, photo = true)
            }
            canvas.restore()
            drawExtras(canvas, t)
            return
        }

        if (costume) Costume.behind(canvas, look, cx, cy, r, facingLeft, mood, t, d)
        canvas.save()
        if (look.chubby) canvas.scale(1.13f, 0.96f, cx, cy + r)
        canvas.drawCircle(cx + 1.5f * d, cy + 2.5f * d, r, shadow)
        val angry = mood == Mood.ANGRY
        val bodyColors = Hero.body(look.body)
        val (c1, c2) = if (angry) "#FF7A6B" to "#D11F3A" else bodyColors.light to bodyColors.dark
        body.shader = RadialGradient(
            cx - r * 0.35f, cy - r * 0.4f, r * 1.6f,
            Color.parseColor(c1), Color.parseColor(c2), Shader.TileMode.CLAMP
        )
        // Thân tối (tím Hắc Tinh, xanh đêm…): mắt trắng cho nổi.
        val darkBody = !angry && (look.body == "purple" || look.body == "night")
        mouthInside.color = Color.parseColor(if (darkBody) "#0A0018" else "#8C2F1F")
        val ink = Color.parseColor(if (darkBody) "#FFFFFF" else "#3A2A2A")
        eye.color = ink; eyeLine.color = ink
        shine.color = if (darkBody) Color.parseColor(bodyColors.dark).let { blend(it, Color.WHITE, 0.25f) } else Color.WHITE
        Costume.shade = Color.parseColor(bodyColors.dark)
        oval.set(cx - r, cy - r, cx + r, cy + r)
        val mouthDir = if (facingLeft) 180f else 0f
        if (half > 1f) canvas.drawArc(oval, mouthDir - half, 2 * half, true, mouthInside)
        canvas.drawArc(oval, mouthDir + half, 360f - 2 * half, true, body)

        val side = if (facingLeft) 1f else -1f
        val ex = cx + side * r * 0.12f
        val ey = cy - r * 0.45f
        val er = r * 0.13f
        when (mood) {
            Mood.CHEW, Mood.HAPPY -> {   // mắt cười ^ ^
                eyeLine.strokeWidth = r * 0.09f
                canvas.drawArc(RectF(ex - er, ey - er * 0.6f, ex + er, ey + er * 1.2f), 200f, 140f, false, eyeLine)
            }
            Mood.SAD -> {
                eyeLine.strokeWidth = r * 0.08f
                canvas.drawLine(ex - er, ey, ex + er, ey, eyeLine)
            }
            Mood.IDLE, Mood.DRAG -> if (asleep(t) || (mood == Mood.IDLE && now % 3700 < 140)) {
                // Nhắm mắt: chớp mắt hoặc ngủ gật
                eyeLine.strokeWidth = r * 0.08f
                canvas.drawArc(RectF(ex - er, ey - er * 1.1f, ex + er, ey + er * 0.7f), 20f, 140f, false, eyeLine)
            } else openEye(canvas, look.eyes, ex, ey, er, side, 1f, t)
            Mood.ANGRY -> {   // mắt trợn + lông mày chau xuống phía trước
                canvas.drawCircle(ex, ey + er * 0.15f, er * 0.9f, eye)
                canvas.drawCircle(ex + side * er * 0.3f, ey - er * 0.2f, er * 0.3f, shine)
                eyeLine.strokeWidth = r * 0.11f
                canvas.drawLine(ex + side * er * 1.5f, ey - er * 2.1f, ex - side * er * 1.4f, ey - er * 0.95f, eyeLine)
            }
            Mood.SUSPICIOUS -> {   // nheo mắt soi: nửa dưới con ngươi + mí mắt ngang
                canvas.drawArc(RectF(ex - er, ey - er, ex + er, ey + er), 0f, 180f, true, eye)
                eyeLine.strokeWidth = r * 0.08f
                canvas.drawLine(ex - er * 1.35f, ey - er * 0.15f, ex + er * 1.35f, ey + er * 0.05f, eyeLine)
                eyeLine.strokeWidth = r * 0.07f
                canvas.drawLine(ex - er * 1.1f, ey - er * 2.0f, ex + er * 1.1f, ey - er * 2.3f, eyeLine)
            }
            else -> openEye(canvas, look.eyes, ex, ey, er, side, if (mood == Mood.HUNGRY) 1.25f else 1f, t)
        }
        canvas.drawCircle(cx + side * r * 0.42f, cy + r * 0.12f, r * 0.14f, if (angry) angryRed else cheek)
        canvas.restore()
        if (costume) Costume.front(canvas, look, cx, cy, r, facingLeft, mood, t, d, ex, ey, er)
        canvas.restore()
        drawExtras(canvas, t)
    }

    /** Mắt mở theo kiểu của nhân vật: tròn xoe, cười tít, ngôi sao, trái tim. */
    private val eyePath = android.graphics.Path()
    private fun openEye(canvas: Canvas, kind: String, ex: Float, ey: Float, er: Float, side: Float, big: Float, t: Float) {
        when (kind) {
            "smile" -> {
                eyeLine.strokeWidth = er * 0.7f
                canvas.drawArc(RectF(ex - er, ey - er * 0.6f, ex + er, ey + er * 1.2f), 200f, 140f, false, eyeLine)
            }
            "star" -> {
                val s = er * 2.1f * big * (1f + 0.08f * sin(t * 5f))
                eyePath.reset()
                for (i in 0 until 10) {
                    val a = -PI / 2 + i * PI / 5
                    val rr = if (i % 2 == 0) s else s * 0.45f
                    val px = ex + (rr * cos(a)).toFloat(); val py = ey + (rr * sin(a)).toFloat()
                    if (i == 0) eyePath.moveTo(px, py) else eyePath.lineTo(px, py)
                }
                eyePath.close()
                canvas.drawPath(eyePath, eye)
                canvas.drawCircle(ex + side * er * 0.25f, ey - er * 0.3f, er * 0.22f, shine)
            }
            "heart" -> {
                val s = er * 1.25f * big * (1f + 0.12f * abs(sin(t * 4f)))
                eyePath.reset()
                eyePath.moveTo(ex, ey + s * 0.9f)
                eyePath.cubicTo(ex - s * 1.5f, ey - s * 0.1f, ex - s * 0.7f, ey - s * 1.2f, ex, ey - s * 0.45f)
                eyePath.cubicTo(ex + s * 0.7f, ey - s * 1.2f, ex + s * 1.5f, ey - s * 0.1f, ex, ey + s * 0.9f)
                eyePath.close()
                val old = eye.color
                eye.color = Color.parseColor("#E0245E")
                canvas.drawPath(eyePath, eye)
                eye.color = old
                canvas.drawCircle(ex - er * 0.35f, ey - er * 0.35f, er * 0.22f, shine)
            }
            else -> {
                canvas.drawCircle(ex, ey, er * big, eye)
                canvas.drawCircle(ex + side * er * 0.35f, ey - er * 0.4f, er * 0.38f * big, shine)
            }
        }
    }

    private fun blend(a: Int, b: Int, f: Float) = Color.rgb(
        (Color.red(a) + (Color.red(b) - Color.red(a)) * f).toInt(),
        (Color.green(a) + (Color.green(b) - Color.green(a)) * f).toInt(),
        (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * f).toInt())

    private fun drawExtras(canvas: Canvas, t: Float) {
        if (mood == Mood.ANGRY) drawSteam(canvas, t)
        drawPersonaBadge(canvas, t)
        drawBadge(canvas)
        if (asleep(t)) drawZzz(canvas, t)
        scheduleNext()
    }

    /** Hai làn khói bốc lên đầu khi Măm nổi điên. */
    private fun drawSteam(canvas: Canvas, t: Float) {
        for (i in 0..3) {
            val p = (t * 1.4f + i / 4f) % 1f
            val x = width * (if (i % 2 == 0) 0.36f else 0.6f) + 3 * d * sin(p * 9f)
            val y = height * 0.2f - p * height * 0.22f
            steam.alpha = (200 * (1f - p)).toInt()
            canvas.drawCircle(x, y, (2.5f + 4f * p) * d, steam)
        }
    }

    /** Biểu tượng tính cách ở góc trên (không trùng chỗ số món trong bụng). */
    private fun drawPersonaBadge(canvas: Canvas, t: Float) {
        val b = badge ?: return
        if (mood != Mood.ANGRY && mood != Mood.SUSPICIOUS && mood != Mood.HAPPY) return
        val pulse = if (mood == Mood.ANGRY) 1f + 0.18f * abs(sin(t * 7f)) else 1f
        emojiPaint.textSize = 17 * d * pulse
        val x = if (facingLeft) width - 11 * d else 11 * d
        val y = 17 * d + (if (mood == Mood.SUSPICIOUS) 2 * d * sin(t * 3f) else 0f)
        canvas.drawText(b, x, y, emojiPaint)
    }

    /** Ba chữ "z" bay lên lần lượt phía sau đầu. */
    private fun drawZzz(canvas: Canvas, t: Float) {
        val baseX = if (facingLeft) width * 0.62f else width * 0.18f
        for (i in 0..2) {
            val p = ((t * 0.5f + i / 3f) % 1f)
            zPaint.textSize = (9f + 5f * p) * d
            zPaint.alpha = (255 * (1f - p) * min(1f, p * 4f)).toInt()
            canvas.drawText("z", baseX + (if (facingLeft) 1 else -1) * p * 8 * d, height * 0.42f - p * height * 0.4f, zPaint)
        }
    }

    private fun drawBadge(canvas: Canvas) {
        if (bellyCount > 0) {
            val br = 10 * d
            val bx = if (facingLeft) br + 1 * d else width - br - 1 * d
            val by = br + 1 * d
            canvas.drawCircle(bx, by, br, bellyPaint)
            badgeText.textSize = 12 * d
            canvas.drawText(bellyCount.toString(), bx, by + 4.2f * d, badgeText)
        }
    }

    private fun scheduleNext() {
        // Trạng thái nghỉ chỉ cần ~15 khung/giây để tiết kiệm pin.
        if (mood == Mood.IDLE || mood == Mood.HAPPY || mood == Mood.SAD || mood == Mood.SUSPICIOUS) postInvalidateDelayed(when {
            // Đang ngủ gật: chỉ cần vài khung/giây (đỡ tốn pin, đỡ lag).
            asleep((SystemClock.uptimeMillis() - moodStart) / 1000f) -> 250L
            currentHero().look.tool.let { it != null && it.ordinal >= Hero.Style.GRAVITY.ordinal } -> 50L
            else -> 80L
        })
        else postInvalidateOnAnimation()
    }

    /**
     * Vẽ Măm bằng đầu thú cưng đã tách nền. Kiểu "há miệng": cằm hạ xuống theo nhịp đớp của Măm gốc.
     * Kiểu "nguyên hình": không há miệng, chỉ phồng – co – lắc.
     */
    private fun drawRig(canvas: Canvas, rig: PetRig, cx: Float, cy0: Float, baseR: Float, half: Float, t: Float) {
        val jawStyle = prefs.getString(Prefs.KEY_AVATAR_STYLE, null) == Prefs.STYLE_JAW
        var cy = cy0
        var sx = 1f; var sy = 1f; var rot = 0f
        when (mood) {
            Mood.IDLE -> { val b = 1f + 0.02f * sin(t * 2.2f); sx = b; sy = b }
            Mood.DRAG -> { sx = 1.04f; sy = 1.04f }
            Mood.HUNGRY -> { val b = 1.1f + 0.03f * sin(t * 14f); sx = b; sy = b; rot = (if (jawStyle) 3f else 7f) * sin(t * 16f) }
            Mood.CHOMP -> {
                val p = min(1f, t / 0.5f)
                val q = 0.15f * sin(p * 3 * PI).toFloat() * (1f - p); sx = 1f + q; sy = 1f - q
            }
            Mood.CHEW -> { rot = 4f * sin(t * 9f) }
            Mood.HAPPY -> cy -= 2.5f * d * abs(sin(t * 3f))
            Mood.SAD -> rot = if (facingLeft) -8f else 8f
            Mood.ANGRY -> { val b = 1.05f + 0.02f * sin(t * 6f); sx = b; sy = b }
            Mood.SUSPICIOUS -> { sy = 0.97f }
        }
        // Thú cưng ngậm miệng khi nghỉ, mấp máy nhẹ thỉnh thoảng; há to khi ngửi thấy món và đớp khi ăn.
        val open = if (!jawStyle) 0f else when (mood) {
            Mood.IDLE -> if (asleep(t)) 0f else { val w = sin(t * 0.9f); if (w > 0.85f) (w - 0.85f) / 0.15f * 0.3f else 0f }
            Mood.DRAG -> 0.15f
            Mood.HUNGRY -> 0.9f + 0.1f * sin(t * 14f)
            Mood.CHOMP -> (half / 50f).coerceIn(0f, 1f)
            Mood.CHEW -> 0.28f * abs(sin(t * 9f))
            Mood.HAPPY -> 0.1f
            Mood.SAD -> 0f
            Mood.ANGRY -> 0.22f + 0.08f * abs(sin(t * 30f))   // nghiến răng
            Mood.SUSPICIOUS -> 0f
        }
        val size = baseR * 2.1f
        canvas.save()
        canvas.rotate(rot, cx, cy)
        canvas.scale(sx, sy, cx, cy)
        canvas.translate(cx - size / 2, cy - size / 2)
        rig.filter = moodFilter(t)
        rig.draw(canvas, size, open)
        canvas.restore()
    }

    /**
     * Vẽ Măm bằng ảnh riêng.
     * Kiểu "há miệng": ảnh bị khoét miệng hình nêm, đớp y như Măm gốc.
     * Kiểu "nguyên hình": giữ nguyên ảnh (không che mặt thú cưng), ăn bằng cách phồng – co – lắc.
     */
    private fun drawPhoto(canvas: Canvas, bmp: android.graphics.Bitmap, cx: Float, cy0: Float, baseR: Float, half: Float, t: Float) {
        val mouthStyle = prefs.getString(Prefs.KEY_AVATAR_STYLE, null) == Prefs.STYLE_WEDGE
        var cy = cy0
        var sx = 1f; var sy = 1f; var rot = 0f
        var ringW = 2.5f * d
        when (mood) {
            Mood.IDLE -> { val b = 1f + 0.025f * sin(t * 2.2f); sx = b; sy = b }
            Mood.DRAG -> { sx = 1.03f; sy = 1.03f }
            Mood.HUNGRY -> {
                val b = 1.1f + 0.03f * sin(t * 14f); sx = b; sy = b
                if (!mouthStyle) rot = 7f * sin(t * 16f)
                ringW = (3.5f + 1.5f * abs(sin(t * 7f))) * d
            }
            Mood.CHOMP -> {
                val p = min(1f, t / 0.5f)
                val q = 0.2f * sin(p * 3 * PI).toFloat() * (1f - p)
                sx = 1f + q; sy = 1f - q
            }
            Mood.CHEW -> {
                if (!mouthStyle) rot = 5f * sin(t * 9f)
                val q = 0.035f * abs(sin(t * 9f)); sx = 1f + q; sy = 1f - q
            }
            Mood.HAPPY -> cy -= 2.5f * d * abs(sin(t * 3f))
            Mood.SAD -> rot = if (facingLeft) -8f else 8f
            Mood.ANGRY -> { val b = 1.05f + 0.02f * sin(t * 6f); sx = b; sy = b; ringW = (3.5f + 1.5f * abs(sin(t * 7f))) * d }
            Mood.SUSPICIOUS -> sy = 0.97f
        }
        val r = baseR

        canvas.save()
        canvas.rotate(rot, cx, cy)
        canvas.scale(sx, sy, cx, cy)
        canvas.drawCircle(cx + 1.5f * d, cy + 2.5f * d, r, shadow)

        if (shaderFor !== bmp) {
            photo.shader = BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP); shaderFor = bmp
        }
        photoMatrix.setScale(2 * r / bmp.width, 2 * r / bmp.height)
        photoMatrix.postTranslate(cx - r, cy - r)
        photo.shader.setLocalMatrix(photoMatrix)
        photo.colorFilter = moodFilter(t)
        ring.strokeWidth = ringW
        ring.color = when (mood) { Mood.SAD -> Color.GRAY; Mood.ANGRY -> Color.parseColor("#E0263F"); else -> ringColor }

        oval.set(cx - r, cy - r, cx + r, cy + r)
        if (mouthStyle && half > 1f) {
            val mouthDir = if (facingLeft) 180f else 0f
            canvas.drawArc(oval, mouthDir - half, 2 * half, true, mouthInside)
            canvas.drawArc(oval, mouthDir + half, 360f - 2 * half, true, photo)
            canvas.drawArc(oval, mouthDir + half, 360f - 2 * half, true, ring)
        } else {
            canvas.drawCircle(cx, cy, r, photo)
            canvas.drawCircle(cx, cy, r, ring)
        }
        canvas.restore()
    }

    /** Xám khi buồn, đỏ bừng (nhấp nháy theo nhịp thở) khi giận. */
    private val redMatrix = ColorMatrix()
    private fun moodFilter(t: Float): android.graphics.ColorFilter? = when (mood) {
        Mood.SAD -> gray
        Mood.ANGRY -> {
            val k = 0.5f + 0.5f * abs(sin(t * 4f))
            redMatrix.set(floatArrayOf(
                1f + 0.1f * k, 0f, 0f, 0f, 40f * k,
                0f, 1f - 0.3f * k, 0f, 0f, 0f,
                0f, 0f, 1f - 0.3f * k, 0f, 0f,
                0f, 0f, 0f, 1f, 0f,
            ))
            ColorMatrixColorFilter(redMatrix)
        }
        else -> null
    }
}
