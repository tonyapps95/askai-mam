package com.askai.gridchecker

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Điểm / véc-tơ trong không gian ARCore: mét, trục y hướng lên trời. */
data class V3(val x: Float, val y: Float, val z: Float) {
    operator fun plus(o: V3) = V3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: V3) = V3(x - o.x, y - o.y, z - o.z)
    operator fun times(k: Float) = V3(x * k, y * k, z * k)
    fun dot(o: V3) = x * o.x + y * o.y + z * o.z
    val len get() = sqrt(dot(this))
    fun unit() = this * (1f / len)
}

/** Tia nhìn từ camera, [dir] dài 1. */
class Ray(val from: V3, val dir: V3) {
    /** Giao với mặt phẳng; null nếu ở sau lưng, quá xa hoặc nhìn quá xiên (sai số lớn). */
    fun hit(point: V3, normal: V3, maxDist: Float = 15f, minSin: Float = 0.08f): V3? {
        val d = dir.dot(normal)
        if (abs(d) < minSin) return null
        val t = (point - from).dot(normal) / d
        return if (t in 0.05f..maxDist) from + dir * t else null
    }
    fun floor(y: Float) = hit(V3(0f, y, 0f), UP)
}

val UP = V3(0f, 1f, 0f)

/** Mặt tường thẳng đứng dựng trên hai chân tường a, b (hai điểm trên sàn). */
class WallFrame(val a: V3, b: V3) {
    private val flat = V3(b.x - a.x, 0f, b.z - a.z)
    val width = flat.len
    private val u = flat.unit()
    private val normal = V3(-u.z, 0f, u.x)

    fun at(x: Float, y: Float) = a + u * x + UP * y
    fun local(p: V3) = (p - a).let { it.dot(u) to it.y }
    /** Cách mặt tường dưới 15 cm. */
    fun near(p: V3) = abs((p - a).dot(normal)) < 0.15f
    /** Điểm p nằm khuất sau bức tường khi nhìn từ [eye]. */
    fun hides(p: V3, eye: V3) = (p - a).dot(normal) * (eye - a).dot(normal) < 0
    /** Điểm đang ngắm trên tường: (cách a bao nhiêu, cao bao nhiêu). */
    fun aim(ray: Ray): Pair<Float, Float>? = ray.hit(a, normal)?.let(::local)
}

/**
 * Tư thế máy khi chỉ có cảm biến xoay (không ARCore): người đứng yên một chỗ và xoay người.
 * Gốc toạ độ ở ngay trục người, ngang tầm máy; sàn ở y = -độ cao máy.
 */
class TurnPose(private val right: V3, private val up: V3, private val back: V3) {
    /** Máy cầm trước mặt nên khi xoay người nó chạy theo một vòng tròn nhỏ. */
    val eye: V3
    val ray: Ray

    init {
        val fwd = back * -1f
        // Hướng mặt người, kể cả khi máy đang chúi xuống hoặc ngửa lên.
        val h = V3(fwd.x - up.x * fwd.y, 0f, fwd.z - up.z * fwd.y)
        eye = if (h.len > 0.05f) h.unit() * ARM else V3(0f, 0f, 0f)
        ray = Ray(eye, fwd.unit())
    }

    /** Projection × view, [fx] [fy] = tiêu cự chia nửa bề ngang / nửa bề dọc màn hình. */
    fun viewProjection(fx: Float, fy: Float): FloatArray {
        val n = 0.05f; val f = 50f; val a = (f + n) / (n - f); val b = 2 * f * n / (n - f)
        fun row(v: V3, k: Float) = floatArrayOf(v.x * k, v.y * k, v.z * k, -v.dot(eye) * k)
        val rows = listOf(row(right, fx), row(up, fy), row(back, a).also { it[3] += b }, row(back, -1f))
        return FloatArray(16) { rows[it % 4][it / 4] }
    }

    companion object {
        const val ARM = 0.35f

        /** [r]: ma trận 3×3 của SensorManager (máy → thế giới, z hướng lên trời), đổi sang trục y hướng lên. */
        fun from(r: FloatArray): TurnPose {
            fun axis(k: Int) = V3(r[k], r[6 + k], -r[3 + k]).unit()
            return TurnPose(axis(0), axis(1), axis(2))
        }

        /** Tiêu cự theo điểm ảnh khi hình 4:3 phủ kín màn hình (cắt phần thừa). Kích thước cảm biến tính bằng mm. */
        fun focalPx(focal: Float, sensorA: Float, sensorB: Float, w: Float, h: Float): Float {
            val long = min(max(sensorA, sensorB), min(sensorA, sensorB) * 4 / 3)
            val shownLong = max(max(w, h), min(w, h) * 4 / 3)
            return focal / long * shownLong
        }
    }
}

enum class Step { FLOOR, CORNER_A, CORNER_B, HEIGHT, DONE, OPEN_A, OPEN_B }

