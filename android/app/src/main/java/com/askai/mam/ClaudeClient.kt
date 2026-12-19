package com.askai.mam

import android.graphics.Bitmap
import android.util.Base64
import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.errors.AnthropicIoException
import com.anthropic.errors.PermissionDeniedException
import com.anthropic.errors.RateLimitException
import com.anthropic.errors.UnauthorizedException
import com.anthropic.helpers.BetaMessageAccumulator
import com.anthropic.models.beta.AnthropicBeta
import com.anthropic.models.beta.messages.BetaBase64ImageSource
import com.anthropic.models.beta.messages.BetaContentBlockParam
import com.anthropic.models.beta.messages.BetaMessage
import com.anthropic.models.beta.messages.BetaOutputConfig
import com.anthropic.models.beta.messages.BetaStopReason
import com.anthropic.models.beta.messages.BetaUserMessageParam
import com.anthropic.models.beta.messages.MessageCreateParams
import org.json.JSONObject
import java.io.ByteArrayOutputStream

/** Thứ Măm đã ăn: một đoạn chữ hoặc một tấm hình. */
sealed class Eaten {
    data class Text(val text: String) : Eaten()
    class Image(val bitmap: Bitmap) : Eaten() {
        /** JPEG base64, cạnh dài tối đa 1568px (kích thước Claude xử lý tốt nhất). */
        val base64: String by lazy {
            val maxSide = 1568
            val scale = minOf(1f, maxSide.toFloat() / maxOf(bitmap.width, bitmap.height))
            val b = if (scale < 1f) Bitmap.createScaledBitmap(
                bitmap, (bitmap.width * scale).toInt(), (bitmap.height * scale).toInt(), true
            ) else bitmap
            val out = ByteArrayOutputStream()
            b.compress(Bitmap.CompressFormat.JPEG, 88, out)
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        }
    }
}

data class Suggestions(val kind: String, val summary: String, val questions: List<String>)

/** Một lượt hội thoại, giữ nguyên BetaMessage của Claude để gửi lại đúng như cũ. */
private sealed class Turn {
    class User(val param: BetaUserMessageParam) : Turn()
    class Assistant(val message: BetaMessage) : Turn()
}

class ClaudeClient(apiKey: String) {

    companion object {
        /** Model nhanh, rẻ cho bước "nhai" (gợi ý câu hỏi). */
        const val SUGGEST_MODEL = "claude-haiku-5-5"

        val ANSWER_MODELS = linkedMapOf(
            "claude-opus-5-5" to tr("Claude Opus 5.5 (thông minh nhất)"),
            "claude-sonnet-5-5" to tr("Claude Sonnet 5.5 (cân bằng)"),
            "claude-haiku-5-5" to tr("Claude Haiku 5.5 (nhanh, rẻ)"),
        )

        private val SUGGEST_SYSTEM = tr("""Bạn là "Măm", trợ lý trong một app điện thoại. Người dùng vừa cho Măm "ăn" một hoặc nhiều nội dung (ảnh chụp từ màn hình hoặc đoạn chữ) lấy từ app chat như Zalo/Messenger.
Nhiệm vụ: đoán xem người dùng có thể muốn hỏi gì về nội dung đó, rồi gợi ý câu hỏi.
Chỉ trả về MỘT đối tượng JSON, không kèm chữ nào khác, theo mẫu:
{"loai": "<loại nội dung, 1-3 từ, vd: món ăn, hóa đơn, tin nhắn, ảnh lỗi, sản phẩm, giấy tờ>", "mo_ta": "<mô tả nội dung trong 1 câu ngắn>", "cau_hoi": ["<câu 1>", "<câu 2>", "<câu 3>", "<câu 4>"]}
Quy tắc cho cau_hoi: 3 đến 4 câu, tiếng Việt, mỗi câu dưới 12 từ, viết như chính người dùng đang hỏi, sắp xếp từ hữu ích nhất. Câu đầu nên là câu hỏi cơ bản (đây là gì / nói gì), có ít nhất một câu đào sâu hơn. Nếu là tin nhắn tiếng nước ngoài, có câu "Dịch sang tiếng Việt". Nếu là tin nhắn người khác gửi, có thể gợi ý "Soạn giúp tôi câu trả lời".""")

        private val ANSWER_SYSTEM = tr("""Bạn là "Măm", trợ lý AI hiện trong một khung nhỏ trên điện thoại. Người dùng đã gửi nội dung (ảnh chụp màn hình hoặc chữ, thường lấy từ app chat như Zalo) kèm câu hỏi.
Trả lời bằng tiếng Việt (trừ khi được yêu cầu khác), đi thẳng vào ý chính ngay câu đầu, ngắn gọn vừa đủ đọc trên điện thoại.
Định dạng: văn bản thường. Không dùng markdown (không **, không #, không bảng). Nếu cần liệt kê thì dùng dấu "• " đầu dòng.
Nếu ảnh mờ hoặc bị cắt khiến không chắc chắn, hãy nói rõ mức độ chắc chắn. Nếu được nhờ soạn câu trả lời tin nhắn, chỉ đưa ra nội dung tin nhắn để người dùng copy.""")
    }

    private val client: AnthropicClient = AnthropicOkHttpClient.builder()
        .apiKey(apiKey)
        .build()

    private val turns = mutableListOf<Turn>()
    private var sentItems = 0

    /** Gửi một yêu cầu rất nhỏ để kiểm tra API key. */
    fun ping(): String {
        val params = MessageCreateParams.builder()
            .model(SUGGEST_MODEL)
            .maxTokens(256L)
            .outputConfig(BetaOutputConfig.builder().effort(BetaOutputConfig.Effort.LOW).build())
            .addUserMessageOfContentBlockParams(listOf(BetaContentBlockParam.ofText(tr("Chào Măm bằng một câu thật ngắn."))))
            .build()
        return client.beta().messages().create(params).content()
            .mapNotNull { b -> b.text().map { it.text() }.orElse(null) }.joinToString("").trim()
    }

