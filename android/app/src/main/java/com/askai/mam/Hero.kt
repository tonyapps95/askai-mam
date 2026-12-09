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
            Body("coral", "Cam Măm", "#FFA07F", "#F2603D"),
            Body("peach", "Đào", "#FFB49A", "#E8705A"),
            Body("pink", "Hồng", "#FFB3C7", "#F2678F"),
            Body("purple", "Tím", "#A58BFF", "#3B2490"),
            Body("mint", "Bạc hà", "#A6EFCF", "#28A06E"),
            Body("sky", "Trời", "#A9D8FF", "#2F78D6"),
            Body("lemon", "Chanh", "#FFE58F", "#E0A214"),
            Body("night", "Đêm", "#7C8194", "#22242E"),
            Body("storm", "Bão điện", "#8FE9FF", "#1F5FD0"),
            Body("ocean", "Biển", "#8AF2E8", "#0B87A8"),
            Body("fire", "Lửa", "#FFD45C", "#D9261C"),
            Body("breeze", "Gió", "#DDF8E8", "#3E9C8F"),
            Body("earth", "Đất", "#EBC48C", "#7E4F24"),
            Body("light", "Ánh sáng", "#FFF8D6", "#F0B020"),
            Body("shadow", "Bóng tối", "#8A72BC", "#1A1030"),
        )
        fun body(id: String) = BODIES.firstOrNull { it.id == id } ?: BODIES.first()

        val ALL = listOf(
            Hero(MAM, "😋", "Măm", "Đớp từng món",
                "Thả lên hình hay tin nhắn nào là Măm đớp món đó.",
                Style.CHOMP, listOf("Măm măm!", "Ngon quá!", "Nom nom!")),
            Hero(GRANNY, "👵", "Bà Tư cầm vợt", "Vợt nhanh từng món",
                "Lướt qua món nào, dừng nửa giây là bà vợt \"bốp\" một phát. Lướt tiếp lấy món sau, nhanh gấp đôi Măm.",
                Style.SWAT, listOf("Bốp!", "Trúng rồi!", "Chạy đâu cho thoát!"),
                Look(tool = Style.SWAT, hat = "bun", face = "glasses", body = "peach")),
            Hero(GRANDPA, "👴", "Ông Ba quăng lưới", "Vẽ vòng quây lưới",
                "Kéo ông đi một vòng quanh thứ muốn lấy: ông quăng lưới quây gọn cả vùng đó, kể cả nhiều món một lúc.",
                Style.NET, listOf("Dính lưới!", "Mẻ lưới đầy!", "Kéo lưới nào!"),
                Look(tool = Style.NET, hat = "nonla", face = "beard")),
            Hero(CHUBBY, "🧸", "Bé Mũm ôm chữ", "Ôm trọn cả bài",
                "Thả bé lên một bài viết hay chuỗi tin nhắn: bé dang tay ôm trọn cả cụm, không sót chữ nào.",
                Style.HUG, listOf("Ôm hết!", "Của Mũm hết!", "Măm măm cả bài!"),
                Look(tool = Style.HUG, hat = "pigtails", body = "pink", chubby = true)),
            Hero(GRAVITY, "🌀", "Hắc Tinh", "Hố đen hút cả màn hình",
                "Thả xuống chỗ nào cũng được: Hắc Tinh mở hố đen, đẩy rung cả màn hình rồi hút sạch mọi thứ đang hiện vào bụng.",
                Style.GRAVITY, listOf("Vạn vật quy về!", "Hút!", "Không gì thoát được!"),
                Look(tool = Style.GRAVITY, face = "glow", body = "purple")),
            Hero(ZAP, "⚡", "Lôi Cầu", "Sét giật dây chuyền",
                "Thả lên một tin nhắn hay một tấm hình: sét đánh xuống rồi giật lan sang các món kề trên dưới, kéo cả chuỗi (tối đa 5 món) về một lượt.",
                Style.ZAP, listOf("Rẹt rẹt!", "Sét đánh!", "Giật tê tê!"),
                Look(tool = Style.ZAP, hat = "cloud", body = "storm")),
            Hero(WATER, "🌊", "Thuỷ Cầu", "Lốc xoáy nước",
                "Thả xuống chỗ nào: một cột lốc xoáy nước nổi lên, cuốn tung mọi chữ và hình từ chỗ đó xuống đáy màn hình vào tâm lốc. Rất hợp để lấy loạt tin nhắn mới nhất trong một đoạn chat.",
                Style.WATER, listOf("Ào ào!", "Cuốn trôi!", "Sóng tới rồi!"),
                Look(tool = Style.WATER, hat = "droplet", body = "ocean")),
            Hero(FIRE, "🔥", "Hoả Cầu", "Thiêu thành tro",
                "Thả lên tin nhắn hay tấm hình nào là lửa bén từ dưới lên, thiêu món đó thành tàn tro và khói bay lên cho Hoả Cầu hít vào. Giữ yên trên món ~1 giây để đốt liên hoàn.",
                Style.FIRE, listOf("Cháy đi!", "Thiêu rụi!", "Nóng quá trời!"),
                Look(tool = Style.FIRE, hat = "flame", body = "fire")),
            Hero(WIND, "🌪️", "Phong Cầu", "Gió lốc cuốn lên",
                "Thả xuống chỗ nào: cơn gió quét qua cuốn lá bay, lốc xoáy nổi lên với đôi mắt sáng rực rồi hút sạch mọi chữ và hình từ chỗ đó lên tới đỉnh màn hình. Hợp để lấy các tin nhắn cũ phía trên.",
                Style.WIND, listOf("Vù vù!", "Cuốn bay hết!", "Gió nổi rồi!"),
                Look(tool = Style.WIND, hat = "leaf", body = "breeze")),
            Hero(EARTH, "🪨", "Thổ Cầu", "Hoá đá vỡ vụn",
                "Thả lên tin nhắn hay tấm hình nào là đất rung chuyển, nứt toác: món đó hoá đá rồi vỡ thành từng tảng lăn ầm ầm về miệng Thổ Cầu. Giữ yên trên món ~1 giây để đập liên hoàn.",
                Style.EARTH, listOf("Ầm ầm!", "Vỡ vụn!", "Đất rung chuyển!"),
                Look(tool = Style.EARTH, hat = "rocks", body = "earth")),
            Hero(LIGHT, "☀️", "Quang Cầu", "Tan thành ánh sáng",
                "Thả lên món nào là một luồng sáng chiếu xuống: món đó rực lên rồi tan thành muôn hạt sáng lấp lánh bay vào Quang Cầu. Giữ yên trên món ~1 giây để chiếu liên hoàn.",
                Style.LIGHT, listOf("Loá mắt!", "Toả sáng!", "Lấp lánh!"),
                Look(tool = Style.LIGHT, hat = "halo", body = "light")),
            Hero(DARK, "🌑", "Ám Cầu", "Bóng tối nuốt chửng",
                "Thả lên món nào là vũng bóng tối loang ra, xúc tu đen trườn lên quấn lấy món đó, kéo chìm xuống rồi hoá làn khói tím bay vào Ám Cầu. Giữ yên trên món ~1 giây để nuốt liên hoàn.",
                Style.DARK, listOf("Nuốt chửng!", "Chìm vào bóng tối!", "Hư không!"),
                Look(tool = Style.DARK, hat = "moon", body = "shadow")),
        )

        fun byId(id: String?) = ALL.firstOrNull { it.id == id } ?: ALL.first()

        /** Như [byId] nhưng hiểu cả nhân vật tự tạo. */
        fun resolve(ctx: android.content.Context, id: String?) = if (id == CUSTOM) Studio.hero(ctx) else byId(id)
    }
}
