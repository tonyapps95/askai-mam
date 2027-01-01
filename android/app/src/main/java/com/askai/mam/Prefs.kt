package com.askai.mam

import android.content.Context

class Prefs(context: Context) {
    val sp: android.content.SharedPreferences = context.getSharedPreferences("mam", Context.MODE_PRIVATE)

    /** Bong bóng Măm đang hiện hay đang ẩn (dịch vụ Trợ năng vẫn chạy). */
    var mamVisible: Boolean
        get() = sp.getBoolean(KEY_VISIBLE, true)
        set(v) = sp.edit().putBoolean(KEY_VISIBLE, v).apply()

    companion object {
        const val KEY_VISIBLE = "mam_visible"
        /** Kiểu ăn của hình riêng: STYLE_JAW (há miệng thật), STYLE_WHOLE (nguyên hình), STYLE_WEDGE (khoét nêm). */
        const val KEY_AVATAR_STYLE = "avatar_style"
        const val STYLE_JAW = "jaw"
        const val STYLE_WHOLE = "whole"
        const val STYLE_WEDGE = "wedge"

        /** Dịch vụ Trợ năng của Măm đã được bật trong Cài đặt chưa. */
        fun isServiceOn(context: Context): Boolean {
            val enabled = android.provider.Settings.Secure.getString(
                context.contentResolver, android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            val me = android.content.ComponentName(context, MamService::class.java)
            return enabled.split(':').any { android.content.ComponentName.unflattenFromString(it) == me }
        }
    }

    var apiKey: String
        get() = sp.getString("api_key", "") ?: ""
        set(v) = sp.edit().putString("api_key", v.trim()).apply()

    var answerModel: String
        get() = sp.getString("answer_model", ClaudeClient.ANSWER_MODELS.keys.first())!!
        set(v) = sp.edit().putString("answer_model", v).apply()

    /** true: dùng Claude API (trả lời ngay trên màn hình). false: mở app AI miễn phí. */
    var useApi: Boolean
        get() = BuildConfig.HAS_API && sp.getBoolean("use_api", false)
        set(v) = sp.edit().putBoolean("use_api", v).apply()

    /** App AI đã chọn lần trước ở chế độ miễn phí. */
    var freeApp: String
        get() = sp.getString("free_app", "") ?: ""
        set(v) = sp.edit().putString("free_app", v).apply()

    /** Đã xem lời nhắc lần đầu ("Kéo mình thả lên hình hoặc chữ nhé!") chưa. */
    var coachDone: Boolean
        get() = sp.getBoolean("coach_done", false)
        set(v) = sp.edit().putBoolean("coach_done", v).apply()

    var avatarStyle: String
        get() = sp.getString(KEY_AVATAR_STYLE, STYLE_WHOLE) ?: STYLE_WHOLE
        set(v) = sp.edit().putString(KEY_AVATAR_STYLE, v).apply()

    /** Tính cách của Măm (Persona.id). */
    var persona: String
        get() = sp.getString("persona", Persona.CUTE) ?: Persona.CUTE
        set(v) = sp.edit().putString("persona", v).apply()

    /** Nhân vật đang dùng (Hero.id). */
    var hero: String
        get() = sp.getString("hero", Hero.MAM) ?: Hero.MAM
        set(v) = sp.edit().putString("hero", v).apply()

    /** Bật âm thanh hiệu ứng khi gom món. */
    /** 📝 Chỉ gửi chữ: đọc chữ trong vùng Măm ăn rồi gửi dạng chữ, không gửi ảnh. */
    var textOnly: Boolean
        get() = sp.getBoolean("text_only", false)
        set(v) = sp.edit().putBoolean("text_only", v).apply()

    var sound: Boolean
        get() = sp.getBoolean("sound", true)
        set(v) = sp.edit().putBoolean("sound", v).apply()

    /** Bối cảnh chung về người dùng, gửi kèm mọi câu hỏi (tuỳ chọn). */
    var aboutMe: String
        get() = sp.getString("about_me", "") ?: ""
        set(v) = sp.edit().putString("about_me", v).apply()

    /** Cho Măm nổi (không Trợ năng) tự chạy. */
    var overlayOn: Boolean
        get() = sp.getBoolean("overlay_on", true)
        set(v) = sp.edit().putBoolean("overlay_on", v).apply()

    var dockY: Int
        get() = sp.getInt("dock_y", -1)
        set(v) = sp.edit().putInt("dock_y", v).apply()

    var dockLeft: Boolean
        get() = sp.getBoolean("dock_left", false)
        set(v) = sp.edit().putBoolean("dock_left", v).apply()
}