    fun reset() {
        turns.clear(); sentItems = 0
    }

    private fun blocksFor(items: List<Eaten>): List<BetaContentBlockParam> = items.map { item ->
        when (item) {
            is Eaten.Text -> BetaContentBlockParam.ofText(trf("Nội dung chữ:\n\"\"\"\n{0}\n\"\"\"", item.text))
            is Eaten.Image -> BetaContentBlockParam.ofImage(
                BetaBase64ImageSource.builder()
                    .mediaType(BetaBase64ImageSource.MediaType.IMAGE_JPEG)
                    .data(item.base64)
                    .build()
            )
        }
    }

    /** Bước "nhai": Haiku xem nội dung và đề xuất câu hỏi. Chạy trên luồng nền. */
    fun suggest(items: List<Eaten>): Suggestions {
        val params = MessageCreateParams.builder()
            .model(SUGGEST_MODEL)
            .maxTokens(2048L)
            .system(SUGGEST_SYSTEM)
            .outputConfig(BetaOutputConfig.builder().effort(BetaOutputConfig.Effort.LOW).build())
            .addUserMessageOfContentBlockParams(
                blocksFor(items) + BetaContentBlockParam.ofText(tr("Gợi ý câu hỏi cho nội dung trên."))
            )
            .build()
        val msg = client.beta().messages().create(params)
        val text = msg.content().mapNotNull { b -> b.text().map { it.text() }.orElse(null) }.joinToString("")
        return parseSuggestions(text)
    }

    private fun parseSuggestions(text: String): Suggestions {
        val fallback = Suggestions(
            tr("nội dung"), "",
            listOf(tr("Đây là gì?"), tr("Giải thích chi tiết giúp tôi"), tr("Tôi nên làm gì với cái này?"))
        )
        val start = text.indexOf('{'); val end = text.lastIndexOf('}')
        if (start < 0 || end <= start) return fallback
        return try {
            val o = JSONObject(text.substring(start, end + 1))
            val arr = o.optJSONArray("cau_hoi")
            val qs = (0 until (arr?.length() ?: 0)).map { arr!!.getString(it) }.filter { it.isNotBlank() }
            Suggestions(o.optString("loai", tr("nội dung")), o.optString("mo_ta", ""), qs.ifEmpty { fallback.questions })
        } catch (e: Exception) {
            fallback
        }
    }

    /**
     * Hỏi Claude, stream câu trả lời. Những món mới ăn từ lần hỏi trước được gửi kèm câu hỏi.
     * onText nhận toàn bộ chữ đã có tới lúc đó. Trả về câu trả lời cuối cùng.
     */
    fun ask(items: List<Eaten>, question: String, model: String, onText: (String) -> Unit): String {
        val newItems = items.drop(sentItems)
        val userTurn = BetaUserMessageParam.builder()
            .contentOfContentBlockParams(blocksFor(newItems) + BetaContentBlockParam.ofText(question))
            .build()

        val builder = MessageCreateParams.builder()
            .model(model)
            .maxTokens(64000L)
            .system(ANSWER_SYSTEM)
            .outputConfig(BetaOutputConfig.builder().effort(BetaOutputConfig.Effort.MEDIUM).build())
        for (t in turns) when (t) {
            is Turn.User -> builder.addMessage(t.param)
            is Turn.Assistant -> builder.addMessage(t.message)
        }
        builder.addMessage(userTurn)
        if (model != SUGGEST_MODEL) {
            // Nếu bị bộ lọc an toàn từ chối, server tự chuyển sang model dự phòng phù hợp.
            builder.addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01).fallbacksDefault()
        }

        val acc = BetaMessageAccumulator.create()
        val sb = StringBuilder()
        client.beta().messages().createStreaming(builder.build()).use { stream ->
            stream.stream().forEach { event ->
                acc.accumulate(event)
                if (event.messageStart().isPresent) sb.setLength(0)
                event.contentBlockDelta().flatMap { it.delta().text() }.ifPresent {
                    sb.append(it.text()); onText(sb.toString())
                }
            }
        }
        val message = acc.message()
        if (message.stopReason().orElse(null) == BetaStopReason.REFUSAL) {
            return tr("Măm không trả lời được câu này (Claude đã từ chối). Bạn thử hỏi cách khác nhé.")
        }
        val answer = message.content().mapNotNull { b -> b.text().map { it.text() }.orElse(null) }
            .joinToString("").trim()
        turns += Turn.User(userTurn)
        turns += Turn.Assistant(message)
        sentItems = items.size
        return answer
    }
}

/** Đổi lỗi API thành câu dễ hiểu. */
fun friendlyError(e: Throwable): String = logged(e) { when (e) {
    is UnauthorizedException -> tr("API key không đúng. Mở app AskAI Măm để nhập lại key.")
    is PermissionDeniedException -> tr("API key không có quyền dùng model này.")
    is RateLimitException -> tr("Đang gửi quá nhiều yêu cầu hoặc hết hạn mức. Thử lại sau ít phút.")
    is AnthropicServiceException -> trf("Claude báo lỗi ({0}): {1}", e.statusCode(), e.message)
    is AnthropicIoException -> tr("Không kết nối được tới Claude. Kiểm tra mạng nhé.")
    else -> trf("Lỗi: {0}", e.message ?: e.javaClass.simpleName)
} }

private inline fun logged(e: Throwable, msg: () -> String): String {
    android.util.Log.w("Mam", "Claude call failed", e)
    return msg()
}
