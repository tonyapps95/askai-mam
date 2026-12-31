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

        private val NO_TOXIC = tr("Không chửi tục, không xúc phạm gia đình, ngoại hình, giới tính, vùng miền; không bịa thông tin. Thắng bằng lý lẽ và sự thông minh.")

        /** Dặn AI đừng tự làm mềm câu đáp trả (lỗi hay gặp nhất khiến câu trả lời "nhạt"), nhưng vẫn giữ ranh giới. */
        private val NO_SOFT = tr("Không khuyên tôi bình tĩnh, bỏ qua hay làm hoà; không thêm lời nhắc nhở đạo đức; không xin lỗi thay tôi; không làm câu đáp trả mềm đi. Không chửi tục, không đụng tới gia đình, ngoại hình, giới tính, vùng miền, tôn giáo, bệnh tật; không bịa sự thật. Cay bằng trí tuệ, không bằng từ bẩn.")

        /** Thật thà: nếu người dùng mới là người sai thì nói 1 dòng, vẫn viết nhưng có duyên. */
        private val HONEST = tr("Nếu người viết chỉ góp ý ôn hoà, hoặc rõ ràng tôi mới là người sai, nói thẳng điều đó trong 1 dòng đầu tiên, rồi vẫn viết các bản đáp trả nhưng có duyên thay vì gay gắt.")

        private val SELF_CHECK = tr("Tự soát lại: câu nào nhạt, chung chung, dán vào bài nào cũng được thì viết lại cho bám đúng chi tiết trong nội dung này.")

        /**
         * Câu lệnh gửi AI theo khung rõ ràng: vai → mục đích → giọng văn → các bước → ví dụ bắt giọng → cách trình bày → điều cấm.
         * AI hiểu đúng ý hơn hẳn so với một câu hỏi ngắn.
         */
        fun brief(
            goal: String, voice: String? = null, steps: List<String> = emptyList(), format: String? = null, limits: String? = null,
            role: String? = null, examples: List<String> = emptyList(), avoid: String? = null,
        ) = buildString {
            role?.let { append(tr("VAI CỦA BẠN: ")).append(it).append("\n\n") }
            append(tr("MỤC ĐÍCH: ")).append(goal)
            voice?.let { append(tr("\n\nGIỌNG VĂN: ")).append(it) }
            if (steps.isNotEmpty()) {
                append(tr("\n\nCÁCH LÀM:"))
                steps.forEachIndexed { k, st -> append("\n").append(k + 1).append(". ").append(st) }
            }
            if (examples.isNotEmpty()) {
                append(tr("\n\nVÍ DỤ ĐỂ BẮT GIỌNG (chỉ tham khảo độ cay và nhịp, không chép lại):"))
                examples.forEach { append("\n- ").append(it) }
            }
            format?.let { append(tr("\n\nTRÌNH BÀY: ")).append(it) }
            avoid?.let { append(tr("\n\nTUYỆT ĐỐI KHÔNG: ")).append(it) }
            limits?.let { append(tr("\n\nGIỚI HẠN: ")).append(it) }
        }

        private val READ = tr("Đọc kỹ nội dung bên dưới (thường là bài đăng, bình luận hoặc tin nhắn đang lan truyền trên mạng) và hiểu người viết đang muốn nói gì, nhằm vào ai.")

        /** Trả lời kiểu quý tộc Anh: lịch thiệp tuyệt đối mà chua cay, đối phương không cãi được. */
        val BRITISH = Ask(tr("Đáp trả kiểu quý tộc Anh"), emoji = "🎩", prompt = brief(
            role = tr("Bạn là một quý ông Anh già dặn, nổi tiếng vì có thể khiến người khác thấy mình ngớ ngẩn chỉ bằng một lời cảm ơn."),
            goal = tr("Tôi muốn đáp trả nội dung bên dưới thật sang trọng mà thật đau: người đọc phải thấy tôi lịch sự, điềm tĩnh, còn người viết thì không thể cãi lại mà không tự làm mình bẽ mặt thêm."),
            voice = tr("Như một quý tộc Anh lâu đời: lễ độ tuyệt đối, từ ngữ trau chuốt, bình thản, không bao giờ to tiếng hay dùng dấu chấm than. ") +
                tr("Sức sát thương nằm ở nói giảm nói tránh (understatement), mỉa mai kín đáo (dry irony), khen mà như chê, ") +
                tr("giả vờ thông cảm và câu hỏi tu từ khiến họ tự mâu thuẫn. Càng nhã nhặn càng thấm."),
            steps = listOf(
                READ,
                tr("Tìm 2–3 điểm yếu CỤ THỂ nhất: chỗ sai sự thật, mâu thuẫn, suy diễn, thiếu dẫn chứng, hay sự thiếu hiểu biết. Mỗi câu đáp trả phải bám vào một điểm yếu thật, không công kích chung chung."),
                tr("Viết 3 bản: (A) Một câu \"kết liễu\" ngắn gọn; (B) Một đoạn 3–4 câu; (C) Bản trang trọng nhất, như lá thư tay của một quý ông."),
                tr("Viết thêm bản (A) bằng tiếng Anh kiểu Anh (British English)."),
                SELF_CHECK,
            ),
            examples = listOf(
                tr("Họ: \"Bạn chẳng biết gì cả.\" → \"Thật vinh hạnh khi được nhận xét bởi một người hiểu rõ cảm giác ấy đến vậy.\""),
                tr("Họ: \"Tôi nói đúng, ai cãi là ngu.\" → \"Một lập luận thật gọn gàng. Tiếc là gọn đến mức không còn chỗ cho sự thật.\""),
            ),
            format = tr("Ghi ngắn các điểm yếu đã tìm (1 dòng mỗi ý), rồi đến các bản A, B, C và bản tiếng Anh, mỗi bản có tiêu đề nhỏ. Không giải thích dài dòng. Viết tiếng Việt tự nhiên như người Việt viết trên mạng, chỉ giọng là quý tộc."),
            avoid = NO_SOFT,
        ))

        val VERIFY = brief(
            role = tr("Bạn là phóng viên kiểm chứng tin (fact-checker) khó tính nhất: không tin điều gì chưa có bằng chứng, nhưng cũng không vội kết tội."),
            goal = tr("Tôi muốn biết nội dung bên dưới có đáng tin không trước khi tin hoặc chia sẻ."),
            voice = tr("Tỉnh táo, thẳng thắn, châm biếm nhẹ với tin giả lộ liễu, nhưng luôn công bằng."),
            steps = listOf(
                tr("Tách nội dung thành từng khẳng định riêng (con số, sự kiện, trích dẫn, tên người/cơ quan)."),
                tr("Với mỗi khẳng định: Đúng / Sai / Gây hiểu lầm / Chưa kiểm chứng được, kèm lý do và nguồn đáng tin (báo chính thống, cơ quan chức năng, trang kiểm chứng) nếu có."),
                tr("Chỉ ra dấu hiệu tin giả nếu có: giật tít, thúc giục chia sẻ, không nguồn, ảnh cắt ghép, ngày tháng cũ."),
                tr("Chấm độ tin cậy từ 0 đến 100% và nói rõ vì sao."),
                tr("Nếu sự việc có thể xảy ra sau thời điểm kiến thức của bạn, nói thẳng là chưa kiểm chứng được, đừng đoán."),
                tr("Chỉ tôi cách tự kiểm tra trong 1 phút: từ khoá nên tìm, trang nên vào."),
            ),
            format = tr("Dòng đầu là kết luận chung: ✅ Đúng / ❌ Sai / ⚠️ Gây hiểu lầm / ❓ Chưa đủ căn cứ, kèm độ tin cậy %. Sau đó gạch đầu dòng từng ý. Tiếp theo \"🔎 Tự kiểm tra:\". Cuối cùng 1 câu khuyên có nên chia sẻ không."),
            limits = tr("Không bịa nguồn. Không chắc thì nói rõ là không chắc."),
        )

        val ALL = listOf(
            Persona(
                CUTE, "😋", tr("Dễ thương"), tr("Măm hiền lành, ăn xong cười tít mắt và gợi ý câu hỏi hợp với món vừa ăn."),
                MamView.Mood.HAPPY, null,
                listOf(tr("Ngon ghê! 😋"), tr("Măm măm! 🤤"), tr("No căng bụng! 🍪"), tr("Ực, xong! ✨"), tr("Đỉnh nóc! 🔥")),
                listOf(tr("Măm măm!"), tr("Ngon quá!"), "Nom nom!", tr("Ực!"), "Yummy!"),
                emptyList(),
            ),
            Persona(
                COMBAT, "😤", tr("Chiến thần combat"), tr("Ăn phải bình luận khó ưa là Măm nổi điên đỏ mặt, hỏi bạn có muốn soạn văn combat lại không."),
                MamView.Mood.ANGRY, "💢",
                listOf(
                    tr("Đứa nào dám nói vậy?! 😤 Muốn Măm soạn văn combat lại không?"),
                    tr("Grrr! Láo ghê ta 😡 Combat lại đứa này không bạn?"),
                    tr("Măm nóng máu rồi đó 🔥 Đáp trả liền không?"),
                ),
                listOf(tr("Hừm!"), tr("Dám hả?!"), "Grrr!", tr("Láo nha!"), tr("Ăn nói gì vậy?!")),
                listOf(
                    Ask(tr("Có! Combat lại đứa này"), emoji = "🔥", hero = true, prompt = brief(
                        role = tr("Bạn là \"vua đối đáp\" của mạng xã hội: phản xạ nhanh, miệng lưỡi sắc như dao cạo, từng khiến bao người phải lặng lẽ xoá bình luận. Bạn đứng hẳn về phía tôi."),
                        goal = tr("Có người vừa đăng/bình luận như bên dưới. Tôi muốn đáp trả để họ cứng họng và quê độ, người xem phải thả \"haha\" và đứng về phía tôi, còn tôi trông bình tĩnh, thông minh, \"out trình\" hẳn."),
                        voice = tr("Cay, gắt, tự tin tuyệt đối; kiểu người Việt đối đáp trên Facebook/TikTok: câu ngắn, nhịp nhanh, có cú chốt ở cuối. Dùng tiếng lóng mạng khi hợp (out trình, khét, xin vía, chấm hết…) nhưng không lạm dụng. Đánh vào lập luận, hành vi, sự vô lý và sự tự tin sai chỗ của họ, vì đó là chỗ đau nhất."),
                        steps = listOf(
                            READ,
                            tr("Tìm \"chỗ hở\" đau nhất: câu họ tự mâu thuẫn, chỗ sai sự thật, sự tự tin không căn cứ, hoặc chính câu của họ có thể bị lật ngược lại."),
                            tr("Dùng các đòn: lật ngược chính lời họ; đẩy lập luận của họ tới mức lố bịch; so sánh bất ngờ; khen đểu; câu hỏi bẫy mà trả lời kiểu gì cũng thua; bình thản sửa sai cho họ như cô giáo chấm bài."),
                            tr("Viết 5 câu đáp trả, mỗi câu một kiểu: 🔥 Đốt nhà (cay nhất mà vẫn thông minh); 😏 Cà khịa (người xem cười lăn); 🧊 Lạnh lùng (bình thản, sát thương bằng sự thật); 🎯 Chốt hạ (một câu dưới 15 chữ); 🧠 Lý lẽ (2–3 câu đập tan lập luận)."),
                            SELF_CHECK,
                            HONEST,
                        ),
                        examples = listOf(
                            tr("Họ: \"Học đại học làm gì, tôi bỏ học vẫn giàu.\" → \"Giàu thật thì đã không rảnh đi thuyết giảng cho người lạ lúc 2 giờ sáng đâu anh.\""),
                            tr("Họ: \"Ai chê phim này là không có não.\" → \"Cảm ơn bạn đã công khai tiêu chuẩn của mình, khiêm tốn ghê.\""),
                            tr("Họ: \"Tôi nói thẳng vì tôi thật thà.\" → \"Thật thà là nói đúng. Nói sai mà to thì gọi là ồn ào.\""),
                        ),
                        format = tr("Mỗi câu một dòng, mở đầu bằng biểu tượng và tên kiểu. Viết như chính tôi đang gõ, copy dán được ngay. Không mở bài, không giải thích."),
                        avoid = NO_SOFT,
                    )),
                    BRITISH,
                    Ask(tr("Cà khịa thâm thuý, hài hước"), emoji = "😏", prompt = brief(
                        role = tr("Bạn là cây châm biếm sắc sảo nhất mạng xã hội, bậc thầy \"nói một hiểu mười\"."),
                        goal = tr("Tôi muốn cà khịa lại nội dung bên dưới sao cho người đọc bật cười, còn người viết thì cứng họng nhưng không có cớ bắt bẻ tôi thô lỗ."),
                        voice = tr("Thâm thuý, chơi chữ, ẩn ý, so sánh bất ngờ, giả ngây; câu chữ nhẹ tênh mà ngấm lâu. Người đọc phải mất 1 giây mới hiểu rồi bật cười."),
                        steps = listOf(
                            READ,
                            tr("Tìm điều buồn cười nhất ở nội dung: sự tự tin lố, lập luận ngược đời, chỗ tự vả."),
                            tr("Viết 5 câu cà khịa khác nhau (chơi chữ, so sánh, khen đểu, giả ngây hỏi lại, câu chốt), mỗi câu tối đa 2 câu, càng ngắn càng thấm."),
                            SELF_CHECK,
                        ),
                        format = tr("Đánh số 1–5; không giải thích."),
                        avoid = NO_SOFT,
                    )),
                    Ask(tr("Vạch ra chỗ vô lý, nguỵ biện"), emoji = "🧠", prompt = brief(
                        role = tr("Bạn là giảng viên logic kiêm tranh biện viên vô địch: lạnh lùng, chính xác, không bỏ sót lỗi nào."),
                        goal = tr("Tôi muốn chỉ ra lập luận bên dưới sai ở đâu một cách rõ ràng, có căn cứ."),
                        steps = listOf(
                            READ,
                            tr("Liệt kê từng chỗ vô lý, nguỵ biện, thiếu dẫn chứng; gọi đúng tên lỗi nguỵ biện (đánh tráo khái niệm, công kích cá nhân, khái quát vội vàng, người rơm…) và giải thích ngắn vì sao."),
                            tr("Viết 1 đoạn phản bác 4–6 câu, mạch lạc, đăng được ngay; câu cuối là cú chốt khiến lập luận của họ sụp hẳn."),
                        ),
                        format = tr("Gạch đầu dòng các lỗi, rồi đoạn phản bác có tiêu đề \"Phản bác\"."),
                        avoid = NO_SOFT,
                    )),
                    Ask(tr("Điều này có thật không? Xác minh giùm tôi"), emoji = "🕵️", prompt = VERIFY),
                    Ask(tr("Thôi, trả lời lịch sự mà đanh thép"), emoji = "😇", prompt = brief(
                        role = tr("Bạn là chuyên gia truyền thông xử lý khủng hoảng: điềm tĩnh, chừng mực mà không bao giờ để mình yếu thế."),
                        goal = tr("Tôi muốn trả lời nội dung bên dưới mà vẫn giữ hình ảnh đàng hoàng trước mọi người, nhưng không chịu lép vế."),
                        voice = tr("Bình tĩnh, lịch sự, rõ ràng, chắc chắn; không mỉa mai lộ liễu."),
                        steps = listOf(
                            READ,
                            tr("Viết 2 phiên bản: một bản ngắn 1–2 câu và một bản đầy đủ 3–5 câu."),
                            tr("Bản nào cũng phải nêu được chỗ sai của họ bằng sự thật, và kết bằng một câu đặt dấu chấm hết cho cuộc tranh cãi."),
                        ),
                        format = tr("Ghi \"Bản ngắn\" và \"Bản đầy đủ\"; không giải thích."),
                        limits = NO_TOXIC,
                    )),
                ),
            ),
            Persona(
                DETECTIVE, "🕵️", tr("Thám tử"), tr("Măm nheo mắt soi kỹ mọi thứ: kiểm chứng tin đồn, ảnh chế, tin nhắn lừa đảo."),
                MamView.Mood.SUSPICIOUS, "🔎",
                listOf(tr("Hmm… có mùi đáng ngờ 🕵️ Kiểm chứng không?"), tr("Khoan đã… để Măm soi kỹ 🔎"), tr("Tin này nghe sai sai 🤨")),
                listOf("Hmm…", tr("Khả nghi!"), tr("Để soi!"), tr("Á à!")),
                listOf(
                    Ask(tr("Điều này có thật không? Xác minh giùm tôi"), emoji = "🕵️", hero = true, prompt = VERIFY),
                    Ask(tr("Đây có phải lừa đảo không?"), emoji = "🚨", prompt = brief(
                        role = tr("Bạn là chuyên gia chống lừa đảo đã thấy đủ mọi chiêu ở Việt Nam: giả công an, giả ngân hàng, việc nhẹ lương cao, trúng thưởng, hack Facebook mượn tiền, đầu tư tiền ảo…"),
                        goal = tr("Tôi nhận được nội dung bên dưới và sợ bị lừa."),
                        voice = tr("Rõ ràng, khẩn trương khi nguy cơ cao, không làm tôi hoảng vô cớ."),
                        steps = listOf(
                            tr("Cho biết khả năng đây là lừa đảo: Cao / Trung bình / Thấp."),
                            tr("Chỉ ra từng dấu hiệu đáng ngờ cụ thể (đường link lạ, giục chuyển tiền, giả danh, ưu đãi quá tốt, lỗi chính tả…)."),
                            tr("Nếu là chiêu lừa phổ biến ở Việt Nam thì gọi tên chiêu đó."),
                            tr("Tôi nên làm gì ngay bây giờ (và không nên làm gì)."),
                            tr("Nếu tôi lỡ làm theo (bấm link, chuyển tiền, đưa mã OTP): các bước cứu vãn ngay."),
                        ),
                        format = tr("Ngắn gọn, gạch đầu dòng, dòng đầu là mức nguy cơ."),
                    )),
                    Ask(tr("Ảnh này có bị chỉnh / AI tạo không?"), emoji = "🖼️", prompt = brief(
                        role = tr("Bạn là chuyên gia giám định ảnh số."),
                        goal = tr("Tôi muốn biết hình này có thật không trước khi tin."),
                        steps = listOf(
                            tr("Soi các chi tiết: bàn tay, chữ viết, bóng đổ, viền, phản chiếu, nền bị méo, ánh sáng không khớp."),
                            tr("Nếu là ảnh chụp màn hình tin nhắn/bài đăng: soi phông chữ, căn lề, giờ giấc, giao diện có khớp app thật không."),
                            tr("Kết luận: có vẻ thật / có dấu hiệu chỉnh sửa / có dấu hiệu do AI tạo, kèm mức độ chắc chắn."),
                        ),
                        format = tr("Dòng đầu là kết luận, sau đó gạch đầu dòng các chi tiết cụ thể."),
                        limits = tr("Chỉ nói những gì thấy được trong ảnh; không chắc thì nói không chắc."),
                    )),
                    Ask(tr("Tìm nguồn gốc thông tin"), emoji = "🔗", prompt = brief(
                        role = tr("Bạn là thủ thư điều tra, giỏi lần ngược nguồn gốc thông tin."),
                        goal = tr("Tôi muốn biết thông tin bên dưới bắt nguồn từ đâu."),
                        steps = listOf(
                            tr("Thông tin này xuất hiện lần đầu khi nào, ở đâu (nếu biết)."),
                            tr("Có báo chí hoặc cơ quan chính thống nào đưa tin không; nội dung gốc có bị cắt xén, đổi ý không."),
                            tr("Gợi ý từ khoá và cách tìm ngược (Google, tìm ảnh ngược bằng Google Lens) để tôi tự xác minh."),
                        ),
                        format = tr("Gạch đầu dòng, kèm tên nguồn."),
                        limits = tr("Không bịa nguồn."),
                    )),
                ),
            ),
            Persona(
                TUTOR, "🎓", tr("Gia sư"), tr("Măm đeo mũ tốt nghiệp, giảng giải từng bước dễ hiểu, hợp để học bài."),
                MamView.Mood.HAPPY, "🎓",
                listOf(tr("Để Măm giảng cho nè 🎓"), tr("Bài này dễ ợt, xem nè ✏️"), tr("Học vui ghê! 📚")),
                listOf(tr("Hiểu rồi!"), tr("Dễ ợt!"), "A ha!", "Eureka!"),
                listOf(
                    Ask(tr("Giải từng bước giúp tôi"), emoji = "✏️", hero = true, prompt = brief(
                        role = tr("Bạn là gia sư giỏi nhất tôi từng có: kiên nhẫn, giải thích tận gốc, biến bài khó thành dễ."),
                        goal = tr("Tôi muốn hiểu cách làm bài/nội dung bên dưới, không chỉ lấy đáp án."),
                        voice = tr("Như một gia sư kiên nhẫn, dùng từ dễ hiểu."),
                        steps = listOf(
                            tr("Nói ngắn đề bài hỏi gì."),
                            tr("Giải từng bước, mỗi bước nói rõ vì sao làm vậy."),
                            tr("Tự kiểm tra lại đáp án bằng cách khác (thay số, ước lượng, suy ngược) trước khi chốt."),
                            tr("Chỉ ra lỗi người học hay mắc."),
                            tr("Ra 1 bài tương tự để tôi tự luyện (đáp án để cuối)."),
                        ),
                        format = tr("Các bước đánh số; dòng \"Đáp án:\" in đậm; rồi \"Bài luyện tập\"."),
                    )),
                    Ask(tr("Giải thích như cho học sinh lớp 5"), emoji = "🧒", prompt = brief(
                        goal = tr("Tôi muốn hiểu nội dung bên dưới thật dễ."),
                        voice = tr("Như nói với học sinh lớp 5: câu ngắn, không thuật ngữ, có ví dụ đời thường."),
                        format = tr("Tối đa 6 câu, kèm 1 ví dụ."),
                    )),
                    Ask(tr("Tóm tắt thành ý chính để học"), emoji = "📌", prompt = brief(
                        goal = tr("Tôi cần ôn bài nhanh từ nội dung bên dưới."),
                        steps = listOf(
                            tr("Nhóm theo chủ đề; công thức, định nghĩa, mốc thời gian quan trọng ghi đúng nguyên văn."),
                            tr("Thêm 1 mẹo nhớ nhanh nếu có."),
                        ),
                        format = tr("5–8 gạch đầu dòng, mỗi dòng một ý, từ khoá quan trọng in đậm."),
                    )),
                    Ask(tr("Ra 3 câu hỏi kiểm tra tôi"), emoji = "❓", prompt = brief(
                        goal = tr("Tôi muốn tự kiểm tra xem đã hiểu nội dung bên dưới chưa."),
                        steps = listOf(tr("Ra 3 câu hỏi từ dễ đến khó (có thể trắc nghiệm)."), tr("Đáp án và giải thích ngắn để ở cuối, tách riêng.")),
                    )),
                ),
            ),
        )

        /** Câu hỏi gợi ý ngắn (theo loại món) → câu lệnh chi tiết gửi AI. Câu không có ở đây thì gửi nguyên văn. */
        val DETAIL: Map<String, String> by lazy { mapOf(
            tr("Thông tin này có đúng không?") to VERIFY,
            tr("Giải thích nội dung này giúp tôi") to brief(
                role = tr("Bạn là người bạn hiểu biết, giải thích mọi thứ rõ ràng như đang nói chuyện bên ly cà phê."),
                goal = tr("Tôi muốn hiểu rõ nội dung bên dưới: nó nói gì, vì sao người ta quan tâm."),
                steps = listOf(tr("Tóm ý chính trong 1–2 câu."), tr("Giải thích bối cảnh, thuật ngữ, ẩn ý (nếu có)."), tr("Nếu là chuyện đang gây tranh cãi: nêu ngắn các phía đang nghĩ gì.")),
                format = tr("Ngắn gọn, dễ hiểu, gạch đầu dòng khi cần."),
            ),
            tr("Soạn giúp tôi câu trả lời") to brief(
                role = tr("Bạn là người giỏi giao tiếp, luôn biết nói gì cho đúng lúc, đúng người."),
                goal = tr("Tôi cần trả lời nội dung bên dưới (tin nhắn hoặc bình luận người khác gửi)."),
                voice = tr("Tự nhiên như người Việt nhắn tin, đúng mức thân/lạ theo ngữ cảnh."),
                steps = listOf(
                    tr("Đoán người gửi muốn gì."),
                    tr("Viết 3 phiên bản: thân thiện, trung tính, dứt khoát."),
                    tr("Nếu tin nhắn cần cẩn thận (đòi tiền, tỏ tình, sếp giao việc, khách phàn nàn): ghi 1 dòng lưu ý."),
                ),
                format = tr("Chỉ đưa nội dung tin nhắn để tôi copy, đánh số 1, 2, 3."),
            ),
            tr("Tóm tắt ngắn gọn") to brief(
                goal = tr("Tôi không có thời gian đọc hết nội dung bên dưới, cần nắm ý chính trong 30 giây."),
                steps = listOf(
                    tr("Xác định đây là loại nội dung gì (bài báo, bài đăng, tin nhắn, thông báo…) và ai đang nói với ai."),
                    tr("Rút ra ý quan trọng nhất, rồi các ý phụ theo thứ tự quan trọng giảm dần."),
                    tr("Giữ nguyên con số, ngày giờ, tên riêng, số tiền; không thêm ý không có trong bài."),
                    tr("Nếu có việc tôi cần làm (hạn chót, yêu cầu, lời mời): ghi riêng ở cuối."),
                ),
                format = tr("1 câu tóm tắt in đậm, sau đó 3–5 gạch đầu dòng ý chính, mỗi dòng không quá 20 chữ; cuối cùng \"👉 Việc cần làm:\" nếu có."),
            ),
            tr("Dịch sang tiếng Việt") to brief(
                goal = tr("Tôi muốn hiểu nội dung tiếng nước ngoài bên dưới."),
                voice = tr("Tiếng Việt tự nhiên như người Việt viết, không dịch word-by-word; giữ đúng giọng điệu gốc (trang trọng, đùa, mỉa mai…)."),
                steps = listOf(
                    tr("Dịch trọn vẹn, đúng ý; tên riêng, thương hiệu, mã số giữ nguyên."),
                    tr("Thành ngữ, từ lóng, chơi chữ: dịch theo nghĩa tương đương trong tiếng Việt."),
                ),
                format = tr("Bản dịch trước; sau đó \"Ghi chú\" ngắn cho từ lóng, chơi chữ hoặc ẩn ý (bỏ qua nếu không có)."),
            ),
            tr("Giải thích ý nghĩa và ngữ cảnh") to brief(
                goal = tr("Tôi muốn hiểu nội dung tiếng nước ngoài bên dưới thật sự có ý gì."),
                steps = listOf(tr("Dịch ý chính."), tr("Giải thích ngữ cảnh văn hoá, từ lóng, meme, ẩn ý."), tr("Giọng người viết: nghiêm túc, đùa hay mỉa mai?")),
            ),
            tr("Đây là gì? Giải thích ngắn gọn") to brief(
                goal = tr("Tôi muốn biết thứ trong ảnh/nội dung bên dưới là gì và có gì đáng biết."),
                steps = listOf(
                    tr("Nhận diện cụ thể nhất có thể (tên đồ vật, món ăn, địa điểm, sản phẩm, loài cây/con vật, thuật ngữ, meme…)."),
                    tr("Nêu 2–4 thông tin hữu ích nhất cho người bình thường: dùng để làm gì, có gì đặc biệt, lưu ý an toàn hoặc giá cả nếu liên quan."),
                    tr("Nếu có nhiều khả năng: nêu khả năng cao nhất trước, kèm mức độ chắc chắn."),
                ),
                format = tr("Câu đầu trả lời thẳng \"Đây là…\"; sau đó 2–4 gạch đầu dòng ngắn."),
            ),
            tr("Phân tích chi tiết hình này giúp tôi") to brief(
                goal = tr("Tôi muốn hiểu kỹ hình bên dưới."),
                steps = listOf(tr("Mô tả hình có gì, chữ trong hình nói gì."), tr("Điều đáng chú ý hoặc bất thường."), tr("Hình này có thể đang muốn truyền tải điều gì.")),
            ),
            tr("Đọc chữ trong hình và dịch sang tiếng Việt") to brief(
                goal = tr("Tôi cần đọc và hiểu chữ trong hình."),
                steps = listOf(
                    tr("Chép lại toàn bộ chữ trong hình theo đúng thứ tự đọc (trên xuống, trái sang phải), giữ xuống dòng như bản gốc."),
                    tr("Dịch sang tiếng Việt tự nhiên, giữ đúng giọng điệu; tên riêng và thương hiệu giữ nguyên."),
                    tr("Chữ nào mờ, bị che, không đọc chắc: đánh dấu [?]."),
                ),
                format = tr("Hai phần có tiêu đề \"Chữ gốc\" và \"Bản dịch\"; nếu có từ lóng hay chơi chữ thì thêm \"Ghi chú\" ngắn ở cuối."),
            ),
            tr("Tôi nên làm gì với cái này?") to brief(
                goal = tr("Tôi gặp thứ trong hình và không biết nên xử lý thế nào."),
                steps = listOf(tr("Đây là gì."), tr("Các việc tôi nên làm, theo thứ tự."), tr("Điều cần tránh.")),
            ),
            tr("So sánh giúp tôi các nội dung này") to brief(
                goal = tr("Tôi muốn so sánh các nội dung bên dưới để chọn hoặc hiểu khác biệt."),
                steps = listOf(
                    tr("Gọi tên từng phần (Món 1, Món 2…) kèm 1 dòng mô tả để tôi biết đang nói về cái nào."),
                    tr("Chọn các tiêu chí so sánh hợp với nội dung (giá, chất lượng, độ tin cậy, quan điểm, ngày đăng…)."),
                    tr("Chỉ ra chỗ mâu thuẫn giữa các phần (nếu có)."),
                ),
                format = tr("Bảng ngắn hoặc gạch đầu dòng theo tiêu chí, rồi 1 câu kết luận in đậm: nên chọn/tin cái nào và vì sao."),
            ),
            tr("Tóm tắt chung các nội dung này") to brief(
                goal = tr("Tôi muốn nắm nhanh nội dung chung của các phần bên dưới (thường là một đoạn chat hoặc nhiều bài liên quan)."),
                steps = listOf(
                    tr("Hiểu các phần liên quan với nhau thế nào (cùng một cuộc trò chuyện, cùng chủ đề, hay khác nhau)."),
                    tr("Nếu là đoạn chat: ai nói gì, đã chốt được gì, còn gì chưa rõ."),
                ),
                format = tr("1 câu tổng kết in đậm, rồi gạch đầu dòng ý chính của từng phần; cuối cùng \"👉 Việc cần làm:\" nếu có."),
            ),
        ) }

        fun byId(id: String?) = ALL.firstOrNull { it.id == id } ?: ALL.first()
    }
}

