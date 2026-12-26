package com.askai.gridchecker

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** Những gì cần vẽ đè lên camera ở một khung hình. Tạo ở luồng GL, vẽ ở luồng giao diện, không sửa sau khi tạo. */
class Scene(
    val lines: List<Line> = emptyList(),
    val fills: List<Fill> = emptyList(),
    val dots: List<FloatArray> = emptyList(),
    val labels: List<Label> = emptyList(),
    val aimed: Boolean = false,
) {
    enum class Paint { CELL, CUT, HOLE }
    class Line(val p: FloatArray, val live: Boolean)
    /** [text] chỉ được vẽ khi vừa trong ô. [alpha] từ 0 đến 1. */
    class Fill(val pts: List<FloatArray>, val paint: Paint, val text: String = "", val alpha: Float = 1f)
    class Label(val x: Float, val y: Float, val text: String)
}

/** Kích thước một ô lưới, mét. */
data class CellSize(val w: Double, val h: Double) {
    /** Ô nhỏ trên mặt lớn thì gộp 2×2, 4×4… để không rối và không chậm máy. */
    fun fit(width: Double, height: Double): CellSize {
        var c = this
        while (ceil(width / c.w) * ceil(height / c.h) > MAX_CELLS) c = CellSize(c.w * 2, c.h * 2)
        return c
    }

    companion object {
        const val MAX_CELLS = 300
        /** Ô = đúng cỡ miếng dán đang chọn. Với cuộn thì chia theo khổ, cao 1 m. */
        fun of(m: Material) = if (m.kind == Kind.TILE) CellSize(m.w / 100, m.h / 100) else CellSize(m.w / 100, 1.0)
    }
}

/** Một mặt phẳng ARCore thấy trong phòng, [poly] là viền lồi theo toạ độ (dọc u, dọc v) tính từ [origin]. */
class Surface(val name: String, val wall: Boolean, val origin: V3, val u: V3, val v: V3, val poly: List<Pair<Float, Float>>) {
    val u0 = poly.minOf { it.first }; val u1 = poly.maxOf { it.first }
    val v0 = poly.minOf { it.second }; val v1 = poly.maxOf { it.second }
    val w get() = (u1 - u0).toDouble()
    val h get() = (v1 - v0).toDouble()
    val normal = V3(u.y * v.z - u.z * v.y, u.z * v.x - u.x * v.z, u.x * v.y - u.y * v.x)

    fun at(x: Float, y: Float) = origin + u * x + v * y
    fun local(p: V3) = (p - origin).let { it.dot(u) to it.dot(v) }

    fun contains(x: Float, y: Float): Boolean {
        var pos = false; var neg = false
        for (i in poly.indices) {
            val (ax, ay) = poly[i]; val (bx, by) = poly[(i + 1) % poly.size]
            val c = (bx - ax) * (y - ay) - (by - ay) * (x - ax)
            if (c > 0) pos = true else if (c < 0) neg = true
            if (pos && neg) return false
        }
        return true
    }

    /** Khoảng cách tới điểm đang ngắm trên mặt này, null nếu không ngắm vào. */
    fun aimed(ray: Ray): Float? {
        val p = ray.hit(origin, normal) ?: return null
        val (x, y) = local(p)
        return if (contains(x, y)) (p - ray.from).len else null
    }

    /** Các ô (cột, hàng) có tâm nằm trong vùng đã quét. Lưới neo vào [origin] nên ô không trôi khi vùng quét lan ra. */
    fun cells(c: CellSize): List<Pair<Int, Int>> {
        val out = ArrayList<Pair<Int, Int>>()
        for (j in floor(v0 / c.h).toInt()..floor(v1 / c.h).toInt()) for (i in floor(u0 / c.w).toInt()..floor(u1 / c.w).toInt())
            if (contains(((i + 0.5) * c.w).toFloat(), ((j + 0.5) * c.h).toFloat())) out += i to j
        return out
    }
}

/** Gom hình vẽ cho một khung hình. Không phụ thuộc Android / ARCore. */
class SceneBuilder(private val pr: Projector, private val width: Float, private val height: Float) {
    /** Ô nào có tâm không qua được điều kiện này thì không vẽ. */
    var keep: (V3) -> Boolean = { true }
    private val lines = ArrayList<Scene.Line>()
    private val fills = ArrayList<Scene.Fill>()
    private val dots = ArrayList<FloatArray>()
    private val labels = ArrayList<Scene.Label>()

    fun line(p: V3, q: V3, live: Boolean, label: String? = null) {
        val l = pr.line(p, q) ?: return
        lines += Scene.Line(l, live)
        if (label != null) labels += Scene.Label((l[0] + l[2]) / 2, onScreen((l[1] + l[3]) / 2), label)
    }

    fun dot(p: V3) { pr.point(p)?.let { dots += it } }

    private fun visible(pts: List<FloatArray>) =
        pts.any { it[0] > 0 } && pts.any { it[0] < width } && pts.any { it[1] > 0 } && pts.any { it[1] < height }

