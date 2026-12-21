package com.askai.mam

/**
 * Nhân vật của Măm: đổi hình, cách gom món và âm thanh.
 * (Tính cách – Persona – là chuyện khác: đổi lời thoại và câu hỏi.)
 */
data class Hero(
    val id: String,
    val emoji: String,
    val name: String,
    /** Cách gom, hiện trên thẻ chọn. */
    val skill: String,
    val desc: String,
    val style: Style,
    /** Chữ bay lên khi gom xong. */
    val shout: List<String>,
    /** Trang phục vẽ lên thân Măm. */
    val look: Look = Look(),
) {
    val isCustom get() = id == CUSTOM

    /**
     * Bộ trang phục ghép từ từng món (Xưởng nhân vật dùng lại đúng các món của nhân vật có sẵn).
     * @param tool dụng cụ gom hiện trên người (vợt, lưới, tay ôm, hố đen); null = không cầm gì.
     * @param hat mũ/tóc: "", bun, nonla, pigtails, crown, wizard, cloud (mây giông).
     * @param face mặt: "", glasses, beard, sunglasses, glow.
     * @param body bảng màu thân (xem [BODIES]).
     * @param eyes kiểu mắt: "" (tròn), smile, star, heart.
     * @param photo dùng hình riêng của Măm (ảnh người thân, thú cưng…) thay cho thân vẽ.
     */
    data class Look(
        val tool: Style? = null,
        val hat: String = "",
        val face: String = "",
        val body: String = "coral",
        val eyes: String = "",
        val photo: Boolean = false,
        val chubby: Boolean = false,
    ) {
        val isPlain get() = tool == null && hat == "" && face == "" && body == "coral" && eyes == ""
        /** Có vật cao trên đầu: thu nhỏ thân để chừa chỗ. */
        val tallHat get() = hat == "nonla" || hat == "wizard" || hat == "crown" || hat == "cloud" || hat == "droplet" || hat == "flame" || hat == "leaf" || hat == "rocks" || hat == "halo" || hat == "moon"
    }

    class Body(val id: String, val label: String, val light: String, val dark: String)

    enum class Style {
        /** Măm: thả lên món nào ăn món đó. */
        CHOMP,
        /** Bà Tư cầm vợt: lướt qua món nào, dừng một chút là vợt đập "bốp" lấy món đó. */
        SWAT,
        /** Ông Ba quăng lưới: kéo vẽ một vòng quanh thứ muốn lấy, lưới quây gọn cả vùng. */
        NET,
        /** Bé Mũm: dang tay ôm trọn cả cụm (cả bài viết, cả chuỗi tin nhắn). */
        HUG,
        /** Hắc Tinh: thả xuống là hố đen hút sạch cả màn hình. */
        GRAVITY,
        /** Lôi Cầu: thả lên một món, sét giật lan dây chuyền sang các món kề bên rồi kéo hết về. */
        ZAP,
        /** Thuỷ Cầu: thả xuống là lốc xoáy nước cuốn sạch mọi thứ từ chỗ thả xuống đáy màn hình. */
        WATER,
        /** Hoả Cầu: thả lên món nào là lửa bén từ dưới lên, đốt thành tàn tro + khói bay lên rồi hít vào. */
        FIRE,
        /** Phong Cầu: thả xuống là gió lốc cuốn mọi thứ từ chỗ thả lên tới đỉnh màn hình (lá bay, mắt lốc sáng rực). */
        WIND,
        /** Thổ Cầu: thả lên món nào là đất rung nứt, món đó hoá đá vỡ thành từng tảng lăn về miệng. */
        EARTH,
        /** Quang Cầu: luồng sáng chiếu xuống, món đó rực lên rồi tan thành hạt sáng bay vào miệng. */
        LIGHT,
        /** Ám Cầu: vũng bóng tối loang ra, xúc tu kéo món đó chìm xuống rồi hoá khói tím bay vào miệng. */
        DARK,
    }

    companion object {
        const val MAM = "mam"
        const val GRANNY = "granny"
        const val GRANDPA = "grandpa"
        const val CHUBBY = "chubby"
        const val GRAVITY = "gravity"
        const val ZAP = "zap"
        const val WATER = "water"
        const val FIRE = "fire"
        const val WIND = "wind"
        const val EARTH = "earth"
        const val LIGHT = "light"
        const val DARK = "dark"
        /** Nhân vật tự tạo trong Xưởng. */
        const val CUSTOM = "custom"

        val BODIES = listOf(
            Body("coral", tr("Cam Măm"), "#FFA07F", "#F2603D"),
            Body("peach", tr("Đào"), "#FFB49A", "#E8705A"),
            Body("pink", tr("Hồng"), "#FFB3C7", "#F2678F"),
            Body("purple", tr("Tím"), "#A58BFF", "#3B2490"),
            Body("mint", tr("Bạc hà"), "#A6EFCF", "#28A06E"),
            Body("sky", tr("Trời"), "#A9D8FF", "#2F78D6"),
            Body("lemon", "Chanh", "#FFE58F", "#E0A214"),
            Body("night", tr("Đêm"), "#7C8194", "#22242E"),
            Body("storm", tr("Bão điện"), "#8FE9FF", "#1F5FD0"),
            Body("ocean", tr("Biển"), "#8AF2E8", "#0B87A8"),
            Body("fire", tr("Lửa"), "#FFD45C", "#D9261C"),
            Body("breeze", tr("Gió"), "#DDF8E8", "#3E9C8F"),
            Body("earth", tr("Đất"), "#EBC48C", "#7E4F24"),
            Body("light", tr("Ánh sáng"), "#FFF8D6", "#F0B020"),
            Body("shadow", tr("Bóng tối"), "#8A72BC", "#1A1030"),
        )
        fun body(id: String) = BODIES.firstOrNull { it.id == id } ?: BODIES.first()

        val ALL = listOf(
            Hero(MAM, "😋", tr("Măm"), tr("Đớp từng món"),
                tr("Thả lên hình hay tin nhắn nào là Măm đớp món đó."),
                Style.CHOMP, listOf(tr("Măm măm!"), tr("Ngon quá!"), "Nom nom!")),
            Hero(GRANNY, "👵", tr("Bà Tư cầm vợt"), tr("Vợt nhanh từng món"),
                tr("Lướt qua món nào, dừng nửa giây là bà vợt \"bốp\" một phát. Lướt tiếp lấy món sau, nhanh gấp đôi Măm."),
                Style.SWAT, listOf(tr("Bốp!"), tr("Trúng rồi!"), tr("Chạy đâu cho thoát!")),
                Look(tool = Style.SWAT, hat = "bun", face = "glasses", body = "peach")),
            Hero(GRANDPA, "👴", tr("Ông Ba quăng lưới"), tr("Vẽ vòng quây lưới"),
                tr("Kéo ông đi một vòng quanh thứ muốn lấy: ông quăng lưới quây gọn cả vùng đó, kể cả nhiều món một lúc."),
                Style.NET, listOf(tr("Dính lưới!"), tr("Mẻ lưới đầy!"), tr("Kéo lưới nào!")),
                Look(tool = Style.NET, hat = "nonla", face = "beard")),
            Hero(CHUBBY, "🧸", tr("Bé Mũm ôm chữ"), tr("Ôm trọn cả bài"),
                tr("Thả bé lên một bài viết hay chuỗi tin nhắn: bé dang tay ôm trọn cả cụm, không sót chữ nào."),
                Style.HUG, listOf(tr("Ôm hết!"), tr("Của Mũm hết!"), tr("Măm măm cả bài!")),
                Look(tool = Style.HUG, hat = "pigtails", body = "pink", chubby = true)),
            Hero(GRAVITY, "🌀", tr("Hắc Tinh"), tr("Hố đen hút cả màn hình"),
                tr("Thả xuống chỗ nào cũng được: Hắc Tinh mở hố đen, đẩy rung cả màn hình rồi hút sạch mọi thứ đang hiện vào bụng."),
                Style.GRAVITY, listOf(tr("Vạn vật quy về!"), tr("Hút!"), tr("Không gì thoát được!")),
                Look(tool = Style.GRAVITY, face = "glow", body = "purple")),
            Hero(ZAP, "⚡", tr("Lôi Cầu"), tr("Sét giật dây chuyền"),
                tr("Thả lên một tin nhắn hay một tấm hình: sét đánh xuống rồi giật lan sang các món kề trên dưới, kéo cả chuỗi (tối đa 5 món) về một lượt."),
                Style.ZAP, listOf(tr("Rẹt rẹt!"), tr("Sét đánh!"), tr("Giật tê tê!")),
                Look(tool = Style.ZAP, hat = "cloud", body = "storm")),
            Hero(WATER, "🌊", tr("Thuỷ Cầu"), tr("Lốc xoáy nước"),
                tr("Thả xuống chỗ nào: một cột lốc xoáy nước nổi lên, cuốn tung mọi chữ và hình từ chỗ đó xuống đáy màn hình vào tâm lốc. Rất hợp để lấy loạt tin nhắn mới nhất trong một đoạn chat."),
                Style.WATER, listOf(tr("Ào ào!"), tr("Cuốn trôi!"), tr("Sóng tới rồi!")),
                Look(tool = Style.WATER, hat = "droplet", body = "ocean")),
            Hero(FIRE, "🔥", tr("Hoả Cầu"), tr("Thiêu thành tro"),
                tr("Thả lên tin nhắn hay tấm hình nào là lửa bén từ dưới lên, thiêu món đó thành tàn tro và khói bay lên cho Hoả Cầu hít vào. Giữ yên trên món ~1 giây để đốt liên hoàn."),
                Style.FIRE, listOf(tr("Cháy đi!"), tr("Thiêu rụi!"), tr("Nóng quá trời!")),
                Look(tool = Style.FIRE, hat = "flame", body = "fire")),
            Hero(WIND, "🌪️", tr("Phong Cầu"), tr("Gió lốc cuốn lên"),
                tr("Thả xuống chỗ nào: cơn gió quét qua cuốn lá bay, lốc xoáy nổi lên với đôi mắt sáng rực rồi hút sạch mọi chữ và hình từ chỗ đó lên tới đỉnh màn hình. Hợp để lấy các tin nhắn cũ phía trên."),
                Style.WIND, listOf(tr("Vù vù!"), tr("Cuốn bay hết!"), tr("Gió nổi rồi!")),
                Look(tool = Style.WIND, hat = "leaf", body = "breeze")),
            Hero(EARTH, "⛰️", tr("Thổ Cầu"), tr("Hoá đá vỡ vụn"),
                tr("Thả lên tin nhắn hay tấm hình nào là đất rung chuyển, nứt toác: món đó hoá đá rồi vỡ thành từng tảng lăn ầm ầm về miệng Thổ Cầu. Giữ yên trên món ~1 giây để đập liên hoàn."),
                Style.EARTH, listOf(tr("Ầm ầm!"), tr("Vỡ vụn!"), tr("Đất rung chuyển!")),
                Look(tool = Style.EARTH, hat = "rocks", body = "earth")),
            Hero(LIGHT, "☀️", tr("Quang Cầu"), tr("Tan thành ánh sáng"),
                tr("Thả lên món nào là một luồng sáng chiếu xuống: món đó rực lên rồi tan thành muôn hạt sáng lấp lánh bay vào Quang Cầu. Giữ yên trên món ~1 giây để chiếu liên hoàn."),
                Style.LIGHT, listOf(tr("Loá mắt!"), tr("Toả sáng!"), tr("Lấp lánh!")),
                Look(tool = Style.LIGHT, hat = "halo", body = "light")),
            Hero(DARK, "🌑", tr("Ám Cầu"), tr("Bóng tối nuốt chửng"),
                tr("Thả lên món nào là vũng bóng tối loang ra, xúc tu đen trườn lên quấn lấy món đó, kéo chìm xuống rồi hoá làn khói tím bay vào Ám Cầu. Giữ yên trên món ~1 giây để nuốt liên hoàn."),
                Style.DARK, listOf(tr("Nuốt chửng!"), tr("Chìm vào bóng tối!"), tr("Hư không!")),
                Look(tool = Style.DARK, hat = "moon", body = "shadow")),
        )

        fun byId(id: String?) = ALL.firstOrNull { it.id == id } ?: ALL.first()

        /** Như [byId] nhưng hiểu cả nhân vật tự tạo. */
        fun resolve(ctx: android.content.Context, id: String?) = if (id == CUSTOM) Studio.hero(ctx) else byId(id)
    }
}
