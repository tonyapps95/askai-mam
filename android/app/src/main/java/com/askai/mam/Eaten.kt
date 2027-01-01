package com.askai.mam

import android.graphics.Bitmap
import android.util.Base64
import java.io.ByteArrayOutputStream

/** Thứ Măm đã ăn: một đoạn chữ hoặc một tấm hình. */
sealed class Eaten {
    /** source: ảnh gốc khi chữ này do Măm đọc từ ảnh (chế độ Chỉ gửi chữ), để tắt chế độ thì trả lại ảnh. */
    data class Text(val text: String, val source: Bitmap? = null) : Eaten()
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
