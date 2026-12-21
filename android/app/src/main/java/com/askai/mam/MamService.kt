package com.askai.mam

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.view.Display
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent

/**
 * Chế độ "chính xác" (tuỳ chọn): Măm chạy trong dịch vụ Trợ năng, đọc đúng từng chữ
 * và chụp màn hình không cần hỏi. Không bật thì Măm dùng MamOverlayService.
 */
class MamService : AccessibilityService(), MamHost {

    companion object {
        /** Dịch vụ Trợ năng có thật sự đang chạy không (máy có thể tắt ngầm). */
        @Volatile var alive = false
            private set
    }

    private var core: MamCore? = null
    private lateinit var finder: TargetFinder

    override val name = "a11y"
    override val overlayType = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY

    override fun onServiceConnected() {
        CrashLog.install(this)
        alive = true
        finder = TargetFinder(this)
        // Đã có Trợ năng thì tắt bản Măm nổi thường để không có hai Măm.
        MamOverlayService.stop(this)
        core = MamCore(this, this).also { it.start() }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        core?.onConfigurationChanged()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        alive = false
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        alive = false
        core?.stop(); core = null
        // Tắt Trợ năng: quay về Măm nổi thường nếu được phép.
        MamOverlayService.startIfAllowed(this)
        super.onDestroy()
    }

    override fun find(x: Int, y: Int): Target? = finder.find(x, y)

    override fun capture(t: Target, px: Int, py: Int, done: (Bitmap?, Rect, String?) -> Unit) {
        val c = core ?: return done(null, t.bounds, null)
        if (android.os.Build.VERSION.SDK_INT < 30) return done(null, t.bounds, tr("Chế độ chính xác cần Android 11 trở lên"))
        // Ẩn Măm và bảng trước khi chụp để chúng không lọt vào ảnh.
        c.setOverlaysHidden(true)
        c.handler.postDelayed({
            takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
                override fun onSuccess(result: ScreenshotResult) {
                    c.setOverlaysHidden(false)
                    val crop = try {
                        val hw = Bitmap.wrapHardwareBuffer(result.hardwareBuffer, result.colorSpace)
                        val full = hw!!.copy(Bitmap.Config.ARGB_8888, false)
                        result.hardwareBuffer.close()
                        val r = Rect(t.bounds).apply { intersect(0, 0, full.width, full.height) }
                        Bitmap.createBitmap(full, r.left, r.top, r.width().coerceAtLeast(1), r.height().coerceAtLeast(1))
                    } catch (e: Exception) { null }
                    done(crop, t.bounds, null)
                }

                override fun onFailure(errorCode: Int) {
                    c.setOverlaysHidden(false)
                    done(null, t.bounds,
                        if (errorCode == ERROR_TAKE_SCREENSHOT_SECURE_WINDOW) tr("App này chặn chụp màn hình, Măm không ăn được 😢")
                        else trf("Măm chưa chụp được (mã {0}), thử lại nhé", errorCode))
                }
            })
        }, 80)
    }
}
