package com.askai.gridchecker

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.TextView

/** Vài hàm dựng giao diện dùng chung. */
class Ui(private val c: Context) {
    private val d = c.resources.displayMetrics.density
    fun dp(v: Int) = (v * d).toInt()
    fun color(id: Int) = c.getColor(id)

    fun round(color: Int, r: Int, stroke: Int? = null) = GradientDrawable().apply {
        setColor(color); cornerRadius = r * d; if (stroke != null) setStroke(dp(1), stroke)
    }

    fun text(s: CharSequence, sp: Int, col: Int = color(R.color.ink), bold: Boolean = false) = TextView(c).apply {
        text = s; textSize = sp.toFloat(); setTextColor(col); if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    fun button(s: String, bg: Int, fg: Int, stroke: Int? = null, click: () -> Unit) = text(s, 16, fg, true).apply {
        gravity = Gravity.CENTER; minHeight = dp(52); setPadding(dp(16), dp(10), dp(16), dp(10))
        background = RippleDrawable(ColorStateList.valueOf(0x33888888), round(bg, 12, stroke), null)
        isFocusable = true
        accessibilityDelegate = asButton
        setOnClickListener { click() }
    }

    fun primary(s: String, click: () -> Unit) = button(s, color(R.color.brand), color(R.color.on_brand), null, click)
    fun secondary(s: String, click: () -> Unit) = button(s, color(R.color.card), color(R.color.brand), color(R.color.line), click)

    fun column() = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
    fun row() = LinearLayout(c).apply { gravity = Gravity.CENTER_VERTICAL }
    fun card() = column().apply { background = round(color(R.color.card), 14, color(R.color.line)); setPadding(dp(16), dp(14), dp(16), dp(14)) }

    fun lp(top: Int = 0) = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(top) }
    fun weight(left: Int = 0) = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { leftMargin = dp(left) }

    private companion object {
        val asButton = object : View.AccessibilityDelegate() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: android.view.accessibility.AccessibilityNodeInfo) {
                super.onInitializeAccessibilityNodeInfo(host, info); info.className = "android.widget.Button"
            }
        }
    }
}
