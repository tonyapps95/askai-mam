package com.askai.mam

/**
 * Bản CH Play không có chế độ Claude API (HAS_API = false), nên không kèm thư viện Claude:
 * app nhẹ hơn và R8 làm rối được gần hết mã. Lớp này chỉ để code chung biên dịch được.
 */
class ClaudeClient(@Suppress("UNUSED_PARAMETER") apiKey: String) {
    companion object {
        const val SUGGEST_MODEL = "claude-haiku-5-5"
        val ANSWER_MODELS = linkedMapOf(
            "claude-opus-5-5" to tr("Claude Opus 5.5 (thông minh nhất)"),
            "claude-sonnet-5-5" to tr("Claude Sonnet 5.5 (cân bằng)"),
            "claude-haiku-5-5" to tr("Claude Haiku 5.5 (nhanh, rẻ)"),
        )
    }
    private fun off(): Nothing = throw UnsupportedOperationException("Claude API không có trong bản CH Play")
    fun ping(): String = off()
    fun reset() {}
    fun suggest(items: List<Eaten>): Suggestions = off()
    fun ask(items: List<Eaten>, question: String, model: String, onText: (String) -> Unit): String = off()
}

fun friendlyError(e: Throwable): String = trf("Lỗi: {0}", e.message ?: e.javaClass.simpleName)
