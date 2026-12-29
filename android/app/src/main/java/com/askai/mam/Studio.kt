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
        Hero.CUSTOM, "🎨", tr("Nhân vật của tôi"), tr("Tự thiết kế"),
        tr("Nhân vật do bạn tự tạo: chọn ảnh, cách gom, mũ, mặt và câu thoại."),
        Hero.Style.HUG, listOf(tr("Của tui hết!"), tr("Măm măm!"), tr("Gom sạch!")),
        Hero.Look(tool = Hero.Style.HUG, hat = "crown", body = "mint", eyes = "star"),
    )

    val STYLES = listOf(
        Hero.Style.CHOMP to tr("😋 Đớp"),
        Hero.Style.SWAT to tr("🏸 Vợt"),
        Hero.Style.NET to tr("🎣 Lưới"),
        Hero.Style.HUG to tr("🤗 Ôm"),
        Hero.Style.GRAVITY to tr("🌀 Hố đen"),
        Hero.Style.ZAP to tr("⚡ Sét"),
        Hero.Style.WATER to tr("🌊 Nước"),
        Hero.Style.FIRE to tr("🔥 Lửa"),
        Hero.Style.WIND to tr("🌪️ Gió"),
        Hero.Style.EARTH to tr("⛰️ Đá"),
        Hero.Style.LIGHT to tr("☀️ Ánh sáng"),
        Hero.Style.DARK to tr("🌑 Bóng tối"),
    )
    val HATS = listOf("" to tr("Không"), "crown" to tr("👑 Vương miện"), "nonla" to tr("🎋 Nón lá"), "wizard" to tr("🧙 Mũ phù thuỷ"),
        "bun" to tr("👵 Tóc búi"), "pigtails" to tr("🎀 Bím tóc"), "cloud" to tr("⛈️ Mây giông"), "droplet" to tr("💧 Giọt nước"), "flame" to tr("🔥 Tóc lửa"), "leaf" to tr("🍃 Mầm lá"),
        "rocks" to tr("⛰️ Đá chồng"), "halo" to tr("😇 Hào quang"), "moon" to tr("🌙 Trăng khuyết"))
    val FACES = listOf("" to tr("Không"), "glasses" to tr("👓 Kính tròn"), "sunglasses" to tr("🕶️ Kính râm"), "beard" to tr("🧔 Râu bạc"), "glow" to tr("✨ Mắt phát sáng"))
    val EYES = listOf("" to tr("● Tròn xoe"), "smile" to tr("^^ Cười tít"), "star" to "⭐ Long lanh", "heart" to tr("💗 Mắt tim"))
    val EMOJIS = listOf("🎨", "🐱", "🐶", "👩", "👨", "👧", "👦", "👵", "👴", "🦸", "🐼", "🐰", "🤖", "👻", "🐉")

    fun skillOf(style: Hero.Style) = when (style) {
        Hero.Style.CHOMP -> tr("Đớp từng món")
        Hero.Style.SWAT -> tr("Vợt nhanh từng món")
        Hero.Style.NET -> tr("Vẽ vòng quây lưới")
        Hero.Style.HUG -> tr("Ôm trọn cả bài")
        Hero.Style.GRAVITY -> tr("Hố đen hút cả màn hình")
        Hero.Style.ZAP -> tr("Sét giật dây chuyền")
        Hero.Style.WATER -> tr("Lốc xoáy nước cuốn trôi")
        Hero.Style.FIRE -> tr("Thiêu thành tro")
        Hero.Style.WIND -> tr("Gió lốc cuốn lên")
        Hero.Style.EARTH -> tr("Hoá đá vỡ vụn")
        Hero.Style.LIGHT -> tr("Tan thành ánh sáng")
        Hero.Style.DARK -> tr("Bóng tối nuốt chửng")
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
        trf("Nhân vật do bạn tự tạo · {0}.", skillOf(style).lowercase()),
        style, shout.map { it.trim().take(30) }.filter { it.isNotEmpty() }.ifEmpty { listOf(tr("Măm măm!")) },
        look,
    )

    /** Chuỗi đại diện thiết kế, để biết người dùng đã đổi gì chưa. */
    fun key(h: Hero) = toJson(h).toString()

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
