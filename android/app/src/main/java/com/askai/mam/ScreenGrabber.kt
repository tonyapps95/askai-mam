package com.askai.mam

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.SystemClock
import android.view.WindowManager

/**
 * Chụp màn hình bằng MediaProjection (không cần Trợ năng). Người dùng đồng ý một lần,
 * sau đó Măm giữ khung hình mới nhất để cắt món lúc nào cũng được.
 */
class ScreenGrabber(private val ctx: Context, private val handler: Handler) {

    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private val lock = Any()
    private var latest: Image? = null
    /** Lúc khung hình mới nhất tới (uptimeMillis). */
    @Volatile var latestAt = 0L
        private set
    /** Số khung hình đã nhận (để chờ "khung mới hẳn" sau khi ẩn Măm). */
    @Volatile var frames = 0L
        private set

    val ready get() = projection != null

    // Khung hình nhận trên luồng riêng (không làm giật giao diện).
    private val bgThread = android.os.HandlerThread("MamFrames").apply { start() }
    private val bg = Handler(bgThread.looper)
    /** Lúc rảnh thì ngắt màn hình ảo (setSurface(null)): hệ thống thôi vẽ thêm một bản màn hình → máy không bị lag. */
    @Volatile private var paused = false
    private val sleep = Runnable { pause() }
    private val idleMs = 2500L

    /** Sắp cần ảnh (chạm vào Măm, bắt đầu kéo, chụp): bật lại nhận khung hình, tự ngắt sau khi rảnh. */
    fun wake() {
        syncSize()
        handler.removeCallbacks(sleep)
        handler.postDelayed(sleep, idleMs)
        if (!paused) return
        val r = reader ?: return
        synchronized(lock) { latest?.close(); latest = null }   // khung cũ đã lỗi thời
        latestAt = 0L
        paused = false
        runCatching { display?.surface = r.surface }
    }

    private fun pause() {
        if (paused || display == null) return
        paused = true
        runCatching { display?.surface = null }
    }
    /** Gọi khi hệ thống dừng chia sẻ màn hình (khoá máy, người dùng bấm dừng…). */
    var onStopped: (() -> Unit)? = null

    fun start(resultCode: Int, data: Intent): Boolean {
        release()
        val mpm = ctx.getSystemService(MediaProjectionManager::class.java)
        val p = runCatching { mpm.getMediaProjection(resultCode, data) }.getOrNull() ?: return false
        p.registerCallback(object : MediaProjection.Callback() {
            // Chỉ báo khi hệ thống tự dừng (không phải do Măm gọi release()).
            override fun onStop() { handler.post { if (projection === p) { release(); onStopped?.invoke() } } }
        }, handler)
        projection = p
        return runCatching { createDisplay(); true }.getOrElse { release(); false }
    }

    private fun createDisplay() {
        val p = projection ?: return
        val wm = ctx.getSystemService(WindowManager::class.java)
        val b = wm.screenBounds()
        val dpi = ctx.resources.displayMetrics.densityDpi
        val r = ImageReader.newInstance(b.width(), b.height(), PixelFormat.RGBA_8888, 3)
        r.setOnImageAvailableListener({ ir ->
            val img = runCatching { ir.acquireLatestImage() }.getOrNull() ?: return@setOnImageAvailableListener
            synchronized(lock) { latest?.close(); latest = img }
            latestAt = SystemClock.uptimeMillis(); frames++
        }, bg)
        reader = r
        paused = false
        display = p.createVirtualDisplay("Mam", b.width(), b.height(), dpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, r.surface, null, handler)
        wake()
    }

    /** Xoay màn hình: đổi kích thước khung chụp cho khớp. */
    fun onConfigurationChanged() = syncSize()

    /** Khung chụp phải luôn đúng chiều màn hình hiện tại (vừa xoay máy, vừa cho phép chia sẻ…). */
    fun syncSize() {
        if (projection == null) return
        val wm = ctx.getSystemService(WindowManager::class.java)
        val b = wm.screenBounds()
        val old = reader ?: return
        if (old.width == b.width() && old.height == b.height()) return
        val r = ImageReader.newInstance(b.width(), b.height(), PixelFormat.RGBA_8888, 3)
        r.setOnImageAvailableListener({ ir ->
            val img = runCatching { ir.acquireLatestImage() }.getOrNull() ?: return@setOnImageAvailableListener
            synchronized(lock) { latest?.close(); latest = img }
            latestAt = SystemClock.uptimeMillis(); frames++
        }, bg)
        display?.resize(b.width(), b.height(), ctx.resources.displayMetrics.densityDpi)
        if (!paused) display?.surface = r.surface
        reader = r
        synchronized(lock) { latest?.close(); latest = null }
        old.close()
    }

    /** Khung hình mới nhất thành Bitmap, hoặc null nếu chưa có. */
    /** Khung ảnh có khớp chiều màn hình bây giờ không (dọc/ngang). */
    fun matchesScreen(frame: Bitmap): Boolean {
        val b = ctx.getSystemService(WindowManager::class.java).screenBounds()
        return (frame.width > frame.height) == (b.width() > b.height())
    }

    fun snapshot(): Bitmap? = synchronized(lock) {
        val img = latest ?: return null
        runCatching {
            val plane = img.planes[0]
            val ps = plane.pixelStride
            val rowPx = plane.rowStride / ps
            val raw = Bitmap.createBitmap(rowPx, img.height, Bitmap.Config.ARGB_8888)
            plane.buffer.rewind()
            raw.copyPixelsFromBuffer(plane.buffer)
            if (rowPx == img.width) raw else Bitmap.createBitmap(raw, 0, 0, img.width, img.height).also { raw.recycle() }
        }.getOrNull()
    }

    /**
     * Chờ khung hình mới: tới sau thời điểm `after` và là khung thứ `minFrames` trở đi kể từ lúc gọi
     * (khung đầu tiên sau khi ẩn Măm có thể vẫn còn Măm). Quá giờ thì lấy khung mới nhất đang có.
     */
    fun freshSnapshot(after: Long, timeoutMs: Long = 700, minFrames: Int = 1, done: (Bitmap?) -> Unit) {
        wake()
        val start = SystemClock.uptimeMillis()
        val startFrames = frames
        val check = object : Runnable {
            override fun run() {
                val now = SystemClock.uptimeMillis()
                val fresh = latestAt > after && frames - startFrames >= minFrames
                // Hết giờ mà vẫn chưa có khung nào (máy chậm, vừa bật chia sẻ): chờ thêm, tối đa gấp 3.
                if (fresh || (now > start + timeoutMs && latestAt > 0) || now > start + 3 * timeoutMs) done(snapshot())
                else handler.postDelayed(this, 30)
            }
        }
        handler.postDelayed(check, 60)
    }

    /** Dịch vụ tắt hẳn: thả màn hình ảo và luồng nhận khung. */
    fun close() { release(); bgThread.quitSafely() }

    fun release() {
        handler.removeCallbacks(sleep); paused = false
        runCatching { display?.release() }; display = null
        synchronized(lock) { latest?.close(); latest = null }
        runCatching { reader?.close() }; reader = null
        val p = projection; projection = null
        runCatching { p?.stop() }
    }
}
