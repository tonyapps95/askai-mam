package com.askai.mam

import android.graphics.Bitmap
import android.graphics.Rect
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Tìm "món" dưới một điểm trên ảnh chụp màn hình, không cần Trợ năng:
 * 1. Khối cùng màu bao quanh điểm (bong bóng chat, thẻ, nút) → lấy cả khối.
 * 2. Thứ nổi lên trên nền (ảnh, sticker) → lấy cả mảng liền.
 * 3. Chữ trên nền trơn → gom các chữ gần nhau thành đoạn.
 * Ảnh được thu nhỏ 4 lần để chạy nhanh (vài chục ms).
 */
class RegionFinder(frame: Bitmap, private val density: Float, exclude: List<Rect> = emptyList()) {

    private val s = 4
    private val gw = max(1, frame.width / s)
    private val gh = max(1, frame.height / s)
    private val n = gw * gh
    private val fw = frame.width
    private val fh = frame.height
    private val cr = IntArray(n)
    private val cg = IntArray(n)
    private val cb = IntArray(n)
    /** Ô bị Măm che: không biết màu thật. */
    private val ex = BooleanArray(n)

    init {
        val small = Bitmap.createScaledBitmap(frame, gw, gh, true)
        val px = IntArray(n)
        small.getPixels(px, 0, gw, 0, 0, gw, gh)
        if (small !== frame) small.recycle()
        for (i in 0 until n) {
            val p = px[i]
            cr[i] = (p shr 16) and 0xFF; cg[i] = (p shr 8) and 0xFF; cb[i] = p and 0xFF
        }
        for (r in exclude) {
            for (y in max(0, r.top / s) until min(gh, r.bottom / s + 1))
                for (x in max(0, r.left / s) until min(gw, r.right / s + 1)) ex[y * gw + x] = true
        }
    }

    private val th = 20
    private var barrier = BooleanArray(0)
    private fun cells(dp: Float) = max(1, (dp * density / s).roundToInt())
    private fun dist(i: Int, c: IntArray) = abs(cr[i] - c[0]) + abs(cg[i] - c[1]) + abs(cb[i] - c[2])

    private class Comp(val x0: Int, val y0: Int, val x1: Int, val y1: Int, val count: Int, val seen: BooleanArray) {
        val w get() = x1 - x0
        val h get() = y1 - y0
        val area get() = w * h
    }

    /** Màu phổ biến nhất trong danh sách ô (gộp màu gần nhau) và tỉ lệ của nó. */
    private fun mode(idx: IntArray, len: Int): Pair<IntArray, Float> {
        val counts = IntArray(4096)
        var best = 0
        for (k in 0 until len) {
            val i = idx[k]; if (ex[i]) continue
            val key = (cr[i] shr 4 shl 8) or (cg[i] shr 4 shl 4) or (cb[i] shr 4)
            counts[key]++
            if (counts[key] > counts[best]) best = key
        }
        var sr = 0L; var sg = 0L; var sb = 0L; var c = 0
        var valid = 0
        for (k in 0 until len) {
            val i = idx[k]; if (ex[i]) continue
            valid++
            val key = (cr[i] shr 4 shl 8) or (cg[i] shr 4 shl 4) or (cb[i] shr 4)
            if (key == best) { sr += cr[i]; sg += cg[i]; sb += cb[i]; c++ }
        }
        if (c == 0) return intArrayOf(255, 255, 255) to 0f
        return intArrayOf((sr / c).toInt(), (sg / c).toInt(), (sb / c).toInt()) to c.toFloat() / max(1, valid)
    }

    private fun flood(seedX: Int, seedY: Int, ok: (Int) -> Boolean): Comp {
        val seen = BooleanArray(n)
        val q = IntArray(n)
        var head = 0; var tail = 0
        val s0 = seedY * gw + seedX
        seen[s0] = true; q[tail++] = s0
        var x0 = seedX; var x1 = seedX; var y0 = seedY; var y1 = seedY
        while (head < tail) {
            val i = q[head++]
            val x = i % gw; val y = i / gw
            if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y
            if (x > 0) { val j = i - 1; if (!seen[j] && ok(j)) { seen[j] = true; q[tail++] = j } }
            if (x < gw - 1) { val j = i + 1; if (!seen[j] && ok(j)) { seen[j] = true; q[tail++] = j } }
            if (y > 0) { val j = i - gw; if (!seen[j] && ok(j)) { seen[j] = true; q[tail++] = j } }
            if (y < gh - 1) { val j = i + gw; if (!seen[j] && ok(j)) { seen[j] = true; q[tail++] = j } }
        }
        return Comp(x0, y0, x1 + 1, y1 + 1, tail, seen)
    }

