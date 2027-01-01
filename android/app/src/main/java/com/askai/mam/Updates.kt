package com.askai.mam

import android.app.Activity
import android.app.AlertDialog
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent

/**
 * Báo người dùng khi có bản mới:
 * - Măm đang trực mà CH Play có bản mới → 1 thông báo "Măm có bản mới" (mỗi bản 1 lần).
 * - Mở app → màn tải bản mới của Google Play (từ chối thì 3 ngày sau mới hỏi lại); tải xong → "Khởi động lại".
 * - Mở app lần đầu sau khi cập nhật → hộp "Có gì mới" (lấy từ [NOTES]).
 */
object Updates {
    /** Ghi chú từng bản, mới nhất lên đầu. Thêm 1 dòng mỗi lần ra bản (chữ Việt, thêm bản tiếng Anh vào En.kt). */
    private val NOTES = listOf(
        44 to listOf(
            "📝 Nút \"Chỉ gửi chữ\" ngay trên bảng hỏi: tô màu khi đang bật, bấm lần nữa để trả lại ảnh.",
        ),
        43 to listOf(
            "📝 Chế độ mới \"Chỉ gửi chữ\" (thẻ Hỏi AI): Măm đọc chữ rồi gửi dạng chữ, đỡ tốn lượt gửi ảnh của bản AI miễn phí.",
        ),
        42 to listOf(
            "⌨️ Gõ câu hỏi không còn bị bàn phím che: bảng tự thu gọn, ô nhập nằm ngay trên bàn phím.",
            "🔍 Chạm vào món đã ăn để xem to. Muốn bỏ món thì bấm dấu ✕ hoặc nút \"Bỏ món này\".",
        ),
        41 to listOf(
            "🏠 Trang chủ mới: 3 bước cách dùng nối nhau bằng mũi tên, mẹo xếp gọn 2 cột.",
        ),
        39 to listOf(
            "✨ Linh vật giờ mang tên Glimmo, trùng tên app. Thích tên khác thì chạm vào lời chào ở trang chủ để đổi.",
            "✏️ Chạm vào lời chào ở trang chủ để đặt tên cho linh vật.",
            "😤 Chiến thần combat cay hơn hẳn: 5 kiểu đáp trả, từ \"đốt nhà\" tới một câu chốt hạ.",
            "🕵️ Thám tử chấm độ tin cậy % và chỉ cách tự kiểm tra; Gia sư ra thêm bài luyện tập.",
        ),
        38 to listOf(
            "✨ App có tên mới: Glimmo – người bạn trên màn hình của bạn.",
            "🏷️ Tự đặt tên cho linh vật: vào Nhân vật → Hình của Măm → Tên của bé.",
            "🪶 App nhẹ hơn gần 3 lần, tải về nhanh hơn.",
            "🤖 Câu hỏi gửi AI rõ ràng, chi tiết hơn nên AI trả lời đúng ý hơn.",
        ),
        37 to listOf(
            "🎁 Đang thử nghiệm: mọi nhân vật và hiệu ứng tạm thời miễn phí.",
            "🐱 Ảnh thú cưng làm hình Măm vẫn mặc trang phục nhân vật, ảnh nào cũng tách nền + há miệng được.",
            "⚡ Măm nhẹ hơn, đỡ giật khi trực màn hình; ô Cài đặt nhanh đã chạy.",
            "📱 Nút bấm không còn bị thanh điều hướng che (Android 15+).",
        ),
    )
    private const val CHANNEL = "mam_update"
    private const val NOTIF_ID = 42
    private const val DAY = 24 * 3600_000L

    /** Gọi từ dịch vụ Măm: có bản mới thì đăng thông báo (mỗi bản 1 lần). */
    fun notifyIfNew(ctx: Context) {
        PlayUpdate.available(ctx) { code ->
            val sp = Prefs(ctx).sp
            if (code <= sp.getInt("upd_notified", 0)) return@available
            sp.edit().putInt("upd_notified", code).apply()
            val nm = ctx.getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL) == null)
                nm.createNotificationChannel(NotificationChannel(CHANNEL, tr("Bản cập nhật"), NotificationManager.IMPORTANCE_DEFAULT))
            val open = PendingIntent.getActivity(ctx, 5,
                Intent(ctx, MainActivity::class.java).putExtra(EXTRA_UPDATE, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val n = Notification.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_tile)
                .setContentTitle(tr("Măm có bản mới 🎉"))
                .setContentText(tr("Chạm để cập nhật, chỉ mất vài giây."))
                .setContentIntent(open).setAutoCancel(true).build()
            runCatching { nm.notify(NOTIF_ID, n) }
        }
    }

    const val EXTRA_UPDATE = "mam_update"

    /** Gọi khi mở màn chính. [force] = mở từ thông báo (hỏi luôn, không chờ 3 ngày). */
    fun onOpen(a: Activity, force: Boolean) {
        val sp = Prefs(a).sp
        PlayUpdate.start(a, ask = { code ->
            val last = sp.getLong("upd_asked_at", 0)
            val ok = force || code != sp.getInt("upd_asked_code", 0) || System.currentTimeMillis() - last > 3 * DAY
            if (ok) sp.edit().putInt("upd_asked_code", code).putLong("upd_asked_at", System.currentTimeMillis()).apply()
            ok
        }, onDownloaded = { if (!a.isFinishing) restartDialog(a) })
        showWhatsNew(a)
    }

    private fun restartDialog(a: Activity) {
        AlertDialog.Builder(a)
            .setTitle(tr("Bản mới đã tải xong ✓"))
            .setMessage(tr("Khởi động lại app để dùng bản mới nhé. Măm sẽ quay lại ngay."))
            .setPositiveButton(tr("Khởi động lại")) { _, _ -> PlayUpdate.complete(a) }
            .setNegativeButton(tr("Để sau"), null)
            .show()
    }

    /** Hộp "Có gì mới" một lần sau mỗi lần cập nhật (cài mới thì không hiện). */
    private fun showWhatsNew(a: Activity) {
        val sp = Prefs(a).sp
        val now = BuildConfig.VERSION_CODE
        val seen = sp.getInt("whats_new_seen", 0)
        if (seen >= now) return
        sp.edit().putInt("whats_new_seen", now).apply()
        val info = runCatching { a.packageManager.getPackageInfo(a.packageName, 0) }.getOrNull() ?: return
        val updated = seen > 0 || info.firstInstallTime != info.lastUpdateTime
        if (!updated) return
        val lines = NOTES.filter { it.first in (seen + 1)..now }.flatMap { it.second }.ifEmpty { return }
        AlertDialog.Builder(a)
            .setTitle(trf("Có gì mới ở bản {0} ✨", BuildConfig.VERSION_NAME))
            .setMessage(lines.joinToString("\n\n") { tr(it) })
            .setPositiveButton(tr("Tuyệt!"), null)
            .show()
    }
}
