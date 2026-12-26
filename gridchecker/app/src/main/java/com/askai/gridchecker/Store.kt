package com.askai.gridchecker

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Lưu các bức tường và loại đồ dán đang chọn ngay trên máy. */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("gridchecker", Context.MODE_PRIVATE)

    /** Máy này đã thử và không dùng được ARCore. */
    var noAr: Boolean
        get() = prefs.getBoolean("no_ar", false)
        set(v) = prefs.edit().putBoolean("no_ar", v).apply()

    /** Độ cao của máy so với sàn khi cầm ngang mắt, mét. 0 = chưa hỏi. */
    var eyeHeight: Float
        get() = prefs.getFloat("eye_height", 0f)
        set(v) = prefs.edit().putFloat("eye_height", v).apply()

    /** Độ lệch nghiêng của camera, radian. */
    var tilt: Float
        get() = prefs.getFloat("tilt", 0f)
        set(v) = prefs.edit().putFloat("tilt", v).apply()

    /** Độ cao máy suy từ chiều cao người đo, làm mốc cho mỗi lần chỉnh chuẩn. */
    var bodyEye: Float
        get() = prefs.getFloat("body_eye", eyeHeight)
        set(v) = prefs.edit().putFloat("body_eye", v).apply()

    var calibrated: Boolean
        get() = prefs.getBoolean("calibrated", false)
        set(v) = prefs.edit().putBoolean("calibrated", v).apply()

    var walls: List<Wall>
        get() = runCatching {
            val a = JSONArray(prefs.getString("walls", "[]"))
            (0 until a.length()).map { Wall.fromJson(a.getJSONObject(it)) }
        }.getOrDefault(emptyList())
        set(v) = prefs.edit().putString("walls", JSONArray().also { a -> v.forEach { a.put(it.toJson()) } }.toString()).apply()

    var material: Material
        get() = runCatching { Material.fromJson(JSONObject(prefs.getString("material", "")!!)) }
            .getOrDefault(Material(Kind.TILE, 70.0, 77.0, 10))
        set(v) = prefs.edit().putString("material", v.toJson().toString()).apply()
}