    private fun dilate(m: BooleanArray, rx: Int, r: Int = rx): BooleanArray {
        val h = BooleanArray(n)
        for (y in 0 until gh) {
            var last = -10_000
            // quét trái → phải rồi phải → trái
            for (x in 0 until gw) { if (m[y * gw + x]) last = x; if (x - last <= rx) h[y * gw + x] = true }
            last = 10_000
            for (x in gw - 1 downTo 0) { if (m[y * gw + x]) last = x; if (last - x <= rx) h[y * gw + x] = true }
        }
        val out = BooleanArray(n)
        for (x in 0 until gw) {
            var last = -10_000
            for (y in 0 until gh) { if (h[y * gw + x]) last = y; if (y - last <= r) out[y * gw + x] = true }
            last = 10_000
            for (y in gh - 1 downTo 0) { if (h[y * gw + x]) last = y; if (last - y <= r) out[y * gw + x] = true }
        }
        return out
    }

    private fun nearest(m: BooleanArray, cx: Int, cy: Int, r: Int): Pair<Int, Int>? {
        var best: Pair<Int, Int>? = null; var bd = Int.MAX_VALUE
        for (dy in -r..r) for (dx in -r..r) {
            val x = cx + dx; val y = cy + dy
            if (x < 0 || y < 0 || x >= gw || y >= gh || !m[y * gw + x]) continue
            val d = dx * dx + dy * dy
            if (d < bd) { bd = d; best = x to y }
        }
        return best
    }

    /** Vành ngoài khung (cách 2 ô) phần lớn cùng một màu: khung nằm gọn trên một nền. */
    private fun borderUniform(c: Comp): Boolean {
        val idx = IntArray(2 * (c.w + 4) + 2 * (c.h + 4)); var k = 0
        for (x in c.x0 - 2 until c.x1 + 2) for (y in intArrayOf(c.y0 - 2, c.y1 + 1))
            if (x in 0 until gw && y in 0 until gh && k < idx.size) idx[k++] = y * gw + x
        for (y in c.y0 - 2 until c.y1 + 2) for (x in intArrayOf(c.x0 - 2, c.x1 + 1))
            if (x in 0 until gw && y in 0 until gh && k < idx.size) idx[k++] = y * gw + x
        if (k < 8) return true
        return mode(idx, k).second > 0.55f
    }

    /** Xoá đường kẻ mảnh dài (phân cách dòng, viền thẻ) để chúng không nối mọi thứ thành một khối. */
    private fun stripLines(fg: BooleanArray) {
        val src = fg.copyOf()
        val len = cells(40f)
        fun emptyRow(y: Int, x0: Int, x1: Int): Boolean {
            if (y < 0 || y >= gh) return true
            var c = 0; for (x in x0 until x1) if (src[y * gw + x]) c++
            return c < (x1 - x0) * 0.1f
        }
        fun emptyCol(x: Int, y0: Int, y1: Int): Boolean {
            if (x < 0 || x >= gw) return true
            var c = 0; for (y in y0 until y1) if (src[y * gw + x]) c++
            return c < (y1 - y0) * 0.1f
        }
        for (y in 0 until gh) {
            var x = 0
            while (x < gw) {
                if (!src[y * gw + x]) { x++; continue }
                val x0 = x
                while (x < gw && src[y * gw + x]) x++
                if (x - x0 >= len) {
                    val up = emptyRow(y - 1, x0, x); val dn = emptyRow(y + 1, x0, x)
                    if ((up && dn) || (up && emptyRow(y + 2, x0, x)) || (dn && emptyRow(y - 2, x0, x)))
                        for (k in x0 until x) fg[y * gw + k] = false
                }
            }
        }
        for (x in 0 until gw) {
            var y = 0
            while (y < gh) {
                if (!src[y * gw + x]) { y++; continue }
                val y0 = y
                while (y < gh && src[y * gw + x]) y++
                if (y - y0 >= len && emptyCol(x - 1, y0, y) && emptyCol(x + 1, y0, y))
                    for (k in y0 until y) fg[k * gw + x] = false
            }
        }
    }

