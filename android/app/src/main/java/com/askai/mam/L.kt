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

    fun init(ctx: Context) { lang = pick(setting(ctx)) }

    fun setting(ctx: Context): String =
        ctx.getSharedPreferences("mam", Context.MODE_PRIVATE).getString("lang", AUTO) ?: AUTO

    fun save(ctx: Context, v: String) {
        ctx.getSharedPreferences("mam", Context.MODE_PRIVATE).edit().putString("lang", v).commit()
    }

    private fun pick(setting: String): String = when (setting) {
        VI, EN -> setting
        else -> if (Locale.getDefault().language == "vi") VI else EN
    }

    fun t(vi: String): String = if (en) En.M[vi] ?: vi else vi
}

fun tr(vi: String): String = L.t(vi)

fun trf(vi: String, vararg args: Any?): String {
    var s = L.t(vi)
    args.forEachIndexed { i, a -> s = s.replace("{$i}", a.toString()) }
    return s
}
