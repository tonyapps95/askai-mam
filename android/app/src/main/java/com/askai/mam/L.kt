package com.askai.mam

import android.content.Context
import java.util.Locale

/**
 * App language. Texts are written in Vietnamese in code and wrapped with [tr] / [trf];
 * when the app language is English they are looked up in [En].
 * The language is fixed for the life of the process; changing it restarts the app.
 */
object L {
    const val AUTO = "auto"
    const val VI = "vi"
    const val EN = "en"

    @Volatile var lang: String = pick(AUTO)
        private set

    val en: Boolean get() = lang == EN

    /**
     * Tên linh vật: mặc định "Glimmo" (trùng tên app), người dùng tự đổi được.
     * Chữ trong code vẫn viết "Măm"; mọi chữ qua [tr] tự thay "Măm" bằng tên này.
     */
    const val DEFAULT_NAME = "Glimmo"
    private const val SOURCE = "Măm"
    @Volatile var mascot: String = DEFAULT_NAME
        private set

    fun init(ctx: Context) {
        lang = pick(setting(ctx))
        mascot = mascotName(ctx)
    }

    fun mascotName(ctx: Context): String =
        ctx.getSharedPreferences("mam", Context.MODE_PRIVATE).getString("mascot_name", null)?.trim()?.ifBlank { null } ?: DEFAULT_NAME

    fun saveMascot(ctx: Context, name: String) {
        val n = name.trim().take(MAX_NAME)
        ctx.getSharedPreferences("mam", Context.MODE_PRIVATE).edit().apply {
            if (n.isEmpty() || n == DEFAULT_NAME) remove("mascot_name") else putString("mascot_name", n)
        }.commit()
    }
    const val MAX_NAME = 14

    // "Măm măm!" là tiếng nhai, giữ nguyên.
    private val NAME = Regex("Măm(?! măm)")
    private fun named(s: String): String = if (!s.contains(SOURCE)) s else s.replace(NAME, Regex.escapeReplacement(mascot))

    fun setting(ctx: Context): String =
        ctx.getSharedPreferences("mam", Context.MODE_PRIVATE).getString("lang", AUTO) ?: AUTO

    fun save(ctx: Context, v: String) {
        ctx.getSharedPreferences("mam", Context.MODE_PRIVATE).edit().putString("lang", v).commit()
    }

    private fun pick(setting: String): String = when (setting) {
        VI, EN -> setting
        else -> if (Locale.getDefault().language == "vi") VI else EN
    }

    fun t(vi: String): String = named(if (en) En.M[vi] ?: vi else vi)
}

fun tr(vi: String): String = L.t(vi)

fun trf(vi: String, vararg args: Any?): String {
    var s = L.t(vi)
    args.forEachIndexed { i, a -> s = s.replace("{$i}", a.toString()) }
    return s
}
