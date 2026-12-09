package com.askai.mam

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.Random
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

/**
 * Âm thanh hiệu ứng, tự tổng hợp bằng code (không cần file âm thanh, không bản quyền).
 * Mỗi âm được tạo một lần rồi giữ lại để phát tức thì.
 */
object Sfx {
    enum class Kind { CHOMP, SWAT, NET_THROW, NET_CATCH, HUG, GRAVITY, ZAP, WATER, FIRE, WIND, EARTH, LIGHT, DARK }

    private const val RATE = 22050
    private val cache = HashMap<Kind, ShortArray>()
    private val tracks = ArrayList<AudioTrack>()
    private val worker = java.util.concurrent.Executors.newSingleThreadExecutor()

    fun play(ctx: Context, kind: Kind) {
        if (!Prefs(ctx).sound) return
        worker.execute {
            runCatching {
                val pcm = synchronized(cache) { cache.getOrPut(kind) { synth(kind) } }
                val t = AudioTrack.Builder()
                    .setAudioAttributes(AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    .setAudioFormat(AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setBufferSizeInBytes(pcm.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                t.write(pcm, 0, pcm.size)
                t.play()
                synchronized(tracks) {
                    tracks += t
                    // Giải phóng các âm đã phát xong.
                    val done = tracks.filter { it !== t && it.playbackHeadPosition >= it.bufferSizeInFrames - 1 }
                    done.forEach { it.release() }; tracks.removeAll(done.toSet())
                    if (tracks.size > 6) { tracks.first().release(); tracks.removeAt(0) }
                }
            }
        }
    }

    // ------------------------------------------------------------------ tổng hợp

    private class Buf(seconds: Float) {
        val a = FloatArray((seconds * RATE).toInt())
        fun sec(i: Int) = i.toFloat() / RATE
        fun idx(s: Float) = (s * RATE).toInt().coerceIn(0, a.size)
    }

    private val rnd = Random(7)

    /** Tiếng sine quét tần số (Hz) với bao biên env(tiến độ 0..1). */
    private fun sweep(b: Buf, start: Float, len: Float, f0: Float, f1: Float, gain: Float, env: (Float) -> Float) {
        var ph = 0.0
        val i0 = b.idx(start); val i1 = b.idx(start + len)
        for (i in i0 until i1) {
            val p = (i - i0).toFloat() / (i1 - i0)
            val f = f0 + (f1 - f0) * p
            ph += 2 * PI * f / RATE
            b.a[i] += gain * env(p) * sin(ph).toFloat()
        }
    }

    /** Tiếng ồn đã lọc (cutoff 0..1: càng nhỏ càng trầm, "vù vù"). */
    private fun noise(b: Buf, start: Float, len: Float, cut0: Float, cut1: Float, gain: Float, env: (Float) -> Float) {
        var y = 0f
        val i0 = b.idx(start); val i1 = b.idx(start + len)
        for (i in i0 until i1) {
            val p = (i - i0).toFloat() / (i1 - i0)
            val c = cut0 + (cut1 - cut0) * p
            y += c * ((rnd.nextFloat() * 2 - 1) - y)
            b.a[i] += gain * env(p) * y
        }
    }

    private val decay = { k: Float -> { p: Float -> exp(-k * p) } }
    private val bell = { p: Float -> sin(PI * p).toFloat() }
    private val rise = { p: Float -> p * p }

    private fun synth(kind: Kind): ShortArray {
        val b: Buf
        when (kind) {
            Kind.CHOMP -> {
                b = Buf(0.32f)
                sweep(b, 0f, 0.07f, 620f, 260f, 0.55f, decay(5f))
                sweep(b, 0.14f, 0.08f, 560f, 220f, 0.5f, decay(5f))
            }
            Kind.SWAT -> {
                b = Buf(0.42f)
                noise(b, 0f, 0.16f, 0.05f, 0.5f, 0.5f, rise)                     // vợt vụt gió
                noise(b, 0.16f, 0.05f, 0.9f, 0.6f, 0.9f, decay(6f))             // "bốp"
                sweep(b, 0.16f, 0.22f, 190f, 70f, 0.9f, decay(7f))               // thịch
            }
            Kind.NET_THROW -> {
                b = Buf(0.45f)
                noise(b, 0f, 0.42f, 0.04f, 0.35f, 0.7f, bell)                     // lưới bay "vèo"
            }
            Kind.NET_CATCH -> {
                b = Buf(0.5f)
                for (k in 0..3) sweep(b, k * 0.05f, 0.06f, 900f + k * 160f, 1400f + k * 160f, 0.22f, decay(4f)) // kéo dây lách tách
                sweep(b, 0.22f, 0.25f, 220f, 110f, 0.7f, decay(6f))               // túm lại "phịch"
                noise(b, 0.22f, 0.08f, 0.5f, 0.2f, 0.4f, decay(5f))
            }
            Kind.HUG -> {
                b = Buf(0.6f)
                // "boing" có rung nhẹ
                var ph = 0.0
                val n = b.idx(0.45f)
                for (i in 0 until n) {
                    val p = i.toFloat() / n
                    val f = 260 + 380 * sin(PI * min(1f, p * 1.6f)).toFloat() + 25 * sin(2 * PI * 9 * b.sec(i)).toFloat()
                    ph += 2 * PI * f / RATE
                    b.a[i] += 0.55f * exp(-3f * p) * sin(ph).toFloat()
                }
                sweep(b, 0.42f, 0.16f, 160f, 120f, 0.6f, decay(5f))              // "ụm"
            }
            Kind.WIND -> {
                b = Buf(2.1f)
                // 1. Gió quét qua "vùùù": ồn lọc, độ sáng dâng rồi hạ, kèm tiếng lá xào xạc.
                run {
                    var y = 0f
                    val i1 = b.idx(1.7f)
                    for (i in 0 until i1) {
                        val p = i.toFloat() / i1
                        val c = 0.03f + 0.22f * sin(PI * minOf(1f, p * 1.3f)).toFloat() + 0.05f * sin(2 * PI * 2.3 * b.sec(i)).toFloat()
                        y += c * ((rnd.nextFloat() * 2 - 1) - y)
                        b.a[i] += 0.9f * sin(PI * p).toFloat() * y
                    }
                }
                for (k in 0 until 10) noise(b, 0.1f + 0.08f * k + 0.04f * rnd.nextFloat(), 0.05f, 0.9f, 0.7f, 0.18f, bell)
                // 2. Lốc hú "hu… u…": tiếng rít lượn lên xuống.
                run {
                    var ph = 0.0
                    val i0 = b.idx(0.55f); val i1 = b.idx(1.75f)
                    for (i in i0 until i1) {
                        val p = (i - i0).toFloat() / (i1 - i0)
                        val f = 480 + 260 * sin(2 * PI * 1.4 * p) + 120 * p
                        ph += 2 * PI * f / RATE
                        b.a[i] += 0.16f * sin(PI * p).toFloat() * sin(ph).toFloat()
                    }
                }
                // 3. Mắt lốc loé "ting" rồi hút vào "phụt".
                sweep(b, 0.95f, 0.3f, 1500f, 1900f, 0.22f, decay(6f))
                noise(b, 1.65f, 0.35f, 0.1f, 0.5f, 0.5f, rise)
                sweep(b, 1.9f, 0.18f, 300f, 110f, 0.55f, decay(6f))
            }
            Kind.EARTH -> {
                b = Buf(2.0f)
                // 1. Đất rung "ùùù" + tiếng nứt răng rắc.
                noise(b, 0f, 0.9f, 0.02f, 0.05f, 0.9f, bell)
                sweep(b, 0f, 0.85f, 55f, 40f, 0.5f, bell)
                for (k in 0 until 8) noise(b, 0.05f + 0.08f * k + 0.03f * rnd.nextFloat(), 0.04f, 0.9f, 0.6f, 0.45f, decay(20f))
                // 2. Vỡ "ầm".
                noise(b, 0.84f, 0.45f, 0.3f, 0.04f, 0.9f, decay(5f))
                sweep(b, 0.84f, 0.4f, 120f, 45f, 0.75f, decay(6f))
                // 3. Đá lăn lộc cộc.
                for (k in 0 until 12) {
                    val at = 1.2f + 0.7f * rnd.nextFloat()
                    sweep(b, at, 0.08f, 180f + rnd.nextFloat() * 140f, 90f, 0.3f, decay(25f))
                    noise(b, at, 0.05f, 0.5f, 0.2f, 0.22f, decay(30f))
                }
            }
            Kind.LIGHT -> {
                b = Buf(2.0f)
                // 1. Luồng sáng chiếu xuống "vuuu" + chuỗi chuông đi lên.
                sweep(b, 0f, 0.5f, 400f, 1200f, 0.16f, bell)
                for ((k, f) in floatArrayOf(1047f, 1319f, 1568f, 2093f, 2637f).withIndex()) sweep(b, 0.28f + 0.12f * k, 0.7f, f, f, 0.14f, decay(4f))
                // 2. Lấp lánh.
                for (k in 0 until 22) { val f = 2500f + rnd.nextFloat() * 1600f; sweep(b, 0.85f + 0.95f * rnd.nextFloat(), 0.12f, f, f, 0.06f, decay(14f)) }
                // 3. "Ting" khi hạt sáng vào miệng.
                sweep(b, 1.78f, 0.22f, 2093f, 2093f, 0.24f, decay(7f))
                sweep(b, 1.78f, 0.22f, 3136f, 3136f, 0.12f, decay(9f))
            }
            Kind.DARK -> {
                b = Buf(2.1f)
                // 1. Ù ù trầm lệch nhịp + tiếng thì thào của bóng tối.
                sweep(b, 0f, 1.6f, 70f, 52f, 0.42f, bell)
                sweep(b, 0f, 1.6f, 73.5f, 55f, 0.3f, bell)
                noise(b, 0.2f, 0.85f, 0.03f, 0.12f, 0.45f, bell)
                // 2. Chìm "ực".
                sweep(b, 1.05f, 0.3f, 220f, 60f, 0.5f, decay(5f))
                // 3. Khói hút vào "vụt".
                noise(b, 1.5f, 0.5f, 0.05f, 0.6f, 0.55f, rise)
                sweep(b, 1.98f, 0.1f, 260f, 80f, 0.5f, decay(8f))
            }
            Kind.FIRE -> {
                b = Buf(1.6f)
                // 1. Bén lửa "phừng": ồn sáng bùng lên + tiếng trầm.
                noise(b, 0f, 0.35f, 0.15f, 0.6f, 0.9f, decay(4f))
                sweep(b, 0f, 0.3f, 90f, 60f, 0.6f, decay(5f))
                // 2. Lửa cháy rừng rực (ồn trầm) + tàn lửa nổ lách tách.
                noise(b, 0.1f, 0.95f, 0.06f, 0.1f, 0.6f, bell)
                for (k in 0 until 26) {
                    val at = 0.12f + 0.9f * rnd.nextFloat()
                    noise(b, at, 0.012f, 0.95f, 0.8f, 0.5f + 0.4f * rnd.nextFloat(), decay(12f))
                }
                // 3. Hít tro khói vào "phù…"
                noise(b, 1.0f, 0.5f, 0.05f, 0.4f, 0.55f, rise)
                sweep(b, 1.35f, 0.2f, 320f, 120f, 0.5f, decay(6f))
            }
            Kind.WATER -> {
                b = Buf(1.55f)
                // 1. Lốc xoáy: tiếng nước "ào" cuộn vòng (ồn lọc, âm lượng dập dềnh theo vòng xoáy, nhanh dần).
                run {
                    var y = 0f; var ph = 0.0
                    val i0 = 0; val i1 = b.idx(1.15f)
                    for (i in i0 until i1) {
                        val p = (i - i0).toFloat() / (i1 - i0)
                        ph += 2 * PI * (3 + 9 * p) / RATE
                        val c = 0.05f + 0.25f * p + 0.08f * sin(ph).toFloat()
                        y += c * ((rnd.nextFloat() * 2 - 1) - y)
                        b.a[i] += 0.95f * sin(PI * p).toFloat() * (0.65f + 0.35f * sin(ph).toFloat()) * y
                    }
                }
                // 2. Bong bóng "bloop" lốp bốp.
                for (k in 0..6) {
                    val at = 0.12f + k * 0.11f + 0.03f * rnd.nextFloat()
                    sweep(b, at, 0.06f, 350f + 120f * rnd.nextFloat(), 900f + 400f * rnd.nextFloat(), 0.32f, decay(5f))
                }
                // 3. Cuốn về: nước xoáy "ục ục" rồi "tõm".
                for (k in 0..2) sweep(b, 0.8f + k * 0.13f, 0.12f, 300f - k * 40f, 140f, 0.45f, decay(4f))
                noise(b, 0.8f, 0.5f, 0.2f, 0.05f, 0.45f, decay(3f))
                sweep(b, 1.25f, 0.25f, 900f, 220f, 0.7f, decay(6f))
            }
            Kind.ZAP -> {
                b = Buf(1.25f)
                // 1. Sét đánh xuống: tiếng "XẸT" chói + nổ giòn.
                noise(b, 0f, 0.12f, 0.95f, 0.7f, 1.0f, decay(9f))
                sweep(b, 0f, 0.18f, 1800f, 300f, 0.5f, decay(8f))
                // 2. Giật lan dây chuyền: từng tiếng "rẹt" ngắn, ù điện 100 Hz rè rè ở dưới.
                for (k in 0..3) {
                    val at = 0.16f + k * 0.13f
                    noise(b, at, 0.08f, 0.9f, 0.6f, 0.75f, decay(10f))
                    sweep(b, at, 0.07f, 2400f - k * 250f, 900f, 0.28f, decay(9f))
                }
                val h0 = b.idx(0.1f); val h1 = b.idx(0.95f)
                for (i in h0 until h1) {
                    val p = (i - h0).toFloat() / (h1 - h0)
                    val ph = 2 * PI * 100 * b.sec(i)
                    val sq = if (sin(ph) >= 0) 1f else -1f        // sóng vuông: tiếng điện rè
                    val flick = if (rnd.nextFloat() < 0.85f) 1f else 0.3f
                    b.a[i] += 0.16f * sin(PI * p).toFloat() * flick * (sq * 0.6f + 0.4f * sin(3 * ph).toFloat())
                }
                // 3. Kéo hết về: "vút" lên cao rồi "tách".
                sweep(b, 0.9f, 0.22f, 500f, 2600f, 0.35f, bell)
                noise(b, 1.1f, 0.08f, 0.9f, 0.5f, 0.6f, decay(10f))
            }
            Kind.GRAVITY -> {
                b = Buf(1.75f)
                // 1. Sóng xung kích đẩy ra: tiếng trầm "ĐÙNG" + gió quất.
                sweep(b, 0f, 0.55f, 72f, 38f, 1.0f, decay(4.5f))
                noise(b, 0f, 0.4f, 0.6f, 0.08f, 0.8f, decay(5f))
                // 2. Hố đen hút vào: ù ù lên dần, gió xoáy rít mạnh dần.
                var ph = 0.0
                val s0 = b.idx(0.35f); val s1 = b.idx(1.45f)
                for (i in s0 until s1) {
                    val p = (i - s0).toFloat() / (s1 - s0)
                    val f = 55 + 260 * p * p
                    ph += 2 * PI * f / RATE
                    val trem = 0.75f + 0.25f * sin(2 * PI * (6 + 18 * p) * b.sec(i)).toFloat()
                    b.a[i] += 0.55f * p * trem * (sin(ph).toFloat() + 0.35f * sin(2 * ph).toFloat())
                }
                noise(b, 0.35f, 1.1f, 0.03f, 0.45f, 0.75f, rise)
                // 3. Sập lại "thụp".
                sweep(b, 1.45f, 0.3f, 130f, 45f, 1.0f, decay(6f))
                noise(b, 1.45f, 0.12f, 0.7f, 0.2f, 0.6f, decay(6f))
            }
        }
        // Chuẩn hoá + làm mềm hai đầu để không lụp bụp.
        var peak = 0.0001f
        for (v in b.a) peak = maxOf(peak, kotlin.math.abs(v))
        val g = 0.85f / peak
        val fade = min(200, b.a.size / 4)
        return ShortArray(b.a.size) { i ->
            val e = min(1f, min(i, b.a.size - 1 - i).toFloat() / fade)
            (b.a[i] * g * e * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort()
        }
    }
}
