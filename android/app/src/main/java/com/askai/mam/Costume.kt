package com.askai.mam

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Trang phục của các nhân vật, vẽ chồng lên thân Măm.
 * Mỗi nhân vật là một [Hero.Look] ghép từ các món: dụng cụ gom, mũ/tóc, mặt; Xưởng nhân vật cho tự phối.
 * behind(): vẽ trước thân (vợt, quầng hố đen, bím tóc). front(): vẽ sau thân (kính, râu, lưới, tay, mũ…).
 * Toạ độ: tâm (cx, cy), bán kính r; "side" = 1 khi Măm quay mặt sang trái (lưng ở bên phải).
 */
object Costume {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val path = Path()
    private val oval = RectF()

    private fun c(s: String) = Color.parseColor(s)

    /** Vẽ phía sau thân: dụng cụ (vợt, quầng hố đen), bím tóc. */
    fun behind(cv: Canvas, look: Hero.Look, cx: Float, cy: Float, r: Float, facingLeft: Boolean, mood: MamView.Mood, t: Float, d: Float) {
        val side = if (facingLeft) 1f else -1f
        val busy = mood == MamView.Mood.CHOMP || mood == MamView.Mood.HUNGRY
        when (look.tool) {
            Hero.Style.SWAT -> racket(cv, cx, cy, r, side, mood, t)
            Hero.Style.GRAVITY -> {
                // Quầng tím sau lưng + hố đen bay vòng quanh (nửa vòng phía sau vẽ ở đây).
                fill.shader = RadialGradient(cx, cy, r * 1.25f, intArrayOf(0x667B5BE0, 0x227B5BE0, 0x00000000), floatArrayOf(0.55f, 0.8f, 1f), Shader.TileMode.CLAMP)
                cv.drawCircle(cx, cy, r * 1.25f, fill); fill.shader = null
                orb(cv, cx, cy, r, t, d, behind = true, fast = busy)
            }
            Hero.Style.FIRE -> {
                // Quầng nóng cam đỏ phập phồng sau lưng.
                val pulse = if (busy) 0.85f + 0.15f * abs(sin(t * 13f)) else 0.55f + 0.12f * sin(t * 4f)
                val a = (0x99 * pulse).toInt()
                fill.shader = RadialGradient(cx, cy, r * 1.32f, intArrayOf((a shl 24) or 0xFF7A1E, ((a / 3) shl 24) or 0xFF3A1E, 0x00000000),
                    floatArrayOf(0.55f, 0.82f, 1f), Shader.TileMode.CLAMP)
                cv.drawCircle(cx, cy, r * 1.32f, fill); fill.shader = null
            }
            Hero.Style.LIGHT -> {
                // Hào quang vàng: quầng sáng + tia sáng xoay chậm sau lưng.
                val pulse = if (busy) 0.85f + 0.15f * abs(sin(t * 9f)) else 0.6f + 0.1f * sin(t * 2.5f)
                val a = (0x99 * pulse).toInt()
                fill.shader = RadialGradient(cx, cy, r * 1.45f, intArrayOf((a shl 24) or 0xFFE680, ((a / 3) shl 24) or 0xFFD24D, 0x00000000),
                    floatArrayOf(0.5f, 0.8f, 1f), Shader.TileMode.CLAMP)
                cv.drawCircle(cx, cy, r * 1.45f, fill); fill.shader = null
                fill.color = c("#FFE27A")
                for (k in 0 until 10) {
                    val ang = t * (if (busy) 1.6f else 0.4f) + k * 0.628f
                    val ca = cos(ang); val sa = sin(ang)
                    path.reset()
                    path.moveTo(cx + ca * r * 1.05f - sa * r * 0.09f, cy + sa * r * 1.05f + ca * r * 0.09f)
                    path.lineTo(cx + ca * r * 1.42f, cy + sa * r * 1.42f)
                    path.lineTo(cx + ca * r * 1.05f + sa * r * 0.09f, cy + sa * r * 1.05f - ca * r * 0.09f)
                    path.close()
                    fill.alpha = (150 * pulse).toInt(); cv.drawPath(path, fill)
                }
                fill.alpha = 255
            }
            Hero.Style.DARK -> {
                // Quầng tím đen loang dưới chân + sau lưng.
                val pulse = if (busy) 0.85f + 0.15f * abs(sin(t * 7f)) else 0.6f + 0.12f * sin(t * 2f)
                val a = (0xAA * pulse).toInt()
                fill.shader = RadialGradient(cx, cy, r * 1.35f, intArrayOf((a shl 24) or 0x3A1660, ((a / 3) shl 24) or 0x6B2FB0, 0x00000000),
                    floatArrayOf(0.55f, 0.82f, 1f), Shader.TileMode.CLAMP)
                cv.drawCircle(cx, cy, r * 1.35f, fill); fill.shader = null
                oval.set(cx - r * 1.1f, cy + r * 0.82f, cx + r * 1.1f, cy + r * 1.12f)
                fill.color = c("#1A0E2E"); fill.alpha = (170 * pulse).toInt(); cv.drawOval(oval, fill); fill.alpha = 255
            }
            Hero.Style.EARTH -> {
                // Bụi đất mờ dưới chân.
                oval.set(cx - r * 1.05f, cy + r * 0.8f, cx + r * 1.05f, cy + r * 1.1f)
                fill.color = c("#8A5A2B"); fill.alpha = 70; cv.drawOval(oval, fill); fill.alpha = 255
            }
            Hero.Style.ZAP -> {
                // Quầng điện xanh sau lưng, chớp mạnh hơn khi đang giật.
                val pulse = if (busy) 0.75f + 0.25f * abs(sin(t * 23f)) else 0.55f + 0.15f * sin(t * 3f)
                val a = (0x88 * pulse).toInt()
                fill.shader = RadialGradient(cx, cy, r * 1.3f, intArrayOf((a shl 24) or 0xFFD84D, ((a / 3) shl 24) or 0xFFD84D, 0x00000000),
                    floatArrayOf(0.55f, 0.82f, 1f), Shader.TileMode.CLAMP)
                cv.drawCircle(cx, cy, r * 1.3f, fill); fill.shader = null
            }
            else -> {}
        }
        if (look.hat == "pigtails") {
            // Hai bím tóc hai bên đầu.
            for (sx in floatArrayOf(-1f, 1f)) {
                val bx = cx + sx * r * 1.0f; val by = cy - r * 0.3f + r * 0.05f * sin(t * 3f + sx)
                fill.color = c("#5A3A2E")
                oval.set(bx - r * 0.24f, by - r * 0.2f, bx + r * 0.24f, by + r * 0.42f)
                cv.drawOval(oval, fill)
            }
        }
    }

