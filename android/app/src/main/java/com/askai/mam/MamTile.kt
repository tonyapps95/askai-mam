package com.askai.mam

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/** Ô "Măm" trong thanh thông báo: chạm để hiện/ẩn bong bóng Măm. */
class MamTile : TileService() {

    companion object {
        fun refresh(context: Context) {
            runCatching { requestListeningState(context, ComponentName(context, MamTile::class.java)) }
        }
    }

    override fun onStartListening() = update()

    override fun onClick() {
        // Luôn đi qua màn trong suốt: đóng thanh thông báo để thấy Măm, và Android 12+ chỉ cho bật dịch vụ từ màn đang hiện.
        val intent = Intent(this, TileActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(
                PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            )
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    private fun update() {
        val tile = qsTile ?: return
        val enabled = Prefs.isServiceOn(this) || MamOverlayService.canRun(this)
        val on = enabled && MamCore.running
        val visible = Prefs(this).mamVisible
        tile.label = tr("Măm")
        tile.state = if (on && visible) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= 29) {
            tile.subtitle = when {
                !enabled -> tr("Chưa bật")
                !on -> tr("Bị tắt ngầm")
                visible -> tr("Đang hiện")
                else -> tr("Đang ẩn")
            }
        }
        tile.updateTile()
    }
}
