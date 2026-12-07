package com.askai.mam

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Một nút câu hỏi trên bảng của Măm.
 * label: chữ hiện trên nút. prompt: nội dung thật gửi cho AI (có thể dài, kèm ngữ cảnh).
 * hero: nút nổi bật (gradient) – vd "Có! Combat lại đứa này".
 */
data class Ask(
    val label: String,
    val prompt: String = label,
    val emoji: String? = null,
    val hero: Boolean = false,
    val mine: Boolean = false,
)

/** Tính cách của Măm: đổi biểu cảm sau khi ăn, lời thoại và bộ câu hỏi gợi ý. */
data class Persona(
    val id: String,
    val emoji: String,
    val name: String,
    val desc: String,
    /** Biểu cảm sau khi ăn xong. */
    val mood: MamView.Mood,
    /** Biểu tượng nhỏ cạnh Măm khi đang "nhập vai" (💢, 🔎, 🎓…). */
    val badge: String?,
    /** Lời thoại sau khi ăn (chọn ngẫu nhiên). */
    val lines: List<String>,
    /** Chữ bay lên lúc Măm nuốt. */
    val burstWords: List<String>,
    /** Câu hỏi riêng của tính cách này (rỗng = dùng câu hỏi mẫu theo loại nội dung). */
    val asks: List<Ask>,
) {
    companion object {
        const val CUTE = "cute"
        const val COMBAT = "combat"
        const val DETECTIVE = "detective"
        const val TUTOR = "tutor"

        private const val NO_TOXIC = "Không chửi tục, không xúc phạm gia đình, ngoại hình, vùng miền; thắng bằng lý lẽ và sự hài hước."

        val ALL = listOf(
            Persona(
                CUTE, "😋", "Dễ thương", "Măm hiền lành, ăn xong cười tít mắt và gợi ý câu hỏi hợp với món vừa ăn.",
                MamView.Mood.HAPPY, null,
                listOf("Ngon ghê! 😋", "Măm măm! 🤤", "No căng bụng! 🍪", "Ực, xong! ✨", "Đỉnh nóc! 🔥"),
                listOf("Măm măm!", "Ngon quá!", "Nom nom!", "Ực!", "Yummy!"),
                emptyList(),
            ),
            Persona(
                COMBAT, "😤", "Chiến thần combat", "Ăn phải bình luận khó ưa là Măm nổi điên đỏ mặt, hỏi bạn có muốn soạn văn combat lại không.",
                MamView.Mood.ANGRY, "💢",
                listOf(
                    "Đứa nào dám nói vậy?! 😤 Muốn Măm soạn văn combat lại không?",
                    "Grrr! Láo ghê ta 😡 Combat lại đứa này không bạn?",
                    "Măm nóng máu rồi đó 🔥 Đáp trả liền không?",
                ),
                listOf("Hừm!", "Dám hả?!", "Grrr!", "Láo nha!", "Ăn nói gì vậy?!"),
                listOf(
                    Ask("Có! Combat lại đứa này", emoji = "🔥", hero = true,
                        prompt = "Có người vừa bình luận/nhắn như trên. Soạn giúp tôi 3 câu đáp trả combat thật sắc sảo, đanh thép, có lý lẽ và hơi cà khịa, " +
                            "mỗi câu 1–3 câu, viết kiểu người Việt trên mạng xã hội. $NO_TOXIC"),
                    Ask("Cà khịa thâm thuý, hài hước", emoji = "😏",
                        prompt = "Viết giúp tôi 3 câu cà khịa lại nội dung trên thật thâm thuý, hài hước, đọc xong người ta phải cứng họng mà vẫn văn minh. $NO_TOXIC"),
                    Ask("Vạch ra chỗ vô lý, nguỵ biện", emoji = "🧠",
                        prompt = "Phân tích lập luận trong nội dung trên: chỉ ra từng chỗ vô lý, nguỵ biện, thiếu dẫn chứng (gọi tên lỗi nguỵ biện nếu có), rồi soạn 1 đoạn phản bác ngắn gọn."),
                    Ask("Điều này có thật không? Xác minh giùm tôi", emoji = "🕵️",
                        prompt = "Điều này có thật không? Xác minh giùm tôi: thông tin nào đúng, sai hay chưa kiểm chứng được, dựa trên nguồn nào."),
                    Ask("Thôi, trả lời lịch sự mà đanh thép", emoji = "😇",
                        prompt = "Soạn giúp tôi 1 câu trả lời lịch sự, bình tĩnh nhưng đanh thép cho nội dung trên, để giữ hình ảnh mà vẫn không chịu thua."),
                ),
            ),
            Persona(
                DETECTIVE, "🕵️", "Thám tử", "Măm nheo mắt soi kỹ mọi thứ: kiểm chứng tin đồn, ảnh chế, tin nhắn lừa đảo.",
                MamView.Mood.SUSPICIOUS, "🔎",
                listOf("Hmm… có mùi đáng ngờ 🕵️ Kiểm chứng không?", "Khoan đã… để Măm soi kỹ 🔎", "Tin này nghe sai sai 🤨"),
                listOf("Hmm…", "Khả nghi!", "Để soi!", "Á à!"),
                listOf(
                    Ask("Điều này có thật không? Xác minh giùm tôi", emoji = "🕵️", hero = true,
                        prompt = "Điều này có thật không? Xác minh giùm tôi: tách từng ý, cho biết ý nào đúng, sai, hay chưa kiểm chứng được, kèm nguồn đáng tin nếu có. Kết luận ngắn gọn ở cuối."),
                    Ask("Đây có phải lừa đảo không?", emoji = "🚨",
                        prompt = "Đây có phải lừa đảo không? Chỉ ra các dấu hiệu đáng ngờ và tôi nên làm gì tiếp."),
                    Ask("Ảnh này có bị chỉnh / AI tạo không?", emoji = "🖼️",
                        prompt = "Hình này có dấu hiệu bị chỉnh sửa, cắt ghép hoặc do AI tạo không? Chỉ ra chi tiết cụ thể."),
                    Ask("Tìm nguồn gốc thông tin", emoji = "🔗",
                        prompt = "Thông tin này bắt nguồn từ đâu? Có báo chí hoặc nguồn chính thống nào đưa tin không?"),
                ),
            ),
            Persona(
                TUTOR, "🎓", "Gia sư", "Măm đeo mũ tốt nghiệp, giảng giải từng bước dễ hiểu, hợp để học bài.",
                MamView.Mood.HAPPY, "🎓",
                listOf("Để Măm giảng cho nè 🎓", "Bài này dễ ợt, xem nè ✏️", "Học vui ghê! 📚"),
                listOf("Hiểu rồi!", "Dễ ợt!", "A ha!", "Eureka!"),
                listOf(
                    Ask("Giải từng bước giúp tôi", emoji = "✏️", hero = true,
                        prompt = "Giải giúp tôi bài/nội dung này từng bước, giải thích lý do của mỗi bước, cuối cùng ghi đáp án rõ ràng."),
                    Ask("Giải thích như cho học sinh lớp 5", emoji = "🧒",
                        prompt = "Giải thích nội dung này thật dễ hiểu, như đang nói với học sinh lớp 5, có ví dụ đời thường."),
                    Ask("Tóm tắt thành ý chính để học", emoji = "📌",
                        prompt = "Tóm tắt nội dung này thành các ý chính dạng gạch đầu dòng để tôi ôn bài."),
                    Ask("Ra 3 câu hỏi kiểm tra tôi", emoji = "❓",
                        prompt = "Dựa trên nội dung này, ra 3 câu hỏi kiểm tra (có đáp án ở cuối) để tôi tự ôn."),
                ),
            ),
        )

        fun byId(id: String?) = ALL.firstOrNull { it.id == id } ?: ALL.first()
    }
}