    /**
     * Vẽ phía trước thân: mặt (kính, râu, mắt sáng) → dụng cụ (lưới, tay ôm, hố đen) → mũ/tóc.
     * Khi [photo] = true (thân là ảnh riêng) thì bỏ phần mặt vì không biết mắt nằm đâu.
     */
    fun front(cv: Canvas, look: Hero.Look, cx: Float, cy: Float, r: Float, facingLeft: Boolean, mood: MamView.Mood, t: Float, d: Float,
              ex: Float, ey: Float, er: Float, photo: Boolean = false) {
        val side = if (facingLeft) 1f else -1f
        if (!photo) when (look.face) {
            "glasses" -> {
                line.color = c("#3A2A2A"); line.strokeWidth = r * 0.045f
                cv.drawCircle(ex, ey, er * 1.75f, line)
                cv.drawLine(ex - side * er * 1.75f, ey, ex - side * er * 3.0f, ey + er * 0.3f, line)
            }
            "sunglasses" -> {
                fill.color = c("#15151C")
                path.reset()
                path.moveTo(ex - er * 1.9f, ey - er * 1.0f); path.lineTo(ex + er * 1.9f, ey - er * 1.0f)
                path.quadTo(ex + er * 1.8f, ey + er * 1.5f, ex, ey + er * 1.2f)
                path.quadTo(ex - er * 1.8f, ey + er * 1.5f, ex - er * 1.9f, ey - er * 1.0f); path.close()
                cv.drawPath(path, fill)
                line.color = c("#15151C"); line.strokeWidth = r * 0.05f
                cv.drawLine(ex - side * er * 1.8f, ey - er * 0.8f, ex - side * er * 3.2f, ey - er * 0.4f, line)
                fill.color = 0x99FFFFFF.toInt()
                cv.drawCircle(ex + side * er * 0.7f, ey - er * 0.45f, er * 0.32f, fill)
            }
            "beard" -> {
                // Lông mày bạc rậm + râu bạc.
                line.color = Color.WHITE; line.strokeWidth = r * 0.11f
                cv.drawLine(ex - er * 1.3f, ey - er * 1.7f, ex + er * 1.3f, ey - er * 1.5f, line)
                fill.color = Color.WHITE
                val bx = cx - side * r * 0.05f; val by = cy + r * 0.62f
                for (i in -2..2) cv.drawCircle(bx + i * r * 0.17f, by + (2 - abs(i)) * r * 0.06f, r * 0.17f, fill)
                cv.drawCircle(bx, by + r * 0.24f, r * 0.15f, fill)
            }
            "glow" -> {
                // Mắt phát sáng tím + sao nhỏ lấp lánh trên thân.
                fill.shader = RadialGradient(ex, ey, er * 2.4f, intArrayOf(0xAAC9B6FF.toInt(), 0x00C9B6FF), null, Shader.TileMode.CLAMP)
                cv.drawCircle(ex, ey, er * 2.4f, fill); fill.shader = null
                fill.color = Color.WHITE
                for (i in 0..2) {
                    val tw = 0.5f + 0.5f * sin(t * 4f + i * 2.1f)
                    val sx = cx + r * (-0.45f + 0.4f * i) * -side; val sy = cy + r * (0.35f + 0.15f * (i % 2))
                    fill.alpha = (200 * tw).toInt(); cv.drawCircle(sx, sy, r * 0.045f * (0.6f + tw), fill)
                }
                fill.alpha = 255
            }
        }
        when (look.tool) {
            Hero.Style.NET -> castNet(cv, cx, cy, r, side, mood, t)
            Hero.Style.HUG -> {
                // Hai tay mũm mĩm, lúc ôm thì khép vào.
                val hug = when (mood) { MamView.Mood.HUNGRY -> 0.5f + 0.5f * abs(sin(t * 6f)); MamView.Mood.CHOMP -> 1f; else -> 0f }
                fill.color = shade
                for (sx in floatArrayOf(-1f, 1f)) {
                    val ax = cx + sx * r * (1.12f - 0.35f * hug); val ay = cy + r * (0.35f - 0.15f * hug)
                    oval.set(ax - r * 0.22f, ay - r * 0.15f, ax + r * 0.22f, ay + r * 0.15f)
                    cv.drawOval(oval, fill)
                }
            }
            Hero.Style.GRAVITY -> orb(cv, cx, cy, r, t, d, behind = false, fast = mood == MamView.Mood.CHOMP || mood == MamView.Mood.HUNGRY)
            Hero.Style.ZAP -> sparks(cv, cx, cy, r, t, mood == MamView.Mood.CHOMP || mood == MamView.Mood.HUNGRY)
            Hero.Style.WATER -> bubbles(cv, cx, cy, r, t, mood == MamView.Mood.CHOMP || mood == MamView.Mood.HUNGRY)
            Hero.Style.FIRE -> embers(cv, cx, cy, r, t, mood == MamView.Mood.CHOMP || mood == MamView.Mood.HUNGRY)
            Hero.Style.WIND -> breeze(cv, cx, cy, r, t, mood == MamView.Mood.CHOMP || mood == MamView.Mood.HUNGRY)
            Hero.Style.EARTH -> pebbles(cv, cx, cy, r, t, mood == MamView.Mood.CHOMP || mood == MamView.Mood.HUNGRY)
            Hero.Style.LIGHT -> twinkles(cv, cx, cy, r, t, mood == MamView.Mood.CHOMP || mood == MamView.Mood.HUNGRY)
            Hero.Style.DARK -> wisps(cv, cx, cy, r, t, mood == MamView.Mood.CHOMP || mood == MamView.Mood.HUNGRY)
            else -> {}
        }
        when (look.hat) {
            "bun" -> {
                // Tóc bạc búi cao + kẹp tóc.
                fill.color = c("#E4E4EA")
                oval.set(cx - r, cy - r, cx + r, cy + r)
                path.reset(); path.addArc(oval, 205f, 130f)
                line.color = c("#E4E4EA"); line.strokeWidth = r * 0.22f
                cv.drawPath(path, line)
                cv.drawCircle(cx + side * r * 0.15f, cy - r * 1.02f, r * 0.27f, fill)
                line.color = c("#B9B9C4"); line.strokeWidth = r * 0.04f
                cv.drawCircle(cx + side * r * 0.15f, cy - r * 1.02f, r * 0.27f, line)
                fill.color = c("#D6336C"); cv.drawCircle(cx + side * r * 0.36f, cy - r * 0.86f, r * 0.08f, fill)
            }
            "pigtails" -> {
                // Tóc mái nâu + nơ hồng trên hai bím tóc.
                oval.set(cx - r * 1.04f, cy - r * 1.0f, cx + r * 1.04f, cy + r * 0.9f)
                line.color = c("#5A3A2E"); line.strokeWidth = r * 0.24f
                cv.drawArc(oval, 200f, 140f, false, line)
                for (sx in floatArrayOf(-1f, 1f)) {
                    val bx = cx + sx * r * 0.98f; val by = cy - r * 0.32f + r * 0.05f * sin(t * 3f + sx)
                    fill.color = c("#FF4D7D")
                    path.reset(); path.moveTo(bx, by - r * 0.2f); path.lineTo(bx - r * 0.2f, by - r * 0.38f); path.lineTo(bx - r * 0.2f, by - r * 0.02f); path.close()
                    cv.drawPath(path, fill)
                    path.reset(); path.moveTo(bx, by - r * 0.2f); path.lineTo(bx + r * 0.2f, by - r * 0.38f); path.lineTo(bx + r * 0.2f, by - r * 0.02f); path.close()
                    cv.drawPath(path, fill)
                    cv.drawCircle(bx, by - r * 0.2f, r * 0.07f, fill)
                }
            }
            "nonla" -> {
                val brimY = cy - r * 0.58f
                path.reset()
                path.moveTo(cx - r * 1.08f, brimY); path.lineTo(cx, cy - r * 1.42f); path.lineTo(cx + r * 1.08f, brimY)
                path.quadTo(cx, brimY + r * 0.18f, cx - r * 1.08f, brimY); path.close()
                fill.shader = LinearGradient(cx - r, 0f, cx + r, 0f, c("#F6DE9A"), c("#D8B460"), Shader.TileMode.CLAMP)
                cv.drawPath(path, fill); fill.shader = null
                line.color = c("#B8913E"); line.strokeWidth = r * 0.03f
                for (k in 1..3) { val f = k / 4f; val y = cy - r * 1.42f + (brimY - (cy - r * 1.42f)) * f; cv.drawLine(cx - r * 1.08f * f, y, cx + r * 1.08f * f, y, line) }
                line.strokeWidth = r * 0.05f; cv.drawPath(path, line)
            }
            "crown" -> {
                // Vương miện vàng 3 chóp, đính đá, hơi lắc lư.
                cv.save(); cv.rotate(-side * 8f + 3f * sin(t * 2f), cx, cy - r * 0.9f)
                val by = cy - r * 0.78f; val w = r * 0.62f; val h = r * 0.5f
                path.reset()
                path.moveTo(cx - w, by); path.lineTo(cx - w, by - h * 0.85f); path.lineTo(cx - w * 0.5f, by - h * 0.4f)
                path.lineTo(cx, by - h * 1.15f); path.lineTo(cx + w * 0.5f, by - h * 0.4f); path.lineTo(cx + w, by - h * 0.85f)
                path.lineTo(cx + w, by); path.close()
                fill.shader = LinearGradient(0f, by - h, 0f, by, c("#FFE680"), c("#E3A008"), Shader.TileMode.CLAMP)
                cv.drawPath(path, fill); fill.shader = null
                line.color = c("#B7791F"); line.strokeWidth = r * 0.04f; cv.drawPath(path, line)
                fill.color = c("#E0245E"); cv.drawCircle(cx, by - h * 0.3f, r * 0.08f, fill)
                fill.color = c("#3B82F6"); cv.drawCircle(cx - w * 0.6f, by - h * 0.25f, r * 0.06f, fill); cv.drawCircle(cx + w * 0.6f, by - h * 0.25f, r * 0.06f, fill)
                fill.color = c("#FFF4B8")
                for (k in floatArrayOf(-1f, 0f, 1f)) cv.drawCircle(cx + k * w * (if (k == 0f) 0f else 1f), by - h * (if (k == 0f) 1.15f else 0.85f), r * 0.06f, fill)
                cv.restore()
            }
            "rocks" -> {
                // Ba hòn đá chồng trên đỉnh đầu, có vân và mảng sáng.
                val base = cy - r * 0.78f
                val stones = arrayOf(floatArrayOf(-0.28f, 0f, 0.3f, 0.2f), floatArrayOf(0.26f, 0.02f, 0.26f, 0.18f), floatArrayOf(-0.02f, -0.3f, 0.24f, 0.18f))
                for ((k, s) in stones.withIndex()) {
                    val sx = cx + s[0] * r; val sy = base + s[1] * r - (if (k == 2) r * 0.02f * sin(t * 6f) else 0f)
                    oval.set(sx - s[2] * r, sy - s[3] * r, sx + s[2] * r, sy + s[3] * r)
                    fill.color = if (k == 1) c("#9C8670") else c("#B39B80"); cv.drawOval(oval, fill)
                    line.color = c("#5E4A38"); line.strokeWidth = r * 0.03f; cv.drawOval(oval, line)
                    fill.color = 0x55FFFFFF; oval.set(sx - s[2] * r * 0.55f, sy - s[3] * r * 0.75f, sx + s[2] * r * 0.05f, sy - s[3] * r * 0.2f); cv.drawOval(oval, fill)
                    line.strokeWidth = r * 0.02f; cv.drawLine(sx + s[2] * r * 0.1f, sy, sx + s[2] * r * 0.45f, sy + s[3] * r * 0.4f, line)
                }
            }
            "halo" -> {
                // Vòng hào quang vàng lơ lửng trên đầu, có quầng sáng.
                val hy = cy - r * 1.18f + r * 0.05f * sin(t * 2.5f)
                oval.set(cx - r * 0.62f, hy - r * 0.17f, cx + r * 0.62f, hy + r * 0.17f)
                line.color = c("#FFE680"); line.alpha = 110; line.strokeWidth = r * 0.22f; cv.drawOval(oval, line)
                line.color = c("#F5B800"); line.alpha = 255; line.strokeWidth = r * 0.11f; cv.drawOval(oval, line)
                line.color = c("#FFF8D0"); line.strokeWidth = r * 0.04f; cv.drawOval(oval, line)
            }
            "moon" -> {
                // Trăng khuyết tím than trên đầu, viền sáng tím.
                val mx = cx - side * r * 0.1f; val my = cy - r * 1.05f + r * 0.04f * sin(t * 2f)
                fill.shader = RadialGradient(mx, my, r * 0.75f, intArrayOf(0x887B4FD0.toInt(), 0x007B4FD0), null, Shader.TileMode.CLAMP)
                cv.drawCircle(mx, my, r * 0.75f, fill); fill.shader = null
                path.reset()
                path.addCircle(mx, my, r * 0.42f, Path.Direction.CW)
                val cut = Path().apply { addCircle(mx + side * r * 0.2f, my - r * 0.12f, r * 0.36f, Path.Direction.CW) }
                path.op(cut, Path.Op.DIFFERENCE)
                fill.color = c("#2B1B4A"); cv.drawPath(path, fill)
                line.color = c("#C9A8FF"); line.alpha = 230; line.strokeWidth = r * 0.035f; cv.drawPath(path, line); line.alpha = 255
                fill.color = c("#E6D6FF")
                for (k in 0..1) { val tw = 0.5f + 0.5f * sin(t * 3f + k * 2f); fill.alpha = (220 * tw).toInt()
                    cv.drawCircle(mx + side * r * (0.35f + 0.2f * k), my - r * (0.35f - 0.3f * k), r * 0.04f * (0.6f + tw), fill) }
                fill.alpha = 255
            }
            "leaf" -> {
                // Mầm hai lá non trên đỉnh đầu, rung rinh trong gió.
                val bx = cx; val by = cy - r * 0.9f
                line.color = c("#3E7D3A"); line.strokeWidth = r * 0.06f
                cv.drawLine(bx, by + r * 0.12f, bx, by - r * 0.22f, line)
                for (sgn in floatArrayOf(-1f, 1f)) {
                    cv.save(); cv.rotate(sgn * (35f + 10f * sin(t * 5f + sgn)), bx, by - r * 0.2f)
                    val lx = bx + sgn * r * 0.28f; val ly = by - r * 0.2f
                    path.reset()
                    path.moveTo(bx, ly)
                    path.quadTo(lx, ly - r * 0.25f, bx + sgn * r * 0.56f, ly)
                    path.quadTo(lx, ly + r * 0.2f, bx, ly)
                    path.close()
                    fill.color = c("#6CC36A"); cv.drawPath(path, fill)
                    line.color = c("#3E7D3A"); line.strokeWidth = r * 0.025f
                    cv.drawLine(bx, ly, bx + sgn * r * 0.5f, ly, line)
                    cv.restore()
                }
            }
            "flame" -> {
                // Tóc lửa: 3 lưỡi lửa cháy phừng phừng trên đỉnh đầu (đỏ → cam → vàng).
                val base = cy - r * 0.7f
                for ((k, off) in floatArrayOf(-0.42f, 0f, 0.42f).withIndex()) {
                    val fl = 0.8f + 0.2f * sin(t * (11f + k * 2f) + k)
                    val h = r * (if (k == 1) 0.95f else 0.68f) * fl
                    val x = cx + off * r; val sw = r * 0.1f * sin(t * 7f + k * 1.3f) - side * r * 0.06f
                    for ((col, sc) in listOf(c("#E8381A") to 1f, c("#FF8A1E") to 0.72f, c("#FFE27A") to 0.42f)) {
                        val w = r * 0.24f * sc; val hh = h * (0.45f + 0.55f * sc)
                        path.reset()
                        path.moveTo(x - w, base)
                        path.cubicTo(x - w, base - hh * 0.45f, x + sw - w * 0.3f, base - hh * 0.7f, x + sw, base - hh)
                        path.cubicTo(x + sw + w * 0.3f, base - hh * 0.7f, x + w, base - hh * 0.45f, x + w, base)
                        path.close()
                        fill.color = col; cv.drawPath(path, fill)
                    }
                }
            }
            "droplet" -> {
                // Giọt nước to trên đỉnh đầu, đung đưa nhẹ, có vệt sáng.
                cv.save(); cv.rotate(-side * 6f + 5f * sin(t * 2.4f), cx, cy - r * 0.8f)
                val top = cy - r * 1.55f; val bot = cy - r * 0.62f; val w = r * 0.42f
                path.reset()
                path.moveTo(cx, top)
                path.cubicTo(cx + w * 0.35f, top + (bot - top) * 0.35f, cx + w, bot - w * 0.9f, cx + w, bot - w * 0.55f)
                path.arcTo(RectF(cx - w, bot - w * 1.1f, cx + w, bot + w * 0.15f), 0f, 180f)
                path.cubicTo(cx - w, bot - w * 0.9f, cx - w * 0.35f, top + (bot - top) * 0.35f, cx, top)
                path.close()
                fill.shader = LinearGradient(0f, top, 0f, bot, c("#9BF0FF"), c("#1A9BD0"), Shader.TileMode.CLAMP)
                cv.drawPath(path, fill); fill.shader = null
                line.color = c("#0E6E99"); line.strokeWidth = r * 0.035f; cv.drawPath(path, line)
                fill.color = Color.WHITE; fill.alpha = 210
                oval.set(cx - w * 0.55f, bot - w * 0.95f, cx - w * 0.2f, bot - w * 0.35f); cv.drawOval(oval, fill)
                fill.alpha = 255
                cv.restore()
            }
            "cloud" -> {
                // Đám mây giông nhỏ lơ lửng trên đầu, thỉnh thoảng nhá một tia sét.
                val bob = r * 0.05f * sin(t * 2.2f)
                val cyc = cy - r * 1.12f + bob
                fill.color = c("#5B6B86")
                for ((dx, dy, rr) in listOf(Triple(-0.42f, 0.06f, 0.26f), Triple(0f, -0.08f, 0.36f), Triple(0.42f, 0.05f, 0.27f), Triple(-0.2f, 0.12f, 0.24f), Triple(0.2f, 0.12f, 0.24f)))
                    cv.drawCircle(cx + dx * r, cyc + dy * r, rr * r, fill)
                fill.color = c("#8494B0")
                cv.drawCircle(cx - r * 0.1f, cyc - r * 0.16f, r * 0.2f, fill)
                cv.drawCircle(cx + r * 0.28f, cyc - r * 0.02f, r * 0.14f, fill)
                // Tia sét nhá lên mỗi ~1.6 giây (và liên tục khi đang giật).
                val flash = (t % 1.6f) < 0.18f || mood == MamView.Mood.HUNGRY
                if (flash) {
                    fill.color = c("#FFE14D")
                    path.reset()
                    val bx = cx + r * 0.1f; val by = cyc + r * 0.3f
                    path.moveTo(bx, by); path.lineTo(bx - r * 0.14f, by + r * 0.2f); path.lineTo(bx - r * 0.02f, by + r * 0.2f)
                    path.lineTo(bx - r * 0.12f, by + r * 0.42f); path.lineTo(bx + r * 0.12f, by + r * 0.14f); path.lineTo(bx, by + r * 0.14f)
                    path.lineTo(bx + r * 0.08f, by); path.close()
                    cv.drawPath(path, fill)
                }
            }
            "wizard" -> {
                // Mũ phù thuỷ tím, chóp gập, sao vàng.
                val brimY = cy - r * 0.62f
                val tipX = cx - side * r * 0.55f + r * 0.06f * sin(t * 2.5f); val tipY = cy - r * 1.55f
                path.reset()
                path.moveTo(cx - r * 0.62f, brimY)
                path.quadTo(cx - r * 0.35f, cy - r * 1.25f, tipX, tipY)
                path.quadTo(cx + r * 0.3f, cy - r * 1.2f, cx + r * 0.62f, brimY)
                path.close()
                fill.shader = LinearGradient(cx - r, 0f, cx + r, 0f, c("#7B4FD1"), c("#4C2A85"), Shader.TileMode.CLAMP)
                cv.drawPath(path, fill); fill.shader = null
                fill.color = c("#4C2A85")
                oval.set(cx - r * 1.05f, brimY - r * 0.16f, cx + r * 1.05f, brimY + r * 0.14f)
                cv.drawOval(oval, fill)
                line.color = c("#F5C542"); line.strokeWidth = r * 0.07f
                cv.drawLine(cx - r * 0.58f, brimY - r * 0.06f, cx + r * 0.58f, brimY - r * 0.06f, line)
                fill.color = c("#FFD84D"); star(cv, cx + r * 0.05f, cy - r * 0.98f, r * 0.13f, t)
            }
        }
    }

