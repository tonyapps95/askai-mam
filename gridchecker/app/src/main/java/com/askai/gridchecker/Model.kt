package com.askai.gridchecker

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/** Cửa / cửa sổ trên tường. Đơn vị mét, x tính từ mép trái, y tính từ sàn. */
data class Opening(val x: Double, val y: Double, val w: Double, val h: Double)

/** Một bức tường, đơn vị mét. */
data class Wall(val name: String, val w: Double, val h: Double, val openings: List<Opening> = emptyList()) {
    val gross get() = w * h
    /** Diện tích cần dán. Các ô cửa chồng lên nhau chỉ trừ một lần. */
    val net get() = gross - Calc.unionArea(openings, w, h)

    fun toJson(): JSONObject = JSONObject().put("name", name).put("w", w).put("h", h)
        .put("openings", JSONArray().also { a ->
            openings.forEach { a.put(JSONObject().put("x", it.x).put("y", it.y).put("w", it.w).put("h", it.h)) }
        })

    companion object {
        fun fromJson(o: JSONObject): Wall {
            val a = o.optJSONArray("openings") ?: JSONArray()
            return Wall(o.getString("name"), o.getDouble("w"), o.getDouble("h"), (0 until a.length()).map {
                val p = a.getJSONObject(it)
                Opening(p.getDouble("x"), p.getDouble("y"), p.getDouble("w"), p.getDouble("h"))
            })
        }
    }
}

enum class Kind { TILE, ROLL }

/** Loại đồ dán. Với cuộn: w là khổ, h là chiều dài cuộn. Đơn vị cm. */
data class Material(
    val kind: Kind, val w: Double, val h: Double,
    /** Dự phòng cắt hỏng, %. */
    val spare: Int,
    /** Giá một miếng / cuộn, 0 = không tính tiền. */
    val price: Long = 0,
) {
    val unit get() = if (kind == Kind.TILE) "miếng" else "cuộn"

    fun toJson(): JSONObject = JSONObject().put("kind", kind.name).put("w", w).put("h", h).put("spare", spare).put("price", price)

    companion object {
        fun fromJson(o: JSONObject) = Material(
            Kind.valueOf(o.getString("kind")), o.getDouble("w"), o.getDouble("h"), o.getInt("spare"), o.getLong("price"))
    }
}

object Fmt {
    private val vi = Locale("vi", "VN")
    const val YARDS_PER_METER = 1.0936133

    fun num(v: Double, digits: Int = 2): String = String.format(vi, "%.${digits}f", v)
    fun m(v: Double) = "${num(v)} m"
    fun yd(v: Double) = "${num(v * YARDS_PER_METER)} yd"
    fun both(v: Double) = "${m(v)} · ${yd(v)}"
    fun money(v: Long): String = String.format(vi, "%,d ₫", v)
    /** Số gọn cho ô nhập: 70 thay vì 70,00. */
    fun input(v: Double): String = num(v).trimEnd('0').trimEnd(',')
    /** Nhận cả "2,5" lẫn "2.5". */
    fun parse(s: String): Double? = s.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }
}
