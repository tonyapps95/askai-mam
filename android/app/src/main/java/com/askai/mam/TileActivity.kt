package com.askai.mam

import android.app.Activity
import android.os.Bundle
import android.widget.Toast

/**
 * Màn trong suốt mở từ ô "Măm" trong cài đặt nhanh: đóng thanh thông báo (để thấy Măm hiện/ẩn),
 * rồi bật / hiện / ẩn Măm. Bật dịch vụ từ một màn đang hiện thì Android 12+ mới cho phép.
 */
class TileActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = Prefs(this)
        when {
            MamCore.running -> {
                prefs.mamVisible = !prefs.mamVisible
                Toast.makeText(this, if (prefs.mamVisible) tr("Măm đã hiện 😋") else tr("Măm đã ẩn, chạm ô Măm lần nữa để gọi lại"), Toast.LENGTH_SHORT).show()
            }
            MamOverlayService.canRun(this) && !Prefs.isServiceOn(this) -> {
                prefs.overlayOn = true; prefs.mamVisible = true
                MamOverlayService.startIfAllowed(this)
                Toast.makeText(this, tr("Măm đã hiện 😋"), Toast.LENGTH_SHORT).show()
            }
            // Chưa cho phép hiện trên app khác: mở app để hướng dẫn.
            else -> startActivity(android.content.Intent(this, MainActivity::class.java))
        }
        MamTile.refresh(this)
        finish()
        overridePendingTransition(0, 0)
    }
}
