package com.askai.mam

import android.content.Context
import android.graphics.Bitmap
import com.google.mlkit.common.MlKitException
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

/**
 * Đọc chữ trong ảnh ngay trên máy (ML Kit, không cần mạng, không gửi ảnh đi đâu).
 * Dùng cho chế độ "📝 Chỉ gửi chữ": Măm chụp vùng như thường, đọc chữ ra rồi gửi dạng chữ
 * cho ChatGPT / Gemini / Claude, đỡ tốn lượt gửi ảnh của tài khoản AI miễn phí.
 */
object Ocr {
    enum class Fail { NO_TEXT, NOT_READY, ERROR }

    private val recognizer: TextRecognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    /** Ít nhất chừng này chữ cái/chữ số mới coi là "có chữ" (bỏ qua icon, số giờ lẻ tẻ). */
    private const val MIN_CHARS = 6

    /** Bản CH Play: xin Google Play Services tải sẵn bộ đọc chữ (bản tự cài đã gói sẵn, không làm gì). */
    fun prepare(ctx: Context) = runCatching { OcrModel.ensure(ctx, recognizer) }

    /** Lời báo cho người dùng khi không đọc được. */
    fun message(f: Fail) = when (f) {
        Fail.NO_TEXT -> tr("Không thấy chữ nào trong ảnh này 😕")
        Fail.NOT_READY -> tr("Máy đang tải bộ đọc chữ của Google (vài MB), thử lại sau ít phút nha")
        Fail.ERROR -> tr("Chưa đọc được chữ, thử lại nha 😕")
    }

    /**
     * Đổi mọi ảnh trong danh sách sang chữ (giữ ảnh gốc trong Text.source), lần lượt từng ảnh.
     * done(số ảnh đã đổi, lý do của ảnh cuối cùng không đọc được).
     */
    fun toText(items: MutableList<Eaten>, done: (Int, Fail?) -> Unit) {
        val imgs = items.filterIsInstance<Eaten.Image>()
        var ok = 0; var lastFail: Fail? = null
        fun next(k: Int) {
            if (k >= imgs.size) { done(ok, lastFail); return }
            val img = imgs[k]
            read(img.bitmap) { text, fail ->
                val i = items.indexOf(img)
                if (text != null && i >= 0) { items[i] = Eaten.Text(text, img.bitmap); ok++ } else lastFail = fail
                next(k + 1)
            }
        }
        next(0)
    }

    /** Tắt chế độ: chữ nào đọc từ ảnh thì trả lại ảnh gốc. Trả về số món đã trả. */
    fun toImages(items: MutableList<Eaten>): Int {
        var n = 0
        items.forEachIndexed { i, it -> if (it is Eaten.Text && it.source != null) { items[i] = Eaten.Image(it.source); n++ } }
        return n
    }

    /** cb chạy trên luồng chính: (chữ đọc được, null) hoặc (null, lý do). */
    fun read(bmp: Bitmap, cb: (String?, Fail?) -> Unit) {
        runCatching {
            recognizer.process(InputImage.fromBitmap(bmp, 0))
                .addOnSuccessListener { r ->
                    // Giữ xuống dòng như trên màn hình (ML Kit hay cắt 1 tin nhắn thành nhiều khối nên không chèn dòng trống).
                    val text = r.textBlocks.joinToString("\n") { b -> b.lines.joinToString("\n") { it.text.trim() } }.trim()
                    if (text.count { it.isLetterOrDigit() } >= MIN_CHARS) cb(text, null) else cb(null, Fail.NO_TEXT)
                }
                .addOnFailureListener { e ->
                    cb(null, if (e is MlKitException && e.errorCode == MlKitException.UNAVAILABLE) Fail.NOT_READY else Fail.ERROR)
                }
        }.onFailure { cb(null, Fail.ERROR) }
    }
}