/**
 * Trình tự đo tường: chân tường trái → chân tường phải → mép trên → (tuỳ chọn) cửa.
 * Chỉ cần ARCore thấy sàn. Tường trơn một màu vẫn đo được vì mặt tường suy ra từ hai chân tường.
 */
class WallFlow {
    var step = Step.FLOOR
    var a: V3? = null
    var b: V3? = null
    var height = 0f
    val openings = ArrayList<Opening>()
    /** Góc đầu của ô cửa đang đo. */
    var corner: Pair<Float, Float>? = null

    val frame: WallFrame? get() { val p = a; val q = b; return if (p != null && q != null) WallFrame(p, q) else null }

    /** Điểm đang ngắm hợp lệ cho bước hiện tại, null = chưa bấm được. */
    fun target(ray: Ray, floorY: Float?): V3? = when (step) {
        Step.FLOOR, Step.DONE -> null
        Step.CORNER_A -> floorY?.let { ray.floor(it) }
        Step.CORNER_B -> a?.let { p -> ray.floor(p.y)?.takeIf { (it - p).len >= 0.2f } }
        Step.HEIGHT -> heightAt(ray)?.let { h -> val f = frame!!; f.at(f.aim(ray)!!.first, h) }
        Step.OPEN_A, Step.OPEN_B -> onWall(ray)?.let { (x, y) -> frame!!.at(x, y) }
    }

    fun heightAt(ray: Ray): Float? = frame?.aim(ray)?.second?.takeIf { it >= 0.2f }

    /** Điểm trên tường, kẹp trong khung tường; sát sàn / sát mép (6 cm) thì hít vào mép. */
    fun onWall(ray: Ray): Pair<Float, Float>? {
        val f = frame ?: return null
        val (x, y) = f.aim(ray) ?: return null
        if (x < -0.5f || x > f.width + 0.5f || y < -0.5f || y > height + 0.5f) return null
        return snap(x, f.width) to snap(y, height)
    }

    private fun snap(v: Float, m: Float) = if (v < 0.06f) 0f else if (v > m - 0.06f) m else v

    /** Chốt chiều cao hoặc góc cửa. Hai chân tường do nơi gọi gán (cần neo của ARCore). */
    fun mark(ray: Ray): Boolean {
        when (step) {
            Step.HEIGHT -> { height = heightAt(ray) ?: return false; step = Step.DONE }
            Step.OPEN_A -> { corner = onWall(ray) ?: return false; step = Step.OPEN_B }
            Step.OPEN_B -> {
                val o = rect(corner!!, onWall(ray) ?: return false)
                if (o.w < 0.1 || o.h < 0.1) return false
                openings += o; corner = null; step = Step.DONE
            }
            else -> return false
        }
        return true
    }

    fun reset() { step = Step.FLOOR; a = null; b = null; height = 0f; openings.clear(); corner = null }

    fun undo() {
        when (step) {
            Step.FLOOR, Step.CORNER_A -> {}
            Step.CORNER_B -> { a = null; step = Step.CORNER_A }
            Step.HEIGHT -> { b = null; step = Step.CORNER_B }
            Step.DONE -> if (openings.isNotEmpty()) openings.removeAt(openings.size - 1) else { height = 0f; step = Step.HEIGHT }
            Step.OPEN_A -> step = Step.DONE
            Step.OPEN_B -> { corner = null; step = Step.OPEN_A }
        }
    }

    companion object {
        fun rect(p: Pair<Float, Float>, q: Pair<Float, Float>) = Opening(
            min(p.first, q.first).toDouble(), min(p.second, q.second).toDouble(),
            abs(p.first - q.first).toDouble(), abs(p.second - q.second).toDouble())
    }
}

/** Chiếu điểm 3D lên màn hình. [vp] = projection × view, xếp theo cột như OpenGL. */
class Projector(private val vp: FloatArray, private val w: Float, private val h: Float) {
    private fun clip(p: V3) = FloatArray(4) { vp[it] * p.x + vp[4 + it] * p.y + vp[8 + it] * p.z + vp[12 + it] }
    private fun screen(c: FloatArray) = floatArrayOf((c[0] / c[3] + 1) / 2 * w, (1 - c[1] / c[3]) / 2 * h)

    fun point(p: V3): FloatArray? = clip(p).let { if (it[3] < NEAR) null else screen(it) }

    /** Đoạn thẳng [x1,y1,x2,y2], phần sau lưng camera bị cắt bỏ. */
    fun line(p: V3, q: V3): FloatArray? {
        var a = clip(p); var b = clip(q)
        if (max(a[3], b[3]) < NEAR) return null
        fun cut(o: FloatArray, i: FloatArray): FloatArray {
            val t = (NEAR - o[3]) / (i[3] - o[3])
            return FloatArray(4) { o[it] + (i[it] - o[it]) * t }
        }
        if (a[3] < NEAR) a = cut(a, b) else if (b[3] < NEAR) b = cut(b, a)
        return screen(a) + screen(b)
    }

    private companion object { const val NEAR = 0.05f }
}