    /** Lôi Cầu: vài tia điện nhỏ lách tách quanh thân (nhiều và nhanh hơn khi đang giật). */
    private fun sparks(cv: Canvas, cx: Float, cy: Float, r: Float, t: Float, busy: Boolean) {
        val n = if (busy) 5 else 3
        val frame = (t * (if (busy) 18f else 7f)).toInt()
        for (k in 0 until n) {
            val rnd = java.util.Random((frame * 31 + k * 977).toLong())
            if (!busy && rnd.nextFloat() < 0.45f) continue
            val a = rnd.nextFloat() * 2 * Math.PI.toFloat()
            val r0 = r * 0.98f; val r1 = r * (1.22f + 0.15f * rnd.nextFloat())
            path.reset()
            path.moveTo(cx + r0 * cos(a), cy + r0 * sin(a))
            for (s in 1..3) {
                val rr = r0 + (r1 - r0) * s / 3f
                val aa = a + (rnd.nextFloat() - 0.5f) * 0.35f
                path.lineTo(cx + rr * cos(aa), cy + rr * sin(aa))
            }
            line.color = c("#FFB300"); line.strokeWidth = r * 0.09f; line.alpha = 170; cv.drawPath(path, line)
            line.color = if ((frame + k) % 2 == 0) c("#FFFFFF") else c("#FFE14D"); line.strokeWidth = r * 0.04f; line.alpha = 255; cv.drawPath(path, line)
        }
        line.alpha = 255
    }