    /** Ô "nổi" so với nền (nền = màu phổ biến của dải ngang quanh điểm), đã bỏ đường kẻ và dải phân cách. */
    private fun foreground(cx: Int, cy: Int, bgOverride: IntArray?): BooleanArray {
        val band = cells(30f)
        val bIdx = IntArray(((2 * band) / 2 + 1) * (gw / 2 + 1)); var k = 0
        var yy = max(0, cy - band)
        while (yy < min(gh, cy + band)) { var xx = 0; while (xx < gw) { if (k < bIdx.size) bIdx[k++] = yy * gw + xx; xx += 2 }; yy += 2 }
        val bg = bgOverride ?: mode(bIdx, k).first
        val fg = BooleanArray(n) { !ex[it] && dist(it, bg) > th }
        // Dải ngang chạy hết bề ngang (phân cách giữa 2 bài đăng) = ranh giới, không gom qua.
        barrier = BooleanArray(gh) { y ->
            var c = 0; for (x in 0 until gw) if (fg[y * gw + x]) c++
            if (c <= 0.9f * gw) false else {
                val idx = IntArray(c); var k2 = 0
                for (x in 0 until gw) if (fg[y * gw + x]) idx[k2++] = y * gw + x
                mode(idx, k2).second > 0.8f
            }
        }
        stripLines(fg)
        for (y in 0 until gh) if (barrier[y]) for (x in 0 until gw) fg[y * gw + x] = false
        return fg
    }

    /** Bé Mũm ôm cả cụm: gom rộng mọi thứ liền nhau quanh điểm (cả bài viết, cả chuỗi tin nhắn). */
    private fun findWide(cx: Int, cy: Int): Target? {
        val fg = foreground(cx, cy, null)
        val b = cluster(fg, cx, cy, cells(6f), cells(16f)) ?: return null
        val a = b.width() * b.height()
        if (a > 0.85f * n || b.width() < cells(40f) || b.height() < cells(24f)) return null
        return target(b.left, b.top, b.right, b.bottom, tr("Ôm cả cụm"))
    }

