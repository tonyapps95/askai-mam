package com.askai.mam

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle

/** Màn hình trong suốt chỉ để hiện hộp "Bắt đầu chia sẻ màn hình?" của Android rồi báo lại cho Măm. */
class CaptureConsentActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) return
        val mpm = getSystemService(MediaProjectionManager::class.java)
        // Android 14+: chỉ cho chọn "Toàn bộ màn hình" (Măm cần thấy mọi app).
        val intent = if (Build.VERSION.SDK_INT >= 34)
            mpm.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
        else mpm.createScreenCaptureIntent()
        runCatching { startActivityForResult(intent, 1) }.onFailure { reply(RESULT_CANCELED, null) }
    }

    @Deprecated("Activity API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        reply(resultCode, data)
    }

    private fun reply(code: Int, data: Intent?) {
        MamOverlayService.instance?.onConsent(code, data)
        finish()
        overridePendingTransition(0, 0)
    }
}
