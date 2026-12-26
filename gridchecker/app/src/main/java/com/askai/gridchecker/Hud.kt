package com.askai.gridchecker

import android.app.Activity
import android.graphics.Color
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat

const val UNDO = "Hoàn tác"
const val BACK = "Quét tiếp"

/** Chữ trên bảng và ba nút, null = ẩn. Nút giữa kèm trạng thái bấm được hay chưa. */
data class Panel(val title: String, val hint: String, val left: String?, val main: Pair<String, Boolean>?, val right: String?)

/** Chữ hướng dẫn cho từng bước kẻ khung tường. */
fun wallPanel(flow: WallFlow, ok: Boolean, material: Material): Panel = when (flow.step) {
    Step.FLOOR -> Panel("Tìm mặt sàn", "Đứng thẳng, chĩa camera xuống sàn và đưa qua lại chậm chậm.", BACK, null, null)
    Step.CORNER_A -> Panel("1/3 · Chân tường bên trái", "Đặt tâm ngắm đúng chỗ tường chạm sàn rồi chấm. Bị đồ che thì cứ ngắm vào vị trí góc phía sau.", BACK, ("Chấm góc trái" to ok), null)
    Step.CORNER_B -> Panel("2/3 · Chân tường bên phải", "Đi ngang sang phải, ngắm chỗ tường chạm sàn ở đầu kia.", UNDO, ("Chấm góc phải" to ok), null)
    Step.HEIGHT -> Panel("3/3 · Mép trên", "Ngẩng máy lên, ngắm mép trần hoặc chỗ muốn dán tới.", UNDO, ("Chốt chiều cao" to ok), null)
    Step.DONE -> {
        val wall = Wall("", flow.frame?.width?.toDouble() ?: 0.1, flow.height.toDouble(), flow.openings.toList())
        Panel("${Fmt.num(wall.w)} × ${Fmt.m(wall.h)} · ${Calc.result(listOf(wall), material).base} ${material.unit}",
            "Sai mép trên thì Hoàn tác để chốt lại. Có cửa thì trừ ra, không thì lưu luôn.", UNDO, "Trừ cửa" to true, "Lưu tường")
    }
    Step.OPEN_A -> Panel("Trừ cửa · góc thứ nhất", "Ngắm một góc của cửa hoặc cửa sổ.", UNDO, ("Chấm góc cửa" to ok), null)
    Step.OPEN_B -> Panel("Trừ cửa · góc đối diện", "Ngắm góc chéo với góc vừa chấm.", UNDO, ("Chấm góc đối" to ok), null)
}

/** Lớp giao diện đè lên camera, dùng chung cho cả hai cách đo. */
class Hud(a: Activity, camera: View, left: () -> Unit, main: () -> Unit, right: () -> Unit) {
    private val ui = Ui(a)
    val overlay = OverlayView(a)
    private val title = ui.text("", 18, Color.WHITE, true).apply { accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }
    private val hint = ui.text("", 15, 0xFFE3EAE6.toInt())
    private val undo: TextView
    private val add: TextView
    private val done: TextView
    private var shown: Panel? = null

    init {
        WindowCompat.setDecorFitsSystemWindows(a.window, false)
        a.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val glass = 0xCC101613.toInt()
        fun tap(f: () -> Unit) = { overlay.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); f() }
        undo = ui.button("", glass, Color.WHITE, null, tap(left))
        add = ui.button("", Color.parseColor("#F6C667"), Color.parseColor("#17231E"), null, tap(main))
        done = ui.button("", glass, Color.WHITE, null, tap(right))
        val top = ui.column().apply {
            background = ui.round(glass, 14); setPadding(ui.dp(16), ui.dp(12), ui.dp(16), ui.dp(12))
            addView(title); addView(hint, ui.lp(2))
        }
        val bar = ui.row().apply {
            addView(undo, ui.weight()); addView(add, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1.4f).apply { leftMargin = ui.dp(8) })
            addView(done, ui.weight(8))
        }
        val root = FrameLayout(a)
        root.addView(camera); root.addView(overlay)
        root.addView(top, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.TOP))
        root.addView(bar, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM))
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, i ->
            val b = i.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val m = ui.dp(12)
            (top.layoutParams as FrameLayout.LayoutParams).setMargins(b.left + m, b.top + m, b.right + m, 0)
            (bar.layoutParams as FrameLayout.LayoutParams).setMargins(b.left + m, 0, b.right + m, b.bottom + m)
            root.requestLayout(); i
        }
        a.setContentView(root)
    }

    fun show(p: Panel) {
        if (p == shown) return
        shown = p
        title.text = p.title; hint.text = p.hint
        hint.visibility = if (p.hint.isEmpty()) View.GONE else View.VISIBLE
        fun put(v: TextView, t: String?) { v.visibility = if (t == null) View.INVISIBLE else View.VISIBLE; if (t != null) v.text = t }
        put(undo, p.left); put(add, p.main?.first); put(done, p.right)
        val on = p.main?.second == true
        add.isEnabled = on; add.alpha = if (on) 1f else 0.5f
    }
}