    fun find(x: Int, y: Int, wide: Boolean = false): Target? {
        val cx = (x / s).coerceIn(0, gw - 1); val cy = (y / s).coerceIn(0, gh - 1)
        if (wide) findWide(cx, cy)?.let { return it }
        val total = n
        val minW = 32 * density / s; val minH = 20 * density / s
        val ok = { c: Comp -> c.w >= minW && c.h >= minH && c.area <= 0.3f * total }

        // 1. Khối cùng màu quanh điểm.
        val win = IntArray(49); var k = 0
        for (dy in -3..3) for (dx in -3..3) {
            val xx = cx + dx; val yy = cy + dy
            if (xx in 0 until gw && yy in 0 until gh) win[k++] = yy * gw + xx
        }
        val c0 = mode(win, k).first
        val same = { i: Int -> ex[i] || dist(i, c0) <= th }
        var best: Comp? = null
        val cover = BooleanArray(n)
        for (dy in -4..4) for (dx in -4..4) {
            val xx = cx + dx; val yy = cy + dy
            if (xx !in 0 until gw || yy !in 0 until gh) continue
            val i = yy * gw + xx
            if (cover[i] || ex[i] || !same(i)) continue
            val c = flood(xx, yy, same)
            for (j in 0 until n) if (c.seen[j]) cover[j] = true
            if (best == null || c.count > best.count) best = c
        }
        var big = false
        best?.let { b ->
            if (ok(b) && b.count.toFloat() / b.area > 0.45f && borderUniform(b)) return target(b.x0, b.y0, b.x1, b.y1)
            big = b.area > 0.3f * total
        }

        // 2. Thứ nổi trên nền (nền = màu phổ biến của dải ngang quanh điểm).
        val fg = foreground(cx, cy, if (big) c0 else null)
        if (fg[cy * gw + cx]) {
            val c = flood(cx, cy) { fg[it] }
            // Một chữ/một từ cũng là "mảng liền" – chỉ nhận khi đủ to hoặc nhiều màu (ảnh, sticker, avatar).
            if (ok(c) && ((c.w >= cells(40f) && c.h >= cells(40f)) || colorBins(c.x0, c.y0, c.x1, c.y1) > 24))
                return target(c.x0, c.y0, c.x1, c.y1)
        }

        // 3. Chữ trên nền trơn (bài đăng Facebook, bài báo…): gom chữ thành đoạn.
        //    Đoạn rộng gần hết màn hình = thân bài viết → gom tiếp các đoạn trên/dưới thành cả bài.
        //    Không gom được (quá to/lộn xộn) thì lùi về từng dòng.
        val maxArea = 0.85f * total
        for ((rx, ry) in listOf(3.5f to 3.5f, 1.5f to 1.5f)) {
            var b = cluster(fg, cx, cy, cells(rx), cells(ry)) ?: return null
            val texty = fill(fg, b) < 0.43f
            var label: String? = if (texty) tr("Chữ") else null
            if (rx > 2f && texty && b.width() >= 0.6f * gw) {
                cluster(fg, cx, cy, cells(6f), cells(16f))?.let { post ->
                    if (post.width() * post.height() <= maxArea) {
                        if (post.height() > b.height()) label = tr("Cả bài")
                        b = post
                    }
                }
            }
            // Chữ trên nền trơn: nhận khung to (cả bài). Khối lộn xộn (nhiều bong bóng, hình): chỉ nhận khung vừa phải.
            if (b.width() * b.height() <= (if (texty) maxArea else 0.2f * total)) return target(b.left, b.top, b.right, b.bottom, label)
        }
        // Không tách được: lấy một vùng vuông quanh điểm.
        val half = (150 * density).toInt()
        return Target(Rect(x - half, y - half, x + half, y + half).apply { intersect(0, 0, fw, fh) }, null, true, tr("Vùng này"))
    }

    /** Khung bao các ô chữ thuộc cùng cụm (sau khi nở rx×ry ô) với điểm (cx, cy). */
    private fun cluster(fg: BooleanArray, cx: Int, cy: Int, rx: Int, ry: Int): Rect? {
        val dl = dilate(fg, rx, ry)
        for (y in 0 until minOf(gh, barrier.size)) if (barrier[y]) for (x in 0 until gw) dl[y * gw + x] = false
        val p = if (dl[cy * gw + cx]) cx to cy else nearest(dl, cx, cy, cells(10f)) ?: return null
        val c = flood(p.first, p.second) { dl[it] }
        var x0 = gw; var y0 = gh; var x1 = -1; var y1 = -1
        for (i in 0 until n) if (c.seen[i] && fg[i]) {
            val x = i % gw; val y = i / gw
            if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y
        }
        return if (x1 < 0) null else Rect(x0, y0, x1 + 1, y1 + 1)
    }

    /** Tỉ lệ ô "nổi" trong khung: chữ trên nền trơn ~0.3–0.45, bong bóng/khối màu thì cao hơn nhiều. */
    private fun fill(fg: BooleanArray, r: Rect): Float {
        var c = 0
        for (y in r.top until r.bottom) for (x in r.left until r.right) if (fg[y * gw + x]) c++
        return c.toFloat() / max(1, r.width() * r.height())
    }

    private fun colorBins(x0: Int, y0: Int, x1: Int, y1: Int): Int {
        val bins = HashSet<Int>()
        var y = y0
        while (y < y1) { var x = x0; while (x < x1) { val i = y * gw + x; bins += (cr[i] shr 4 shl 8) or (cg[i] shr 4 shl 4) or (cb[i] shr 4); x += 2 }; y += 2 }
        return bins.size
    }

    private fun target(x0: Int, y0: Int, x1: Int, y1: Int, label: String? = null): Target {
        val pad = (2 * density).toInt()
        val r = Rect(x0 * s - pad, y0 * s - pad, x1 * s + pad, y1 * s + pad).apply { intersect(0, 0, fw, fh) }
        // Nhiều màu → hình; ít màu → chữ.
        return Target(r, null, true, label ?: if (colorBins(x0, y0, x1, y1) > 48) tr("Hình") else tr("Chữ"))
    }
}
