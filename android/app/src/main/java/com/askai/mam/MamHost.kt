package com.askai.mam

import android.graphics.Bitmap
import android.graphics.Rect

/** "Chủ nhà" của lõi Măm: cung cấp loại cửa sổ nổi, cách dò món và cách chụp màn hình. */
interface MamHost {
    /** Tên để màn cài đặt biết Măm đang chạy kiểu nào: "a11y" hoặc "overlay". */
    val name: String
    val overlayType: Int

    /** Món nằm dưới điểm (x, y) trên màn hình, hoặc null. */
    fun find(x: Int, y: Int): Target?

    /** Bé Mũm: dò rộng, ôm cả cụm (mặc định như find). */
    fun findWide(x: Int, y: Int): Target? = find(x, y)

    /** Bắt đầu kéo Măm (bảng vừa được cất đi nếu panelWasOpen). */
    /** Ngón tay vừa chạm vào Măm (có thể sắp kéo). */
    fun onTouchDown() {}
    fun onDragStart(panelWasOpen: Boolean) {}
    fun onDragEnd() {}
    /** Măm vừa được ẩn/hiện ngay trên màn hình (vd kéo vào nút ✕): cập nhật thông báo. */
    fun onVisibilityChanged() {}

    /**
     * Chụp ảnh món t (Măm thả ở điểm px, py). Gọi done trên luồng chính với
     * (ảnh, khung thật trên màn hình, lỗi): ảnh null nghĩa là thất bại.
     */
    fun capture(t: Target, px: Int, py: Int, done: (Bitmap?, Rect, String?) -> Unit)
}
