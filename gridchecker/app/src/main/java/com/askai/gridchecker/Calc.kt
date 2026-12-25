package com.askai.gridchecker

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** Tính số miếng / cuộn cần mua. Không phụ thuộc Android nên thử được trên máy tính. */
object Calc {
    /** Lệch dưới 1 mm coi như vừa khít. */
    private const val EPS = 0.001
    /** Mỗi dải giấy cắt dư để xén trên và dưới. */
    const val TRIM = 0.10

    enum class Cell { FULL, CUT, SKIP }

    class Grid(val cols: Int, val rows: Int, val pw: Double, val ph: Double, private val cells: Array<Cell>) {
        operator fun get(c: Int, r: Int) = cells[r * cols + c]
    }

    data class Result(
        /** Số tối thiểu để phủ kín, chưa kể dự phòng. */
        val base: Int,
        /** Số nên mua. */
        val buy: Int,
        val area: Double,
        val cost: Long,
        /** Tường cao hơn chiều dài cuộn nên phải nối dải. */
        val joined: Boolean = false,
    )

    fun result(walls: List<Wall>, m: Material): Result {
        var joined = false
        val base = if (m.kind == Kind.TILE) walls.sumOf { tiles(it, m.w / 100, m.h / 100) }
        else rolls(walls, m.w / 100, m.h / 100).also { joined = it.second }.first
        val buy = base + ceil(base * m.spare / 100.0 - 1e-9).toInt()
        return Result(base, buy, walls.sumOf { it.net }, buy * m.price, joined)
    }

    private fun steps(len: Double, piece: Double) = max(1, ceil((len - EPS) / piece).toInt())

    /** Xếp miếng từ góc dưới bên trái. Ô nằm trọn trong cửa thì khỏi dán. */
    fun grid(wall: Wall, pw: Double, ph: Double): Grid {
        val cols = steps(wall.w, pw)
        val rows = steps(wall.h, ph)
        return Grid(cols, rows, pw, ph, Array(cols * rows) { i ->
            val x0 = (i % cols) * pw; val y0 = (i / cols) * ph
            val x1 = min(x0 + pw, wall.w); val y1 = min(y0 + ph, wall.h)
            when {
                wall.openings.any { x0 >= it.x - EPS && x1 <= it.x + it.w + EPS && y0 >= it.y - EPS && y1 <= it.y + it.h + EPS } -> Cell.SKIP
                x1 - x0 < pw - EPS || y1 - y0 < ph - EPS -> Cell.CUT
                else -> Cell.FULL
            }
        })
    }

    /**
     * Số miếng đủ để phủ kín tường. Miếng thiếu ở mép phải / mép trên được cắt từ miếng nguyên,
     * một miếng cắt được nhiều mảnh thì dùng hết các mảnh đó. Luôn đủ dán, khác với cách chia diện tích.
     */
    fun tiles(wall: Wall, pw: Double, ph: Double): Int {
        val g = grid(wall, pw, ph)
        val rw = wall.w - (g.cols - 1) * pw
        val rh = wall.h - (g.rows - 1) * ph
        val cutW = rw < pw - EPS
        val cutH = rh < ph - EPS
        var full = 0; var right = 0; var top = 0; var corner = 0
        for (r in 0 until g.rows) for (c in 0 until g.cols) {
            if (g[c, r] == Cell.SKIP) continue
            val cw = cutW && c == g.cols - 1
            val ch = cutH && r == g.rows - 1
            when { cw && ch -> corner++; cw -> right++; ch -> top++; else -> full++ }
        }
        fun need(n: Int, piece: Double, part: Double): Int {
            if (n == 0) return 0
            val each = max(1, floor(piece / part + 1e-6).toInt())
            return (n + each - 1) / each
        }
        return full + corner + need(right, pw, rw) + need(top, ph, rh)
    }

    /** Cắt giấy thành dải dọc rồi xếp các dải vào ít cuộn nhất. Trả về (số cuộn, có phải nối dải không). */
    fun rolls(walls: List<Wall>, rollW: Double, rollL: Double): Pair<Int, Boolean> {
        val strips = ArrayList<Double>()
        var joined = false
        for (wall in walls) for (i in 0 until steps(wall.w, rollW)) {
            val x0 = i * rollW; val x1 = min(x0 + rollW, wall.w)
            // Chỉ bỏ phần cửa khi cửa phủ hết bề ngang của dải.
            val gaps = wall.openings.filter { it.x <= x0 + EPS && it.x + it.w >= x1 - EPS }.sortedBy { it.y }
            var y = 0.0
            fun add(to: Double) {
                var len = to - y
                if (len <= EPS) return
                len += TRIM
                while (len > rollL + EPS) { joined = true; strips += rollL; len -= rollL }
                if (len > EPS) strips += len
            }
            for (o in gaps) { add(o.y); y = max(y, o.y + o.h) }
            add(wall.h)
        }
        val left = ArrayList<Double>()
        for (s in strips.sortedDescending()) {
            val k = left.indexOfFirst { it >= s - EPS }
            if (k >= 0) left[k] -= s else left += rollL - s
        }
        return left.size to joined
    }

    /** Diện tích hợp của các ô cửa, phần tràn ra ngoài tường không tính. */
    fun unionArea(openings: List<Opening>, w: Double, h: Double): Double {
        fun cut(v: Double, m: Double) = v.coerceIn(0.0, m)
        val xs = openings.flatMap { listOf(cut(it.x, w), cut(it.x + it.w, w)) }.distinct().sorted()
        var sum = 0.0
        for ((a, b) in xs.zipWithNext()) {
            val mid = (a + b) / 2
            var y = 0.0
            for (o in openings.filter { it.x <= mid && it.x + it.w >= mid }.sortedBy { it.y }) {
                val y0 = max(y, cut(o.y, h)); val y1 = cut(o.y + o.h, h)
                if (y1 > y0) { sum += (b - a) * (y1 - y0); y = y1 }
            }
        }
        return sum
    }
}
