package com.askai.mam

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/**
 * Tìm thú cưng trong ảnh và tách nền, chạy ngay trên máy bằng mô hình DeepLab v3 (257×257, 21 lớp Pascal VOC).
 * Bước 1: tìm con vật (mèo, chó…) trong cả tấm ảnh và đoán vị trí cái đầu.
 * Bước 2: chạy lại trên vùng đầu đã cắt để lấy đường viền nét hơn.
 */
class PetCutout(context: Context) : AutoCloseable {

    /** Vị trí đầu đoán được, theo toạ độ ảnh gốc. */
    data class Head(val cx: Float, val cy: Float, val size: Float, val cls: Int)

    private val interpreter: Interpreter
    private val input = ByteBuffer.allocateDirect(4 * N * N * 3).order(ByteOrder.nativeOrder())
    private val output = ByteBuffer.allocateDirect(4 * N * N * C).order(ByteOrder.nativeOrder())
    private val px = IntArray(N * N)

    init {
        val fd = context.assets.openFd("deeplab.tflite")
        val model = FileInputStream(fd.fileDescriptor).channel.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength)
        interpreter = Interpreter(model, Interpreter.Options().setNumThreads(4))
    }

    override fun close() = interpreter.close()

    /** Chạy mô hình trên ảnh vuông 257×257, trả về điểm số [y][x][lớp] dạng mảng phẳng. */
    private fun run(square: Bitmap): FloatArray {
        square.getPixels(px, 0, N, 0, 0, N, N)
        input.rewind()
        for (p in px) {
            input.putFloat(((p shr 16) and 0xFF) / 127.5f - 1f)
            input.putFloat(((p shr 8) and 0xFF) / 127.5f - 1f)
            input.putFloat((p and 0xFF) / 127.5f - 1f)
        }
        output.rewind()
        interpreter.run(input, output)
        output.rewind()
        val out = FloatArray(N * N * C)
        output.asFloatBuffer().get(out)
        return out
    }

    private fun argmax(out: FloatArray): IntArray = IntArray(N * N) { i ->
        var best = 0; var bv = out[i * C]
        for (c in 1 until C) { val v = out[i * C + c]; if (v > bv) { bv = v; best = c } }
        best
    }

    /** Tìm con vật (ưu tiên mèo, chó) và đoán khung đầu của nó. null nếu không thấy. */
    fun findHead(photo: Bitmap): Head? {
        // Đặt ảnh vào khung vuông có viền đen (không bóp méo ảnh dài như ảnh chụp điện thoại).
        val s = max(photo.width, photo.height).toFloat()
        val k = N / s
        val ox = (s - photo.width) / 2; val oy = (s - photo.height) / 2
        val sq = Bitmap.createBitmap(N, N, Bitmap.Config.ARGB_8888)
        Canvas(sq).apply {
            drawColor(Color.BLACK)
            drawBitmap(photo, null, RectF(ox * k, oy * k, (ox + photo.width) * k, (oy + photo.height) * k), Paint(Paint.FILTER_BITMAP_FLAG))
        }
        val cls = argmax(run(sq))
        val counts = IntArray(C); for (c in cls) counts[c]++
        val target = ANIMALS.maxByOrNull { counts[it] }?.takeIf { counts[it] >= 40 }
            ?: PERSON.takeIf { counts[it] >= 40 } ?: return null

        val mask = largestComponent(BooleanArray(N * N) { cls[it] == target })
        var top = N; var minX = N; var maxX = -1
        for (y in 0 until N) for (x in 0 until N) if (mask[y * N + x]) {
            if (y < top) top = y; if (x < minX) minX = x; if (x > maxX) maxX = x
        }
        if (maxX < 0) return null
        val bw = maxX - minX + 1
        // Đầu nằm ở phần trên cùng của con vật: đo bề ngang ở dải ngay dưới đỉnh.
        val widths = ArrayList<Int>(); val mids = ArrayList<Float>()
        for (y in (top + 0.15f * bw).toInt() until min(N, (top + 0.45f * bw).toInt())) {
            var a = -1; var b = -1
            for (x in 0 until N) if (mask[y * N + x]) { if (a < 0) a = x; b = x }
            if (a >= 0) { widths += b - a + 1; mids += (a + b) / 2f }
        }
        if (widths.isEmpty()) return null
        val wid = widths.sorted()[widths.size / 2].toFloat()
        val cx = mids.sorted()[mids.size / 2]
        val d = 1.12f * wid
        val cy = top + 0.40f * d
        return Head(cx / k - ox, cy / k - oy, d / k, target)
    }

    /**
     * Tách nền cho ảnh đầu đã cắt (vuông). Trả về ảnh trong suốt ngoài con vật, hoặc null nếu không thấy.
     * cls: lớp đã tìm ở bước 1 (nếu có), ngược lại lấy lớp chiếm nhiều nhất ở giữa ảnh.
     */
    fun cutout(crop: Bitmap, preferCls: Int?): Bitmap? {
        val sq = Bitmap.createScaledBitmap(crop, N, N, true)
        val out = run(sq)
        val cls = argmax(out)
        val target = preferCls?.takeIf { c -> cls.count { it == c } > N * N / 20 } ?: run {
            val counts = IntArray(C)
            for (y in N / 4 until N * 3 / 4) for (x in N / 4 until N * 3 / 4) counts[cls[y * N + x]]++
            counts[0] = 0
            (1 until C).maxByOrNull { counts[it] }?.takeIf { counts[it] > N * N / 40 }
        } ?: return null

        // Xác suất của lớp đó ở từng điểm (softmax).
        val prob = FloatArray(N * N) { i ->
            var m = out[i * C]; for (c in 1 until C) m = max(m, out[i * C + c])
            var sum = 0f; for (c in 0 until C) sum += exp(out[i * C + c] - m)
            exp(out[i * C + target] - m) / sum
        }
        // Chỉ giữ mảng lớn nhất, lấp lỗ, nới rộng một chút để không mất ria/tai.
        var keep = largestComponent(BooleanArray(N * N) { prob[it] > 0.5f })
        keep = fillHoles(keep)
        repeat(3) { keep = dilate(keep) }

        val small = IntArray(N * N) { i -> Color.argb((prob[i] * (if (keep[i]) 255 else 0)).toInt().coerceIn(0, 255), 0, 0, 0) }
        val alphaSmall = Bitmap.createBitmap(small, N, N, Bitmap.Config.ARGB_8888)
        val w = crop.width; val h = crop.height
        val alpha = Bitmap.createScaledBitmap(alphaSmall, w, h, true)
        // Làm nét mép: dồn vùng mờ ở giữa thành chuyển tiếp ngắn.
        val ap = IntArray(w * h); alpha.getPixels(ap, 0, w, 0, 0, w, h)
        for (i in ap.indices) {
            val a = Color.alpha(ap[i])
            ap[i] = Color.argb(if (a < 100) 0 else if (a > 155) 255 else (a - 100) * 255 / 55, 0, 0, 0)
        }
        alpha.setPixels(ap, 0, w, 0, 0, w, h)

        val res = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(res)
        c.drawBitmap(crop, 0f, 0f, null)
        c.drawBitmap(alpha, 0f, 0f, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) })
        // Con vật thường tràn ra ngoài khung (thân, tay người bế): bo tròn phần đó cho mềm.
        val r = min(w, h) / 2f
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply {
            // Ngoài bán kính r gradient là trong suốt (CLAMP), nên các góc cũng bị xoá.
            shader = android.graphics.RadialGradient(w / 2f, h / 2f, r,
                intArrayOf(Color.BLACK, Color.BLACK, Color.TRANSPARENT), floatArrayOf(0f, 0.9f, 1f), android.graphics.Shader.TileMode.CLAMP)
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        })
        return res
    }

    companion object {
        const val N = 257
        const val C = 21
        const val PERSON = 15
        /** mèo, chó, chim, bò, ngựa, cừu */
        val ANIMALS = listOf(8, 12, 3, 10, 13, 17)

        fun className(cls: Int) = when (cls) {
            8 -> tr("bé mèo"); 12 -> tr("bé cún"); 3 -> tr("bé chim"); 13 -> tr("bé ngựa"); 10 -> tr("bé bò"); 17 -> tr("bé cừu")
            PERSON -> tr("khuôn mặt"); else -> tr("nhân vật")
        }

        /** Thêm viền trắng kiểu sticker và chừa lề để viền không bị cắt. */
        fun sticker(cut: Bitmap, size: Int): Bitmap {
            val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            val inset = size * 0.05f
            val dst = RectF(inset, inset, size - inset, size - inset)
            val border = size * 0.014f
            val white = cut.extractAlpha()
            val wp = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { color = Color.WHITE }
            for (i in 0 until 16) {
                val a = i * Math.PI / 8
                val dx = (border * kotlin.math.cos(a)).toFloat(); val dy = (border * kotlin.math.sin(a)).toFloat()
                c.drawBitmap(white, null, RectF(dst.left + dx, dst.top + dy, dst.right + dx, dst.bottom + dy), wp)
            }
            c.drawBitmap(cut, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
            return out
        }

        /** Đoán vị trí miệng: đường tối nhất bên dưới mũi, quanh trục giữa của mặt. Toạ độ chuẩn hoá 0..1. */
        fun guessMouth(st: Bitmap): PointF {
            val w = st.width; val h = st.height
            val p = IntArray(w * h); st.getPixels(p, 0, w, 0, 0, w, h)
            var sx = 0.0; var n = 0
            for (y in 0 until (h * 0.7f).toInt()) for (x in 0 until w) if (Color.alpha(p[y * w + x]) > 128) { sx += x; n++ }
            val cx = if (n > 0) (sx / n).toFloat() else w / 2f
            val x0 = max(0, (cx - 0.07f * w).toInt()); val x1 = min(w, (cx + 0.07f * w).toInt())
            fun lum(y: Int): Float {
                var s = 0f; var m = 0
                for (x in x0 until x1) { val c = p[y * w + x]; if (Color.alpha(c) > 128) { s += (Color.red(c) + Color.green(c) + Color.blue(c)) / 3f; m++ } }
                return if (m > 0) s / m else 255f
            }
            val ys = (0.56f * h).toInt() until (0.78f * h).toInt()
            val lums = ys.associateWith { lum(it) }
            val dark = lums.minByOrNull { it.value }!!
            // Hạ đường cắt xuống mép dưới của vệt tối để cả miệng nằm ở phần trên.
            val bright = lums.values.maxOrNull() ?: 255f
            var y = dark.key
            while (y + 1 < ys.last && (lums[y + 1] ?: 255f) < dark.value + 0.5f * (bright - dark.value)) y++
            return PointF(cx / w, (y + 0.01f * h) / h)
        }

        // ---- xử lý mặt nạ trên lưới N×N ----

        private fun largestComponent(m: BooleanArray): BooleanArray {
            val lab = IntArray(N * N); var best = 0; var bestSize = 0; var next = 0
            val stack = IntArray(N * N)
            for (s in m.indices) if (m[s] && lab[s] == 0) {
                next++; var sp = 0; var size = 0
                stack[sp++] = s; lab[s] = next
                while (sp > 0) {
                    val i = stack[--sp]; size++
                    val x = i % N; val y = i / N
                    if (x > 0 && m[i - 1] && lab[i - 1] == 0) { lab[i - 1] = next; stack[sp++] = i - 1 }
                    if (x < N - 1 && m[i + 1] && lab[i + 1] == 0) { lab[i + 1] = next; stack[sp++] = i + 1 }
                    if (y > 0 && m[i - N] && lab[i - N] == 0) { lab[i - N] = next; stack[sp++] = i - N }
                    if (y < N - 1 && m[i + N] && lab[i + N] == 0) { lab[i + N] = next; stack[sp++] = i + N }
                }
                if (size > bestSize) { bestSize = size; best = next }
            }
            return BooleanArray(N * N) { lab[it] == best && best != 0 }
        }

        private fun fillHoles(m: BooleanArray): BooleanArray {
            // Loang từ mép ảnh qua vùng trống; vùng trống nào không loang tới là lỗ bên trong.
            val outside = BooleanArray(N * N); val stack = IntArray(N * N); var sp = 0
            fun push(i: Int) { if (!m[i] && !outside[i]) { outside[i] = true; stack[sp++] = i } }
            for (x in 0 until N) { push(x); push((N - 1) * N + x) }
            for (y in 0 until N) { push(y * N); push(y * N + N - 1) }
            while (sp > 0) {
                val i = stack[--sp]; val x = i % N; val y = i / N
                if (x > 0) push(i - 1); if (x < N - 1) push(i + 1); if (y > 0) push(i - N); if (y < N - 1) push(i + N)
            }
            return BooleanArray(N * N) { m[it] || !outside[it] }
        }

        private fun dilate(m: BooleanArray) = BooleanArray(N * N) { i ->
            val x = i % N; val y = i / N
            m[i] || (x > 0 && m[i - 1]) || (x < N - 1 && m[i + 1]) || (y > 0 && m[i - N]) || (y < N - 1 && m[i + N])
        }
    }
}
