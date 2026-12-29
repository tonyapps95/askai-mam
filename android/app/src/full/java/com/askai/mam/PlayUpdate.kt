package com.askai.mam

import android.app.Activity
import android.content.Context

/** Bản tự cài (APK): không qua CH Play nên không tự kiểm tra bản mới. */
object PlayUpdate {
    fun available(ctx: Context, cb: (Int) -> Unit) {}
    fun start(a: Activity, ask: (Int) -> Boolean, onDownloaded: () -> Unit) {}
    fun complete(ctx: Context) {}
    fun stop(ctx: Context) {}
}