    /** Thổ Cầu: sỏi đá bay vòng quanh thân (nhanh hơn khi đang đập). */
    private fun pebbles(cv: Canvas, cx: Float, cy: Float, r: Float, t: Float, busy: Boolean) {
        val sp = if (busy) 5f else 1.6f
        for (k in 0 until 4) {
            val a = t * sp + k * 1.57f
            val px = cx + r * 1.18f * cos(a); val py = cy + r * 0.38f * sin(a) + r * 0.15f
            if (sin(a) < -0.2f) continue // nửa vòng sau bị thân che
            val s = r * (0.09f + 0.03f * (k % 2))
            cv.save(); cv.rotate(a * 90f, px, py)
            oval.set(px - s, py - s * 0.75f, px + s, py + s * 0.75f)
            fill.color = if (k % 2 == 0) c("#A08268") else c("#8A6E55"); cv.drawOval(oval, fill)
            line.color = c("#4E3B2B"); line.strokeWidth = r * 0.02f; cv.drawOval(oval, line)
            cv.restore()
        }
    }

    /** Quang Cầu: sao lấp lánh quanh thân. */
    private fun twinkles(cv: Canvas, cx: Float, cy: Float, r: Float, t: Float, busy: Boolean) {
        val n = if (busy) 7 else 4
        for (k in 0 until n) {
            val ph = (t * (if (busy) 1.6f else 0.6f) * (0.7f + 0.1f * k) + k * 0.31f) % 1f
            val tw = sin(ph * Math.PI.toFloat())
            val ang = k * 2.4f + 0.3f
            val sx = cx + r * 1.15f * cos(ang); val sy = cy + r * 1.0f * sin(ang)
            val s = r * 0.13f * tw
            fill.color = c("#FFF3B0"); fill.alpha = (255 * tw).toInt()
            path.reset()
            path.moveTo(sx, sy - s); path.quadTo(sx, sy, sx + s, sy); path.quadTo(sx, sy, sx, sy + s)
            path.quadTo(sx, sy, sx - s, sy); path.quadTo(sx, sy, sx, sy - s); path.close()
            cv.drawPath(path, fill)
        }
        fill.alpha = 255
    }

