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
        if (!MamCore.running && MamOverlayService.canRun(this) && !Prefs.isServiceOn(this)) {
            Prefs(this).overlayOn = true
            MamOverlayService.startIfAllowed(this)
            update(); return
        }
        if (!MamCore.running) {
            // Chưa bật, hoặc máy đã tắt ngầm Măm: mở app để hướng dẫn bật lại.
            val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (Build.VERSION.SDK_INT >= 34) {
                startActivityAndCollapse(
                    PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                )
            } else {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(intent)
            }
            return
        }
        val prefs = Prefs(this)
        prefs.mamVisible = !prefs.mamVisible
        update()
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
