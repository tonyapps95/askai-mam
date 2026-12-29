package com.askai.mam

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.WindowManager

/**
 * Măm không cần Trợ năng: bong bóng nổi bằng quyền "Hiển thị trên ứng dụng khác",
 * nhìn màn hình bằng "chia sẻ màn hình" (hỏi một lần mỗi phiên) và tự tìm vùng món bằng RegionFinder.
 */
class MamOverlayService : Service(), MamHost {

    companion object {
        private const val NOTIF_ID = 7
        private const val CHANNEL = "mam"
        private const val ACTION_TOGGLE = "com.askai.mam.TOGGLE"
        private const val ACTION_STOP_SHARE = "com.askai.mam.STOP_SHARE"

        @Volatile var instance: MamOverlayService? = null
            private set

        fun canRun(ctx: Context) = Settings.canDrawOverlays(ctx)

        /** Bật Măm nổi nếu đã có quyền và chưa có bản Trợ năng chạy. */
        fun startIfAllowed(ctx: Context) {
            if (!canRun(ctx) || MamService.alive || !Prefs(ctx).overlayOn) return
            runCatching { ctx.startForegroundService(Intent(ctx, MamOverlayService::class.java)) }
        }

        fun stop(ctx: Context) {
            runCatching { ctx.stopService(Intent(ctx, MamOverlayService::class.java)) }
        }
    }

    private val main = Handler(Looper.getMainLooper())
    private var core: MamCore? = null
    private lateinit var grabber: ScreenGrabber

    // Ảnh màn hình dùng trong lúc kéo (đã xoá Măm khỏi ảnh) và bộ tìm vùng trên ảnh đó.
    private var snap: Bitmap? = null
    private var finder: RegionFinder? = null
    private var lastHit: Target? = null
    private var snapToken = 0