    /** Ám Cầu: làn khói tím đen bốc lên quanh thân. */
    private fun wisps(cv: Canvas, cx: Float, cy: Float, r: Float, t: Float, busy: Boolean) {
        val n = if (busy) 8 else 5
        for (k in 0 until n) {
            val ph = (t * (if (busy) 1.4f else 0.5f) * (0.7f + 0.1f * k) + k * 0.27f) % 1f
            val side = if (k % 2 == 0) -1f else 1f
            val wx = cx + side * r * (0.75f + 0.25f * ((k * 3) % 4) / 3f) + r * 0.15f * sin(ph * 7f + k)
            val wy = cy + r * 0.85f - ph * r * 1.9f
            val wr = r * (0.07f + 0.05f * ph)
            fill.color = if (k % 3 == 0) c("#7B4FD0") else c("#2A1745"); fill.alpha = (190 * (1f - ph)).toInt()
            cv.drawCircle(wx, wy, wr, fill)
        }
        fill.alpha = 255
    }

    /** Phong Cầu: vệt gió cong lượn quanh thân và một chiếc lá bay vòng. */
    private fun breeze(cv: Canvas, cx: Float, cy: Float, r: Float, t: Float, busy: Boolean) {
        val sp = if (busy) 7f else 2.5f
        line.color = Color.WHITE
        for (k in 0 until 3) {
            val a0 = t * sp + k * 2.1f
            oval.set(cx - r * (1.18f + 0.06f * k), cy - r * (0.5f + 0.12f * k), cx + r * (1.18f + 0.06f * k), cy + r * (0.5f + 0.12f * k))
            line.alpha = 200; line.strokeWidth = r * 0.05f
            cv.drawArc(oval, (a0 * 57.3f) % 360f, 70f, false, line)
            line.color = c("#7FBFB3"); line.alpha = 160; line.strokeWidth = r * 0.025f
            cv.drawArc(oval, (a0 * 57.3f + 180f) % 360f, 50f, false, line)
            line.color = Color.WHITE
        }
        line.alpha = 255
        val a = t * sp * 0.8f
        val lx = cx + r * 1.15f * cos(a); val ly = cy + r * 0.45f * sin(a)
        cv.save(); cv.rotate(a * 120f, lx, ly)
        path.reset()
        val s = r * 0.14f
        path.moveTo(lx - s, ly); path.quadTo(lx, ly - s * 0.8f, lx + s, ly); path.quadTo(lx, ly + s * 0.8f, lx - s, ly); path.close()
        fill.color = c("#6CC36A"); cv.drawPath(path, fill)
        cv.restore()
    }