    private fun quad(at: (Float, Float) -> V3, x0: Double, y0: Double, x1: Double, y1: Double, paint: Scene.Paint, text: String, alpha: Float = 1f) {
        val pts = listOf(x0 to y0, x1 to y0, x1 to y1, x0 to y1).map { (x, y) -> pr.point(at(x.toFloat(), y.toFloat())) ?: return }
        if (visible(pts)) fills += Scene.Fill(pts, paint, text, alpha)
    }

    /** Ô cam nổi dần lên trên mặt vừa quét. [age] trả về tuổi của ô, tính bằng giây. */
    fun surface(s: Surface, size: CellSize, strong: Boolean, summary: Boolean = true, age: (Pair<Int, Int>) -> Float) {
        val c = size.fit(s.w, s.h)
        val cells = s.cells(c).filter { (i, j) -> keep(s.at(((i + 0.5) * c.w).toFloat(), ((j + 0.5) * c.h).toFloat())) }
        if (cells.isEmpty()) return
        val text = cm(c.w, c.h)
        for (k in cells) {
            val t = (age(k) / 0.3f).coerceIn(0f, 1f)
            val gap = 0.01 + 0.2 * min(c.w, c.h) * (1 - t)
            val x = k.first * c.w; val y = k.second * c.h
            quad(s::at, x + gap, y + gap, x + c.w - gap, y + c.h - gap, Scene.Paint.CELL, text, t * if (strong) 1f else 0.65f)
        }
        if (summary) pill(s.at((s.u0 + s.u1) / 2, s.v1),
            "${s.name} ${Fmt.num(s.w)} × ${Fmt.m(s.h)}\n${Fmt.num(s.w * Fmt.YARDS_PER_METER)} × ${Fmt.yd(s.h)} · ${cells.size} ô")
    }

    /** Tường đã chốt khung: lưới xếp đúng như cách tính số lượng, ô cắt ở mép ghi kích thước thật. */
    fun wall(f: WallFrame, wall: Wall, m: Material, summary: Boolean) {
        val size = (if (m.kind == Kind.TILE) CellSize.of(m) else CellSize(m.w / 100, max(wall.h, 0.1))).fit(wall.w, wall.h)
        val g = Calc.grid(wall, size.w, size.h)
        for (r in 0 until g.rows) for (c in 0 until g.cols) {
            if (g[c, r] == Calc.Cell.SKIP) continue
            val x0 = c * g.pw; val y0 = r * g.ph; val x1 = min(x0 + g.pw, wall.w); val y1 = min(y0 + g.ph, wall.h)
            val gap = min(0.01, min(x1 - x0, y1 - y0) / 4)
            quad(f::at, x0 + gap, y0 + gap, x1 - gap, y1 - gap, if (g[c, r] == Calc.Cell.CUT) Scene.Paint.CUT else Scene.Paint.CELL, cm(x1 - x0, y1 - y0))
        }
        for (o in wall.openings) quad(f::at, o.x, o.y, o.x + o.w, o.y + o.h, Scene.Paint.HOLE, "Cửa ${cm(o.w, o.h)}")
        if (summary) pill(f.at(f.width / 2, wall.h.toFloat()),
            "${wall.name}: ${Fmt.num(wall.w)} × ${Fmt.m(wall.h)}\n${Fmt.num(wall.w * Fmt.YARDS_PER_METER)} × ${Fmt.yd(wall.h)} · ${Calc.result(listOf(wall), m).base} ${m.unit}")
    }

    /** Bức tường đang kẻ dở. */
    fun flow(flow: WallFlow, ray: Ray, target: V3?, m: Material) {
        val a = flow.a; val f = flow.frame
        if (a != null && f == null) {
            dot(a)
            if (target != null) line(a, target, true, Fmt.both((target - a).len.toDouble()))
        }
        if (f != null) {
            val live = flow.step == Step.HEIGHT
            val h = if (live) flow.heightAt(ray) ?: 0f else flow.height
            val pending = flow.corner?.let { c -> if (target == null) null else flow.onWall(ray)?.let { WallFlow.rect(c, it) } }
            if (h > 0f) {
                wall(f, Wall("", f.width.toDouble(), h.toDouble(), flow.openings + listOfNotNull(pending)), m, false)
                line(f.at(f.width, 0f), f.at(f.width, h), live); line(f.at(f.width, h), f.at(0f, h), live)
                line(f.at(0f, h), f.at(0f, 0f), live, Fmt.both(h.toDouble()))
            }
            line(f.at(0f, 0f), f.at(f.width, 0f), false, Fmt.both(f.width.toDouble()))
        }
    }

    private fun onScreen(y: Float) = y.coerceIn(height * 0.24f, height * 0.82f)

    /** Nhãn tóm tắt, đẩy vào phần màn hình không bị bảng chữ và nút che. */
    private fun pill(p: V3, text: String) {
        val s = pr.point(p) ?: return
        if (s[0] < -width * 0.3f || s[0] > width * 1.3f) return
        labels += Scene.Label(s[0], onScreen(s[1]), text)
    }

    fun build(aimed: Boolean) = Scene(lines, fills, dots, labels, aimed)

    private fun cm(w: Double, h: Double) = "${Fmt.num(w * 100, 0)}×${Fmt.num(h * 100, 0)}"
}
