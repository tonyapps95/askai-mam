package com.askai.mam

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Xưởng nhân vật: nhân vật do người dùng tự thiết kế (tên, biểu tượng, cách gom, màu thân, mũ/tóc,
 * mặt, mắt, ảnh riêng, câu thoại). Thiết kế và xem thử miễn phí; dùng trên màn hình cần mua gói "studio".
 * Lưu trong SharedPreferences dạng JSON; Măm và màn cài đặt chạy chung tiến trình nên dùng chung bộ nhớ đệm.
 */
object Studio {
    private const val KEY = "studio_hero"
    @Volatile private var cache: Hero? = null

    val DEFAULT = Hero(
        Hero.CUSTOM, "🎨", "Nhân vật của tôi", "Tự thiết kế",
        "Nhân vật do bạn tự tạo: chọn ảnh, cách gom, mũ, mặt và câu thoại.",
        Hero.Style.HUG, listOf("Của tui hết!", "Măm măm!", "Gom sạch!"),
        Hero.Look(tool = Hero.Style.HUG, hat = "crown", body = "mint", eyes = "star"),
    )

    val STYLES = listOf(
        Hero.Style.CHOMP to "😋 Đớp",
        Hero.Style.SWAT to "🏸 Vợt",
        Hero.Style.NET to "🎣 Lưới",
        Hero.Style.HUG to "🤗 Ôm",
        Hero.Style.GRAVITY to "🌀 Hố đen",
        Hero.Style.ZAP to "⚡ Sét",
        Hero.Style.WATER to "🌊 Nước",
        Hero.Style.FIRE to "🔥 Lửa",
        Hero.Style.WIND to "🌪️ Gió",
        Hero.Style.EARTH to "🪨 Đá",
        Hero.Style.LIGHT to "☀️ Ánh sáng",
        Hero.Style.DARK to "🌑 Bóng tối",
    )
    val HATS = listOf("" to "Không", "crown" to "👑 Vương miện", "nonla" to "🎋 Nón lá", "wizard" to "🧙 Mũ phù thuỷ",
        "bun" to "👵 Tóc búi", "pigtails" to "🎀 Bím tóc", "cloud" to "⛈️ Mây giông", "droplet" to "💧 Giọt nước", "flame" to "🔥 Tóc lửa", "leaf" to "🍃 Mầm lá",
        "rocks" to "🪨 Đá chồng", "halo" to "😇 Hào quang", "moon" to "🌙 Trăng khuyết")
    val FACES = listOf("" to "Không", "glasses" to "👓 Kính tròn", "sunglasses" to "🕶️ Kính râm", "beard" to "🧔 Râu bạc", "glow" to "✨ Mắt phát sáng")
    val EYES = listOf("" to "● Tròn xoe", "smile" to "^^ Cười tít", "star" to "⭐ Long lanh", "heart" to "💗 Mắt tim")
    val EMOJIS = listOf("🎨", "🐱", "🐶", "👩", "👨", "👧", "👦", "👵", "👴", "🦸", "🐼", "🐰", "🤖", "👻", "🐉")

    fun skillOf(style: Hero.Style) = when (style) {
        Hero.Style.CHOMP -> "Đớp từng món"
        Hero.Style.SWAT -> "Vợt nhanh từng món"
        Hero.Style.NET -> "Vẽ vòng quây lưới"
        Hero.Style.HUG -> "Ôm trọn cả bài"
        Hero.Style.GRAVITY -> "Hố đen hút cả màn hình"
        Hero.Style.ZAP -> "Sét giật dây chuyền"
        Hero.Style.WATER -> "Lốc xoáy nước cuốn trôi"
        Hero.Style.FIRE -> "Thiêu thành tro"
        Hero.Style.WIND -> "Gió lốc cuốn lên"
        Hero.Style.EARTH -> "Hoá đá vỡ vụn"
        Hero.Style.LIGHT -> "Tan thành ánh sáng"
        Hero.Style.DARK -> "Bóng tối nuốt chửng"
    }

    /** Thiết kế đã lưu (hoặc mẫu gợi ý nếu chưa thiết kế lần nào). */
    fun hero(ctx: Context): Hero = cache ?: load(ctx).also { cache = it }

    fun hasDesign(ctx: Context) = Prefs(ctx).sp.contains(KEY)

    private fun load(ctx: Context): Hero {
        val raw = Prefs(ctx).sp.getString(KEY, null) ?: return DEFAULT
        val h = runCatching { fromJson(JSONObject(raw)) }.getOrDefault(DEFAULT)
        if (h.look.photo) StudioPhoto.migrateFrom(ctx, Avatar)
        return h
    }

    fun save(ctx: Context, h: Hero) {
        cache = h
        Prefs(ctx).sp.edit().putString(KEY, toJson(h).toString()).apply()
    }

    /** Ghép nhân vật từ các lựa chọn trong Xưởng. */
    fun build(name: String, emoji: String, style: Hero.Style, look: Hero.Look, shout: List<String>) = Hero(
        Hero.CUSTOM, emoji, name.trim().ifBlank { DEFAULT.name }.take(24), skillOf(style),
        "Nhân vật do bạn tự tạo · ${skillOf(style).lowercase()}.",
        style, shout.map { it.trim().take(30) }.filter { it.isNotEmpty() }.ifEmpty { listOf("Măm măm!") },
        look,
    )

    private fun toJson(h: Hero) = JSONObject().apply {
        put("name", h.name); put("emoji", h.emoji); put("style", h.style.name)
        put("shout", JSONArray(h.shout))
        val l = h.look
        put("tool", l.tool != null); put("hat", l.hat); put("face", l.face); put("body", l.body)
        put("eyes", l.eyes); put("photo", l.photo)
    }

    private fun fromJson(o: JSONObject): Hero {
        val style = runCatching { Hero.Style.valueOf(o.getString("style")) }.getOrDefault(Hero.Style.HUG)
        val shout = o.optJSONArray("shout")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: DEFAULT.shout
        val look = Hero.Look(
            tool = if (o.optBoolean("tool", true)) style else null,
            hat = o.optString("hat"), face = o.optString("face"), body = o.optString("body", "coral"),
            eyes = o.optString("eyes"), photo = o.optBoolean("photo"),
        )
        return build(o.optString("name"), o.optString("emoji", "🎨"), style, look, shout)
    }
}
