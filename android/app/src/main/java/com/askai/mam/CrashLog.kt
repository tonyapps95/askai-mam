package com.askai.mam

import android.content.Context
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Ghi lại lỗi làm Măm bị văng, để màn hình cài đặt báo cho người dùng (và gửi cho người làm app). */
object CrashLog {
    private const val FILE = "last_crash.txt"
    @Volatile private var installed = false

    fun install(context: Context) {
        if (installed) return
        installed = true
        val dir = context.applicationContext.filesDir
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            runCatching {
                val sw = StringWriter(); e.printStackTrace(PrintWriter(sw))
                val time = SimpleDateFormat("HH:mm dd/MM", Locale.US).format(Date())
                File(dir, FILE).writeText("$time · ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} · Android ${android.os.Build.VERSION.RELEASE} · v${BuildConfigLite.version(context)}\n${sw.toString().take(4000)}")
            }
            previous?.uncaughtException(thread, e)
        }
    }

    /** Nội dung lỗi gần nhất (dòng đầu là thời điểm), hoặc null. */
    fun last(context: Context): String? = File(context.filesDir, FILE).takeIf { it.exists() }?.readText()

    fun clear(context: Context) { File(context.filesDir, FILE).delete() }
}

private object BuildConfigLite {
    fun version(context: Context): String =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?"
}
