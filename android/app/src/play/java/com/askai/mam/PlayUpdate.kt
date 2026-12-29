package com.askai.mam

import android.app.Activity
import android.content.Context
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability

/** Bản CH Play: hỏi Google Play xem có bản mới không, tải ngầm rồi cài (In-app updates, kiểu "linh hoạt"). */
object PlayUpdate {
    private var listener: InstallStateUpdatedListener? = null

    /** Có bản mới trên CH Play thì gọi [cb] với versionCode của bản đó. */
    fun available(ctx: Context, cb: (Int) -> Unit) {
        runCatching {
            AppUpdateManagerFactory.create(ctx.applicationContext).appUpdateInfo.addOnSuccessListener { i ->
                if (i.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE) cb(i.availableVersionCode())
            }
        }
    }

    /** Mở màn tải bản mới của Google Play (nếu [ask] cho phép); tải xong thì gọi [onDownloaded]. */
    fun start(a: Activity, ask: (Int) -> Boolean, onDownloaded: () -> Unit) {
        runCatching {
            val m = AppUpdateManagerFactory.create(a.applicationContext)
            listener?.let { m.unregisterListener(it) }
            val l = InstallStateUpdatedListener { s ->
                if (s.installStatus() == InstallStatus.DOWNLOADED) a.runOnUiThread(onDownloaded)
            }
            listener = l; m.registerListener(l)
            m.appUpdateInfo.addOnSuccessListener { i ->
                if (i.installStatus() == InstallStatus.DOWNLOADED) onDownloaded()
                else if (i.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE &&
                    i.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE) && ask(i.availableVersionCode()))
                    m.startUpdateFlowForResult(i, a, AppUpdateOptions.defaultOptions(AppUpdateType.FLEXIBLE), 77)
            }
        }
    }

    fun complete(ctx: Context) { runCatching { AppUpdateManagerFactory.create(ctx.applicationContext).completeUpdate() } }

    fun stop(ctx: Context) {
        runCatching { listener?.let { AppUpdateManagerFactory.create(ctx.applicationContext).unregisterListener(it) } }
        listener = null
    }
}
