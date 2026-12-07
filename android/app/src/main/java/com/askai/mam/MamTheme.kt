package com.askai.mam

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.MotionEvent
import android.view.View
import android.view.animation.OvershootInterpolator
import android.widget.TextView

/**
 * Phong cách "sticker pop" của Măm: font Nunito tròn mập, màu pastel, bo góc lớn,
 * nút lún xuống khi bấm và nảy lên khi xuất hiện. Tự đổi theo chế độ sáng/tối của máy.
 */
class MamTheme(context: Context) {
    private val d = context.resources.displayMetrics.density
    val dark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    val coral = Color.parseColor("#FF7A59")
    val coralDeep = Color.parseColor("#E85A37")
    val pink = Color.parseColor("#FF5C8A")
    val sun = Color.parseColor("#FFB23F")
    val onCoral = Color.WHITE
    val bg = if (dark) Color.parseColor("#17110F") else Color.parseColor("#FFF6F1")
    val card = if (dark) Color.parseColor("#241B19") else Color.WHITE
    val ink = if (dark) Color.parseColor("#F5ECE8") else Color.parseColor("#2B2220")
    val muted = if (dark) Color.parseColor("#B5A7A2") else Color.parseColor("#7A6A66")
    val chip = if (dark) Color.parseColor("#332623") else Color.parseColor("#FFF3EE")
    val chipStroke = if (dark) Color.parseColor("#4E3A33") else Color.parseColor("#FFD8CB")
    val field = if (dark) Color.parseColor("#2F2522") else Color.parseColor("#F4EEEB")
    val line = if (dark) Color.parseColor("#3A2E2A") else Color.parseColor("#F0E3DD")
    val good = if (dark) Color.parseColor("#7BD88F") else Color.parseColor("#2E7D32")
    val bad = if (dark) Color.parseColor("#FF8A80") else Color.parseColor("#C62828")

    /** Bảng pastel cho các thẻ câu hỏi/mẹo: nền + màu chữ đậm cùng tông. */
    val pastels: List<Pair<Int, Int>> = if (dark) listOf(
        Color.parseColor("#3A2620") to Color.parseColor("#FFB49E"),   // đào
        Color.parseColor("#1E3330") to Color.parseColor("#8FE3C8"),   // mint
        Color.parseColor("#2B2540") to Color.parseColor("#C7B8FF"),   // lavender
        Color.parseColor("#1F2D3D") to Color.parseColor("#9CCBFF"),   // trời
        Color.parseColor("#3A3320") to Color.parseColor("#FFD98A"),   // chanh
    ) else listOf(
        Color.parseColor("#FFE9E1") to Color.parseColor("#C2410C"),
        Color.parseColor("#DDF7EE") to Color.parseColor("#0F766E"),
        Color.parseColor("#ECE7FF") to Color.parseColor("#5B3FD1"),
        Color.parseColor("#E0F0FF") to Color.parseColor("#1D5FB8"),
        Color.parseColor("#FFF4D6") to Color.parseColor("#A16207"),
    )

    val regular: Typeface = font(context, 500)
    val bold: Typeface = font(context, 800)
    val black: Typeface = font(context, 900)

    fun dp(v: Int) = (v * d).toInt()
    fun dpf(v: Float) = v * d

    fun round(color: Int, radiusDp: Int, stroke: Int? = null) = GradientDrawable().apply {
        setColor(color); cornerRadius = radiusDp * d
        if (stroke != null) setStroke(dp(1), stroke)
    }

    fun gradient(radiusDp: Int, vararg colors: Int, orientation: GradientDrawable.Orientation = GradientDrawable.Orientation.TL_BR) =
        GradientDrawable(orientation, colors).apply { cornerRadius = radiusDp * d }

    /** Nền bo tròn có hiệu ứng gợn khi chạm. */
    fun pressable(color: Int, radiusDp: Int, stroke: Int? = null): Drawable =
        RippleDrawable(ColorStateList.valueOf((coral and 0x00FFFFFF) or 0x40000000), round(color, radiusDp, stroke), null)

    fun pressable(bgDrawable: Drawable): Drawable =
        RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), bgDrawable, null)

    /** Gán font Nunito theo độ đậm. */
    fun style(tv: TextView, weight: Int = 500): TextView {
        tv.typeface = when { weight >= 900 -> black; weight >= 700 -> bold; else -> regular }
        tv.includeFontPadding = false
        return tv
    }

    /** Đổi mọi chữ còn dùng font hệ thống sang Nunito (đậm giữ đậm). */
    fun fontify(v: View) {
        if (v is TextView && v.typeface != regular && v.typeface != bold && v.typeface != black) {
            v.typeface = if (v.typeface?.isBold == true) bold else regular
        }
        if (v is android.view.ViewGroup) for (i in 0 until v.childCount) fontify(v.getChildAt(i))
    }

    companion object {
        private val cache = HashMap<Int, Typeface>()

        fun font(context: Context, weight: Int): Typeface = synchronized(cache) {
            cache.getOrPut(weight) {
                runCatching {
                    Typeface.Builder(context.assets, "fonts/nunito.ttf")
                        .setFontVariationSettings("'wght' $weight").build()
                }.getOrNull() ?: Typeface.create(Typeface.DEFAULT, if (weight >= 700) Typeface.BOLD else Typeface.NORMAL)
            }
        }

        /** Nút lún xuống khi đè tay, bật lại khi thả (vẫn giữ click và ripple). */
        @SuppressLint("ClickableViewAccessibility")
        fun squishy(v: View): View {
            v.setOnTouchListener { view, e ->
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> view.animate().scaleX(0.94f).scaleY(0.94f).setDuration(90).start()
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                        view.animate().scaleX(1f).scaleY(1f).setDuration(260).setInterpolator(OvershootInterpolator(3f)).start()
                }
                false
            }
            return v
        }

        /** Xuất hiện kiểu nảy: phóng từ nhỏ + trồi lên, trễ theo thứ tự. */
        fun popIn(v: View, delayMs: Long = 0, fromY: Float = 24f) {
            v.alpha = 0f; v.scaleX = 0.85f; v.scaleY = 0.85f; v.translationY = fromY * v.resources.displayMetrics.density
            v.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f)
                .setStartDelay(delayMs).setDuration(380).setInterpolator(OvershootInterpolator(1.6f)).start()
        }

        /** Lắc nhẹ (vd bàn tay vẫy chào). */
        fun wave(v: View) {
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 1400; repeatCount = ValueAnimator.INFINITE; startDelay = 400
                addUpdateListener {
                    val p = it.animatedValue as Float
                    v.rotation = if (p < 0.5f) 18f * kotlin.math.sin(p * 4 * Math.PI).toFloat() else 0f
                }
                start()
            }
        }
    }
}