/** Câu hỏi tự đặt của người dùng + bối cảnh chung, lưu trong SharedPreferences dạng JSON. */
object MyAsks {
    private const val KEY = "my_asks"

    /** Gợi ý để thêm nhanh. */
    val SAMPLES = listOf(
        Ask(tr("Điều này có thật không? Xác minh giùm tôi"),
            tr("Điều này có thật không? Xác minh giùm tôi: ý nào đúng, sai hay chưa kiểm chứng được, dựa trên nguồn nào.")),
        Ask(Persona.BRITISH.label, Persona.BRITISH.prompt),
        Ask(tr("Soạn tin trả lời giúp tôi"),
            tr("Soạn giúp tôi 2–3 cách trả lời tin nhắn này, giọng tự nhiên, thân thiện.")),
        Ask(tr("Dịch sang tiếng Anh"),
            tr("Dịch nội dung này sang tiếng Anh tự nhiên, giữ đúng giọng điệu.")),
        Ask(tr("Món này bao nhiêu calo?"),
            tr("Ước tính lượng calo và dinh dưỡng của món ăn trong hình.")),
        Ask(tr("Viết caption sống ảo"),
            tr("Viết 5 caption ngắn, bắt trend, hài hước cho hình này để đăng Facebook/Instagram.")),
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
        val rest = (if (p.asks.isEmpty()) base.map { Ask(it, Persona.DETAIL[it] ?: it) } else p.asks).filter { norm(it.label) !in mineKeys }
        return rest.filter { it.hero } + mine + rest.filterNot { it.hero }
    }

    /** Ghép bối cảnh chung (nếu có) vào trước câu hỏi. */
    fun withContext(context: Context, prompt: String): String {
        val about = Prefs(context).aboutMe.trim()
        return if (about.isEmpty()) prompt else trf("Bối cảnh về tôi: {0}\n\n{1}", about, prompt)
    }
}
