package com.askai.mam

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo

/** Thứ nằm dưới miệng Măm. */
/** label: nhãn hiện trên khung (null = tự đoán "Hình"/"Chữ"). */
data class Target(val bounds: Rect, val text: String?, val isImage: Boolean, val label: String? = null, val fixed: Boolean = false)

/**
 * Tìm phần tử (chữ hoặc hình) nằm dưới một điểm trên màn hình bằng cây Accessibility
 * của các app khác (Zalo, Messenger...).
 */
class TargetFinder(private val service: AccessibilityService) {

    private val screen = Rect()
    private val minSide = (24 * service.resources.displayMetrics.density).toInt()

    fun find(x: Int, y: Int): Target? {
        val dm = service.resources.displayMetrics
        screen.set(0, 0, dm.widthPixels, dm.heightPixels)
        val windows = try { service.windows } catch (e: Exception) { emptyList() }
        // Cửa sổ trên cùng trước; bỏ qua lớp phủ của chính Măm.
        val ordered = windows
            .filter { it.type != AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY }
            .sortedByDescending { it.layer }
        for (w in ordered) {
            val wb = Rect(); w.getBoundsInScreen(wb)
            if (!wb.contains(x, y)) continue
            val root = w.root ?: continue
            val best = search(root, x, y)
            if (best != null) return best
            // Cửa sổ này phủ lên điểm nhưng không có gì dùng được -> vẫn dừng ở đây (đừng nhìn xuyên xuống app phía dưới).
            if (w.type == AccessibilityWindowInfo.TYPE_APPLICATION) return null
        }
        return null
    }

    private class Cand(val node: AccessibilityNodeInfo, val bounds: Rect, val area: Long, val kind: Int)

    private fun search(root: AccessibilityNodeInfo, x: Int, y: Int): Target? {
        var bestText: Cand? = null
        var bestImage: Cand? = null
        var bestLeaf: Cand? = null
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.addLast(root)
        var visited = 0
        while (stack.isNotEmpty() && visited < 3000) {
            val n = stack.removeLast(); visited++
            val b = Rect(); n.getBoundsInScreen(b)
            if (!b.contains(x, y) || !n.isVisibleToUser) continue
            val area = b.width().toLong() * b.height()
            val cls = n.className?.toString() ?: ""
            val text = n.text?.toString()?.takeIf { it.isNotBlank() }
            val isImage = cls.contains("Image", true) || cls.contains("Photo", true) ||
                cls.contains("Drawee", true) || cls.contains("Gif", true)
            val bigEnough = b.width() >= minSide && b.height() >= minSide
            if (text != null && !n.isEditable && !isMetadata(text)) {
                if (bestText == null || area < bestText.area) bestText = Cand(n, b, area, 0)
            }
            if (isImage && bigEnough) {
                if (bestImage == null || area < bestImage.area) bestImage = Cand(n, b, area, 1)
            }
            if (n.childCount == 0 && bigEnough && text == null) {
                if (bestLeaf == null || area < bestLeaf.area) bestLeaf = Cand(n, b, area, 2)
            }
            for (i in 0 until n.childCount) n.getChild(i)?.let { stack.addLast(it) }
        }
        val screenArea = screen.width().toLong() * screen.height()
        // Ảnh: phần tử có tên lớp kiểu ảnh, hoặc (Zalo hay dùng lớp tự viết) một vùng lá lớn không có chữ.
        val img = bestImage?.takeIf { it.area < screenArea * 0.85 }
            ?: bestLeaf?.takeIf {
                it.area < screenArea * 0.6 && it.bounds.width() >= minImageSide && it.bounds.height() >= minImageSide
            }
        val txt = bestText
        val txtLen = txt?.node?.text?.length ?: 0
        return when {
            // Ưu tiên hình nếu nó nhỏ hơn đoạn chữ, hoặc đoạn chữ quá ngắn (thường là chú thích phụ).
            img != null && (txt == null || img.area <= txt.area || txtLen < 25) -> Target(clip(img.bounds), null, true)
            txt != null -> Target(clip(txt.bounds), txt.node.text.toString(), false)
            else -> null
        }
    }

    private val minImageSide = (64 * service.resources.displayMetrics.density).toInt()

    /** Chữ "phụ" không nên ăn: giờ, ngày, trạng thái tin nhắn ("14:53 Hôm nay", "Đã xem"...). */
    private val metaWords = Regex(
        "(hôm nay|hôm qua|vừa xong|đã xem|đã nhận|đã gửi|đang gửi|phút|giờ|ngày|tháng|thg|today|yesterday|seen|sent|delivered|am|pm|[\\d\\s:/.,\\-])+",
        RegexOption.IGNORE_CASE
    )
    private fun isMetadata(text: String): Boolean {
        val t = text.trim()
        return t.length <= 40 && metaWords.matches(t.lowercase())
    }

    private fun clip(r: Rect): Rect = Rect(r).apply { intersect(screen) }
}
