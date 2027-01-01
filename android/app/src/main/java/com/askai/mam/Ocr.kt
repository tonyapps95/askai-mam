package com.askai.mam

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

/**
 * Đọc chữ trong ảnh ngay trên máy (ML Kit, không cần mạng, không gửi ảnh đi đâu).
 * Dùng cho chế độ "📝 Chỉ gửi chữ": Măm chụp vùng như thường, đọc chữ ra rồi gửi dạng chữ
 * cho ChatGPT / Gemini / Claude, đỡ tốn lượt gửi ảnh của tài khoản AI miễn phí.
 */
object Ocr {
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    /** Ít nhất chừng này chữ cái/chữ số mới coi là "có chữ" (bỏ qua icon, số giờ lẻ tẻ). */
    private const val MIN_CHARS = 6

    /** cb chạy trên luồng chính: chữ đọc được, hoặc null nếu không thấy chữ / lỗi. */
    fun read(bmp: Bitmap, cb: (String?) -> Unit) {
        runCatching {
            recognizer.process(InputImage.fromBitmap(bmp, 0))
                .addOnSuccessListener { r ->
                    // Giữ xuống dòng như trên màn hình (ML Kit hay cắt 1 tin nhắn thành nhiều khối nên không chèn dòng trống).
                    val text = r.textBlocks.joinToString("\n") { b -> b.lines.joinToString("\n") { it.text.trim() } }.trim()
                    cb(text.takeIf { s -> s.count { it.isLetterOrDigit() } >= MIN_CHARS })
                }
                .addOnFailureListener { cb(null) }
        }.onFailure { cb(null) }
    }
}
