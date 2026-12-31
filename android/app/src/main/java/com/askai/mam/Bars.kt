package com.askai.mam

import android.view.View
import android.view.Window
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/**
 * Android 15+ bắt app vẽ tràn dưới thanh trạng thái và thanh điều hướng (◀ ● ■).
 * Hàm này chừa chỗ cho các thanh đó (và bàn phím), để nút ở đáy không bị che.
 * bottomTarget: view nhận phần đệm dưới (vd thanh thẻ), để nền của nó kéo dài xuống dưới thanh điều hướng.
 */
object Bars {
    fun fit(v: View, bottomTarget: View? = null, top: Boolean = true) {
        val p = intArrayOf(v.paddingLeft, v.paddingTop, v.paddingRight, v.paddingBottom)
        val q = bottomTarget?.let { intArrayOf(it.paddingLeft, it.paddingTop, it.paddingRight, it.paddingBottom) }
        ViewCompat.setOnApplyWindowInsetsListener(v) { _, ins ->
            val b = ins.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val bottom = maxOf(b.bottom, ins.getInsets(WindowInsetsCompat.Type.ime()).bottom)
            v.setPadding(p[0] + b.left, p[1] + (if (top) b.top else 0), p[2] + b.right, p[3] + (if (q == null) bottom else 0))
            if (q != null) bottomTarget!!.setPadding(q[0], q[1], q[2], q[3] + bottom)
            WindowInsetsCompat.CONSUMED
        }
        ViewCompat.requestApplyInsets(v)
    }

    /**
     * Vẽ tràn viền trên mọi bản Android (không chỉ 15+), không dùng các API cũ đã bị bỏ
     * (statusBarColor, navigationBarColor, systemUiVisibility). Nội dung tự chừa chỗ nhờ [fit].
     */
    fun edge(w: Window, bg: Int) {
        WindowCompat.enableEdgeToEdge(w)
        icons(w, bg)
    }

    /** Icon thanh trạng thái / điều hướng: tối trên nền sáng, sáng trên nền tối (không thì trắng trên trắng). */
    fun icons(w: Window, bg: Int) {
        val light = ColorUtils.calculateLuminance(bg) > 0.5
        WindowCompat.getInsetsController(w, w.decorView).apply {
            isAppearanceLightStatusBars = light
            isAppearanceLightNavigationBars = light
        }
    }
}
