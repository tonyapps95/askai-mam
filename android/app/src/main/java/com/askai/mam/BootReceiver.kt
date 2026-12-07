package com.askai.mam

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Mở máy hoặc cập nhật app xong: gọi Măm dậy (nếu đã cho phép hiện trên app khác). */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        MamOverlayService.startIfAllowed(context)
    }
}
