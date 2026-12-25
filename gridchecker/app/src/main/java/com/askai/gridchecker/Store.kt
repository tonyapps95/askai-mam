package com.askai.gridchecker

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Lưu các bức tường và loại đồ dán đang chọn ngay trên máy. */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("gridchecker", Context.MODE_PRIVATE)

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