    /** Hoả Cầu: đốm lửa nhỏ bay lên quanh thân. */
    private fun embers(cv: Canvas, cx: Float, cy: Float, r: Float, t: Float, busy: Boolean) {
        val n = if (busy) 8 else 5
        for (k in 0 until n) {
            val sp = if (busy) 1.8f else 0.8f
            val ph = (t * sp * (0.6f + 0.11f * k) + k * 0.29f) % 1f
            val side = if (k % 2 == 0) -1f else 1f
            val bx = cx + side * r * (0.7f + 0.3f * ((k * 7) % 5) / 4f) + r * 0.12f * sin(ph * 9f + k)
            val by = cy + r * 0.5f - ph * r * 2.1f
            val br = r * (0.035f + 0.02f * (k % 3)) * (1f - 0.6f * ph)
            fill.color = if (k % 3 == 0) c("#FFE27A") else c("#FF7A1E"); fill.alpha = (255 * (1f - ph)).toInt()
            cv.drawCircle(bx, by, br, fill)
        }
        fill.alpha = 255
    }

    /** Thuỷ Cầu: bong bóng nước nổi lên quanh thân (nhiều và nhanh hơn khi đang cuốn). */
    private fun bubbles(cv: Canvas, cx: Float, cy: Float, r: Float, t: Float, busy: Boolean) {
        val n = if (busy) 7 else 4
        for (k in 0 until n) {
            val sp = if (busy) 1.6f else 0.6f
            val ph = (t * sp * (0.7f + 0.13f * k) + k * 0.37f) % 1f
            val side = if (k % 2 == 0) -1f else 1f
            val bx = cx + side * r * (0.95f + 0.12f * sin(t * 3f + k)) + r * 0.08f * sin(ph * 12f)
            val by = cy + r * 0.8f - ph * r * 1.9f
            val br = r * (0.05f + 0.035f * (k % 3)) * (0.6f + 0.6f * ph)
            line.color = c("#3FB6E0"); line.alpha = (230 * (1f - ph)).toInt(); line.strokeWidth = r * 0.025f
            cv.drawCircle(bx, by, br, line)
            fill.color = Color.WHITE; fill.alpha = (200 * (1f - ph)).toInt()
            cv.drawCircle(bx - br * 0.35f, by - br * 0.35f, br * 0.28f, fill)
        }
        line.alpha = 255; fill.alpha = 255
    }