/** Câu hỏi tự đặt của người dùng + bối cảnh chung, lưu trong SharedPreferences dạng JSON. */
object MyAsks {
    private const val KEY = "my_asks"

    /** Gợi ý để thêm nhanh. */
    val SAMPLES = listOf(
        Ask("Điều này có thật không? Xác minh giùm tôi",
            "Điều này có thật không? Xác minh giùm tôi: ý nào đúng, sai hay chưa kiểm chứng được, dựa trên nguồn nào."),
        Ask("Soạn tin trả lời giúp tôi",
            "Soạn giúp tôi 2–3 cách trả lời tin nhắn này, giọng tự nhiên, thân thiện."),
        Ask("Dịch sang tiếng Anh",
            "Dịch nội dung này sang tiếng Anh tự nhiên, giữ đúng giọng điệu."),
        Ask("Món này bao nhiêu calo?",
            "Ước tính lượng calo và dinh dưỡng của món ăn trong hình."),
        Ask("Viết caption sống ảo",
            "Viết 5 caption ngắn, bắt trend, hài hước cho hình này để đăng Facebook/Instagram."),
    )

    fun load(context: Context): List<Ask> {
        val raw = Prefs(context).sp.getString(KEY, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val label = o.getString("label")
                Ask(label, o.optString("prompt").ifBlank { label }, emoji = "⭐", mine = true)
            }
        }.getOrDefault(emptyList())
    }

    fun save(context: Context, list: List<Ask>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("label", it.label).put("prompt", if (it.prompt == it.label) "" else it.prompt)) }
        Prefs(context).sp.edit().putString(KEY, arr.toString()).apply()
    }

    fun add(context: Context, label: String, prompt: String) {
        val l = label.trim(); if (l.isEmpty()) return
        save(context, load(context).filter { it.label != l } + Ask(l, prompt.trim().ifEmpty { l }, mine = true))
    }

    fun remove(context: Context, label: String) = save(context, load(context).filter { it.label != label })

    /**
     * Các nút câu hỏi trên bảng: nút chính của tính cách (vd "Có! Combat lại đứa này") lên đầu,
     * rồi tới câu hỏi tự đặt ⭐ của người dùng, rồi các câu còn lại (bỏ câu trùng).
     */
    fun chips(context: Context, base: List<String>): List<Ask> {
        val p = Persona.byId(Prefs(context).persona)
        val mine = load(context)
        val norm = { s: String -> s.lowercase().filter { it.isLetterOrDigit() } }
        val mineKeys = mine.map { norm(it.label) }.toSet()
        val rest = (if (p.asks.isEmpty()) base.map { Ask(it) } else p.asks).filter { norm(it.label) !in mineKeys }
        return rest.filter { it.hero } + mine + rest.filterNot { it.hero }
    }

    /** Ghép bối cảnh chung (nếu có) vào trước câu hỏi. */
    fun withContext(context: Context, prompt: String): String {
        val about = Prefs(context).aboutMe.trim()
        return if (about.isEmpty()) prompt else "Bối cảnh về tôi: $about\n\n$prompt"
    }
}