    override val name = "overlay"
    override val overlayType = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Updates.notifyIfNew(this)
        CrashLog.install(this)
        instance = this
        grabber = ScreenGrabber(this, main)
        grabber.onStopped = { goForeground(false); clearSnap() }
        goForeground(false)
        if (!canRun(this) || MamService.alive) { stopSelf(); return }
        core = MamCore(this, this).also { it.start() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE -> Prefs(this).let { it.mamVisible = !it.mamVisible; goForeground(grabber.ready) }
            ACTION_STOP_SHARE -> { grabber.release(); goForeground(false) }
        }
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        grabber.onConfigurationChanged()
        core?.onConfigurationChanged()
    }

    override fun onDestroy() {
        instance = null
        core?.stop(); core = null
        grabber.close()
        clearSnap()
        super.onDestroy()
    }

    // ------------------------------------------------------------------ thông báo (bắt buộc với dịch vụ chạy nền)

    private fun goForeground(capturing: Boolean) {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, tr("Măm đang trực"), NotificationManager.IMPORTANCE_MIN).apply {
                setShowBadge(false); description = tr("Giữ Măm sống trên màn hình")
            })
        }
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val toggle = PendingIntent.getService(this, 1, Intent(this, MamOverlayService::class.java).setAction(ACTION_TOGGLE), PendingIntent.FLAG_IMMUTABLE)
        val visible = Prefs(this).mamVisible
        val b = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_tile)
            .setContentTitle(if (visible) tr("Măm đang trực màn hình 😋") else tr("Măm đang trốn 🙈"))
            .setContentText(if (capturing) tr("Đang nhìn màn hình để ăn món bạn thả") else tr("Kéo Măm thả lên hình hoặc chữ để hỏi AI"))
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, if (visible) tr("Ẩn Măm") else tr("Hiện Măm"), toggle).build())
        if (capturing) {
            val stopShare = PendingIntent.getService(this, 2, Intent(this, MamOverlayService::class.java).setAction(ACTION_STOP_SHARE), PendingIntent.FLAG_IMMUTABLE)
            b.addAction(Notification.Action.Builder(null, tr("Dừng chia sẻ màn hình"), stopShare).build())
        }
        val n = b.build()
        runCatching {
            when {
                Build.VERSION.SDK_INT >= 34 -> startForeground(NOTIF_ID, n,
                    if (capturing) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                    else ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
                Build.VERSION.SDK_INT >= 29 -> startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
                else -> startForeground(NOTIF_ID, n)
            }
        }
    }

    // ------------------------------------------------------------------ xin phép chia sẻ màn hình

    private var consentWaiters = mutableListOf<(Boolean) -> Unit>()

    /** Hỏi người dùng cho chia sẻ màn hình (một lần mỗi phiên). */
    private fun ensureCapture(done: (Boolean) -> Unit) {
        if (grabber.ready) return done(true)
        consentWaiters += done
        if (consentWaiters.size > 1) return
        runCatching {
            startActivity(Intent(this, CaptureConsentActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS))
        }.onFailure { onConsent(0, null) }
    }

    /** CaptureConsentActivity gọi khi người dùng trả lời. */
    fun onConsent(resultCode: Int, data: Intent?) {
        var ok = false
        if (resultCode == android.app.Activity.RESULT_OK && data != null) {
            goForeground(true)   // Android 14+: phải là dịch vụ chia sẻ màn hình trước khi bắt đầu
            // Ẩn Măm trước khi bắt đầu nhìn: khung hình đầu tiên đã sạch Măm.
            core?.setOverlaysHidden(true)
            main.postDelayed({
                ok = grabber.start(resultCode, data)
                if (!ok) { goForeground(false); core?.setOverlaysHidden(false) }
                val ws = consentWaiters.toList(); consentWaiters.clear()
                ws.forEach { it(ok) }
            }, 150)
            return
        }
        val ws = consentWaiters.toList(); consentWaiters.clear()
        ws.forEach { it(ok) }
    }

    // ------------------------------------------------------------------ MamHost

    private fun clearSnap() {
        snapToken++
        finder = null; lastHit = null
        snap = null
    }

    override fun onTouchDown() { if (grabber.ready) grabber.wake() }

    override fun onDragStart(panelWasOpen: Boolean) {
        clearSnap()
        if (!grabber.ready) return
        grabber.wake()
        val c = core ?: return
        val token = snapToken
        val d = resources.displayMetrics.density
        // Khung hình lúc Măm còn nằm ở mép (bảng có thể còn hiện).
        val before = grabber.snapshot()
        val dock = c.mamRect().apply { inset(-(8 * d).toInt(), -(8 * d).toInt()) }
        if (before != null && !panelWasOpen) useSnap(before, listOf(dock))   // dùng tạm ngay, chỗ Măm che thì bỏ qua

        // Chờ Măm rời khỏi mép (và bảng đã cất), lấy khung mới để vá chỗ còn thiếu → ảnh sạch hoàn toàn.
        var leftAt = 0L
        val deadline = SystemClock.uptimeMillis() + 4000
        val poll = object : Runnable {
            override fun run() {
                if (token != snapToken) return
                val now = SystemClock.uptimeMillis()
                if (now > deadline) return
                val cur = c.mamRect().apply { inset(-(40 * d).toInt(), -(40 * d).toInt()) }
                if (Rect.intersects(cur, dock)) { leftAt = 0L; main.postDelayed(this, 50); return }
                if (leftAt == 0L) leftAt = now
                if (grabber.latestAt <= leftAt + 60 || now < leftAt + (if (panelWasOpen) 180 else 100)) { main.postDelayed(this, 40); return }
                val after = grabber.snapshot() ?: run { main.postDelayed(this, 50); return }
                val clean: Bitmap
                if (panelWasOpen || before == null) {
                    // Khung mới (không còn bảng), vá chỗ Măm đang theo tay bằng khung cũ.
                    clean = after.copy(Bitmap.Config.ARGB_8888, true)
                    if (before != null) Canvas(clean).drawBitmap(before, cur, cur, null)
                } else {
                    // Khung cũ (đã dùng), vá chỗ Măm nằm ở mép bằng khung mới.
                    clean = before.copy(Bitmap.Config.ARGB_8888, true)
                    Canvas(clean).drawBitmap(after, dock, dock, null)
                }
                // (Không recycle ảnh cũ: món đã cắt có thể dùng chung bộ nhớ; để GC dọn.)
                useSnap(clean, if (before == null) listOf(cur) else emptyList())
                lastHit = null
            }
        }
        main.postDelayed(poll, 60)
    }

    private fun useSnap(bmp: Bitmap, exclude: List<Rect>) {
        snap = bmp
        finder = runCatching { RegionFinder(bmp, resources.displayMetrics.density, exclude) }.getOrNull()
    }

    override fun onVisibilityChanged() = goForeground(grabber.ready)

    override fun onDragEnd() {
        if (grabber.ready) grabber.wake()
        // Giữ ảnh tới khi cắt xong món thả cuối; ảnh được xoá ở lần kéo sau.
    }

    override fun find(x: Int, y: Int): Target? {
        val f = finder ?: return null
        lastHit?.let { if (it.label != tr("Ôm cả cụm") && it.bounds.contains(x, y)) return it }
        return f.find(x, y).also { lastHit = it }
    }

    override fun findWide(x: Int, y: Int): Target? {
        val f = finder ?: return null
        lastHit?.let { if (it.label == tr("Ôm cả cụm") && it.bounds.contains(x, y)) return it }
        return f.find(x, y, wide = true).also { lastHit = it }
    }

    override fun capture(t: Target, px: Int, py: Int, done: (Bitmap?, Rect, String?) -> Unit) {
        val s = snap
        if (s != null) return done(crop(s, t.bounds), t.bounds, secureError(s, t.bounds))
        // Chưa có ảnh (lần đầu, hoặc chưa cho chia sẻ màn hình): xin phép rồi chụp mới.
        ensureCapture { ok ->
            if (!ok) return@ensureCapture done(null, t.bounds, tr("Cần cho phép chia sẻ màn hình (chọn \"Toàn bộ màn hình\") thì Măm mới ăn được nha 🥺"))
            val c = core ?: return@ensureCapture done(null, t.bounds, null)
            c.setOverlaysHidden(true)
            grabFresh(retry = true) { frame ->
                c.setOverlaysHidden(false)
                if (frame == null) return@grabFresh done(null, t.bounds, tr("Măm chưa nhìn thấy màn hình, thử lại nhé"))
                val wide = Store.currentHero(this).style == Hero.Style.HUG
                val hit = if (t.fixed) null else runCatching { RegionFinder(frame, resources.displayMetrics.density).find(px, py, wide) }.getOrNull()
                val bounds = hit?.bounds ?: t.bounds
                val err = secureError(frame, bounds)
                val img = crop(frame, bounds)
                done(if (err != null) null else img, bounds, err)
            }
        }
    }

    /** Chụp mới; khung lệch chiều màn hình (vừa xoay máy) thì chỉnh lại kích thước rồi chụp lại 1 lần. */
    private fun grabFresh(retry: Boolean, done: (Bitmap?) -> Unit) {
        grabber.freshSnapshot(SystemClock.uptimeMillis() + 450, 2500, minFrames = 4) { frame ->
            if (frame != null && !grabber.matchesScreen(frame)) {
                if (retry) { grabber.syncSize(); grabFresh(false, done) } else done(null)
            } else done(frame)
        }
    }

    private fun crop(full: Bitmap, b: Rect): Bitmap? = runCatching {
        val r = Rect(b)
        if (!r.intersect(0, 0, full.width, full.height)) return null
        Bitmap.createBitmap(full, r.left, r.top, r.width().coerceAtLeast(1), r.height().coerceAtLeast(1))
    }.getOrNull()

    /** App chặn chụp màn hình (ngân hàng…) thì vùng đó đen thui. */
    private fun secureError(full: Bitmap, b: Rect): String? {
        // Vùng món nằm ngoài ảnh (Rect.intersect trả false và giữ nguyên vùng cũ): bỏ qua, không đọc pixel.
        val r = Rect(b)
        if (!r.intersect(0, 0, full.width, full.height) || r.isEmpty) return null
        var dark = 0; var total = 0
        var y = r.top
        while (y < r.bottom) {
            var x = r.left
            while (x < r.right) {
                val p = full.getPixel(x, y)
                if (Color.red(p) < 6 && Color.green(p) < 6 && Color.blue(p) < 6) dark++
                total++; x += 16
            }
            y += 16
        }
        return if (total > 20 && dark > total * 0.97) tr("App này chặn chụp màn hình, Măm không ăn được 😢") else null
    }
}