    /** Màu tay (tay ôm) theo màu thân, đặt trước khi gọi front(). */
    var shade: Int = Color.parseColor("#F2678F")

    private fun star(cv: Canvas, x: Float, y: Float, s: Float, t: Float) {
        val k = 1f + 0.15f * sin(t * 4f)
        path.reset()
        for (i in 0 until 10) {
            val a = -Math.PI / 2 + i * Math.PI / 5
            val rr = if (i % 2 == 0) s * k else s * k * 0.45f
            val px = x + (rr * cos(a)).toFloat(); val py = y + (rr * sin(a)).toFloat()
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close(); cv.drawPath(path, fill)
    }

    /** Vợt cầu lông giơ sau lưng; lúc đớp thì vụt xuống. */
    private fun racket(cv: Canvas, cx: Float, cy: Float, r: Float, side: Float, mood: MamView.Mood, t: Float) {
        val swing = if (mood == MamView.Mood.CHOMP) -70f * sin((t / 0.5f).coerceAtMost(1f) * Math.PI.toFloat())
                    else if (mood == MamView.Mood.HUNGRY) -12f * abs(sin(t * 10f)) else 0f
        cv.save()
        cv.rotate(side * (25f + swing), cx + side * r * 0.55f, cy + r * 0.45f)
        line.color = c("#7A4A2B"); line.strokeWidth = r * 0.12f
        cv.drawLine(cx + side * r * 0.55f, cy + r * 0.45f, cx + side * r * 0.55f, cy - r * 0.55f, line)
        val hx = cx + side * r * 0.55f; val hy = cy - r * 0.95f
        oval.set(hx - r * 0.32f, hy - r * 0.42f, hx + r * 0.32f, hy + r * 0.42f)
        fill.color = 0x55FFFFFF; cv.drawOval(oval, fill)
        cv.save(); cv.clipPath(path.apply { reset(); addOval(oval, Path.Direction.CW) })
        line.color = c("#9AA0A8"); line.strokeWidth = r * 0.025f
        var k = -0.4f
        while (k <= 0.4f) { cv.drawLine(hx + k * r, hy - r * 0.5f, hx + k * r, hy + r * 0.5f, line); cv.drawLine(hx - r * 0.4f, hy + k * r, hx + r * 0.4f, hy + k * r, line); k += 0.1f }
        cv.restore()
        line.color = c("#D6336C"); line.strokeWidth = r * 0.07f
        cv.drawOval(oval, line)
        cv.restore()
    }

    /** Chài lưới vắt trên vai phía lưng: mắt lưới thoi + chì dưới mép. */
    private fun castNet(cv: Canvas, cx: Float, cy: Float, r: Float, side: Float, mood: MamView.Mood, t: Float) {
        val sway = 0.05f * r * sin(t * 2.2f) + if (mood == MamView.Mood.HUNGRY || mood == MamView.Mood.CHOMP) 0.12f * r * sin(t * 14f) else 0f
        path.reset()
        path.moveTo(cx + side * r * 0.25f, cy - r * 0.6f)
        path.lineTo(cx + side * r * 0.55f, cy - r * 0.62f)
        path.lineTo(cx + side * (r * 1.2f + sway), cy + r * 0.85f)
        path.quadTo(cx + side * r * 0.75f, cy + r * 1.0f, cx + side * (r * 0.32f + sway), cy + r * 0.82f)
        path.close()
        fill.color = 0x553E6B8A; cv.drawPath(path, fill)
        cv.save(); cv.clipPath(path)
        line.color = c("#2F5674"); line.strokeWidth = r * 0.04f
        var k = -1.5f
        while (k <= 1.5f) {
            cv.drawLine(cx + k * r, cy - r, cx + k * r + r * 2f, cy + r, line)
            cv.drawLine(cx + k * r, cy - r, cx + k * r - r * 2f, cy + r, line)
            k += 0.2f
        }
        cv.restore()
        line.strokeWidth = r * 0.06f; cv.drawPath(path, line)
        fill.color = c("#8C939C")
        for (i in 0..4) {
            val f = i / 4f
            cv.drawCircle(cx + side * (r * 0.32f + (r * 0.88f) * f + sway), cy + r * (0.86f + 0.1f * sin(f * 3.14f)), r * 0.06f, fill)
        }
    }

    /** Hố đen nhỏ có vành sáng, bay vòng elip quanh Hắc Tinh. */
    private fun orb(cv: Canvas, cx: Float, cy: Float, r: Float, t: Float, d: Float, behind: Boolean, fast: Boolean) {
        val a = t * (if (fast) 9f else 2.2f)
        val isBehind = sin(a) < 0
        if (isBehind != behind) return
        val ox = cx + r * 1.0f * cos(a); val oy = cy - r * 0.15f + r * 0.32f * sin(a)
        val s = r * (0.17f + 0.04f * sin(a))
        fill.shader = RadialGradient(ox, oy, s * 2.2f, intArrayOf(0xFFE2D4FF.toInt(), 0xAA9B6BFF.toInt(), 0x009B6BFF), floatArrayOf(0.35f, 0.55f, 1f), Shader.TileMode.CLAMP)
        cv.drawCircle(ox, oy, s * 2.2f, fill); fill.shader = null
        fill.color = Color.BLACK; cv.drawCircle(ox, oy, s, fill)
        line.color = c("#E2D4FF"); line.strokeWidth = s * 0.25f
        oval.set(ox - s * 1.7f, oy - s * 0.45f, ox + s * 1.7f, oy + s * 0.45f)
        cv.drawArc(oval, 0f, 180f, false, line)
    }
}
