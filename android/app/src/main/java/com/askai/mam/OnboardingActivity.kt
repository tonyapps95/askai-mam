package com.askai.mam

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.hypot

/**
 * Lần mở app đầu tiên: 3 bước ngắn – chào → cho phép hiện trên app khác → kéo thử Măm ăn một bài mẫu.
 * Xong (hoặc bỏ qua) thì vào màn chính và không hiện lại (xem lại được từ thẻ "Mẹo hay").
 */
class OnboardingActivity : Activity() {

    companion object {
        private const val KEY_DONE = "onboard_done"
        private const val REQ_NOTIF = 11
        fun needed(p: Prefs) = !p.sp.getBoolean(KEY_DONE, false)
        fun start(a: Activity) = a.startActivity(Intent(a, OnboardingActivity::class.java))
    }

    private lateinit var prefs: Prefs
    private lateinit var t: MamTheme
    private lateinit var root: FrameLayout
    private lateinit var content: FrameLayout
    private lateinit var dots: LinearLayout
    private var step = 0
    private fun dp(v: Int) = t.dp(v)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        t = MamTheme(this)
        window.statusBarColor = t.bg
        window.navigationBarColor = t.bg
        if (!t.dark) window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR

        root = FrameLayout(this).apply { setBackgroundColor(t.bg) }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(22), dp(18), dp(22), dp(22)) }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        dots = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(dots, LinearLayout.LayoutParams(0, dp(36), 1f))
        top.addView(text(tr("Bỏ qua"), 14f, bold = true, color = t.muted).apply {
            gravity = Gravity.CENTER; setPadding(dp(12), 0, dp(4), 0)
            setOnClickListener { finishOnboarding() }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36)))
        col.addView(top)
        content = FrameLayout(this)
        col.addView(content, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(col)
        setContentView(root)
        Bars.fit(root)
        Bars.icons(window, t.bg)
        show(savedInstanceState?.getInt("step") ?: 0)
    }

    override fun onSaveInstanceState(out: Bundle) { super.onSaveInstanceState(out); out.putInt("step", step) }

    /** Măm nổi (nếu đang chạy) tạm ẩn khi đang xem hướng dẫn, để khỏi đè lên bài mẫu. */
    private var hidFloating = false

    override fun onPause() {
        super.onPause()
        if (hidFloating) { prefs.mamVisible = true; hidFloating = false }
    }

    override fun onResume() {
        super.onResume()
        if (MamCore.running && prefs.mamVisible) { prefs.mamVisible = false; hidFloating = true }
        // Quay về từ trang cài đặt quyền: cập nhật bước 2.
        if (step == 1) show(1)
    }

    @Deprecated("Activity API")
    override fun onBackPressed() { if (step > 0) show(step - 1) else super.onBackPressed() }

    private fun show(i: Int) {
        step = i
        dots.removeAllViews()
        repeat(3) { k ->
            dots.addView(View(this).apply { background = t.round(if (k <= i) t.coral else t.line, 4) },
                LinearLayout.LayoutParams(dp(if (k == i) 26 else 8), dp(8)).apply { rightMargin = dp(6) })
        }
        content.removeAllViews()
        val page = when (i) { 0 -> welcome(); 1 -> permission(); else -> practice() }
        content.addView(page, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        t.fontify(content)
        MamTheme.popIn(page, 0, 16f)
    }

    // ------------------------------------------------------------ 1. chào

    private fun welcome(): View {
        val v = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
        v.addView(View(this), LinearLayout.LayoutParams(1, 0, 0.6f))
        val box = FrameLayout(this)
        box.addView(View(this).apply { background = t.gradient(80, t.sun, t.coral, t.pink) }, FrameLayout.LayoutParams(dp(150), dp(150)))
        box.addView(MamView(this).apply { mood = MamView.Mood.HAPPY; facingLeft = false }, FrameLayout.LayoutParams(dp(150), dp(150), Gravity.CENTER))
        v.addView(box, LinearLayout.LayoutParams(dp(150), dp(150)))
        val hi = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        hi.addView(text(tr("Hi, mình là Măm"), 28f, bold = true).apply { t.style(this, 900) })
        val hand = text("👋", 28f)
        hi.addView(hand, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { leftMargin = dp(6) })
        hand.post { hand.pivotX = hand.width * 0.8f; hand.pivotY = hand.height * 0.9f; MamTheme.wave(hand) }
        v.addView(hi, lp(top = 22))
        v.addView(text(tr("Bé hỏi AI giùm bạn, ngay trên mọi app"), 15f, color = t.muted).apply { gravity = Gravity.CENTER }, lp(top = 4))

        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = t.round(t.card, 22, if (t.dark) null else t.line); setPadding(dp(16), dp(8), dp(16), dp(8)) }
        listOf(
            "👆" to tr("Kéo Măm thả lên bài viết, ảnh, tin nhắn ở Facebook, Zalo…"),
            "🔎" to tr("Măm hỏi AI giùm: có thật không, tóm tắt, dịch, giải thích"),
            "🆓" to tr("Miễn phí: dùng app ChatGPT, Gemini, Claude sẵn có"),
        ).forEach { (ic, s) ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(8), 0, dp(8)) }
            row.addView(text(ic, 20f).apply { gravity = Gravity.CENTER; background = t.round(t.chip, 12) }, LinearLayout.LayoutParams(dp(40), dp(40)).apply { rightMargin = dp(12) })
            row.addView(text(s, 14.5f, bold = true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            list.addView(row)
        }
        v.addView(list, lp(top = 22))
        v.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
        v.addView(bigButton(tr("Bắt đầu nha 🚀")) { show(1) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(54)))
        return v
    }

    // ------------------------------------------------------------ 2. cho phép

    private fun permission(): View {
        val ok = MamOverlayService.canRun(this)
        val v = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
        v.addView(View(this), LinearLayout.LayoutParams(1, 0, 0.5f))
        v.addView(text(if (ok) "✅" else "📱", 64f).apply { gravity = Gravity.CENTER })
        v.addView(text(if (ok) tr("Xong rồi, cảm ơn bạn!") else tr("Cho Măm nổi trên các app"), 25f, bold = true).apply { t.style(this, 900); gravity = Gravity.CENTER }, lp(top = 12))
        v.addView(text(
            if (ok) tr("Xong bước này là Măm sẽ ra trực ở mép màn hình. Giờ mình kéo thử một lần nha.")
            else tr("Để Măm đứng ở mép màn hình khi bạn lướt Facebook, Zalo…, Android cần bạn bật một công tắc."),
            15f, color = t.muted).apply { gravity = Gravity.CENTER }, lp(top = 6))

        if (!ok) {
            val how = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = t.round(t.card, 22, if (t.dark) null else t.line); setPadding(dp(16), dp(12), dp(16), dp(12)) }
            listOf(
                "1" to tr("Bấm \"Cho phép\" bên dưới"),
                "2" to tr("Tìm AskAI Măm, bật công tắc \"Cho phép hiển thị trên ứng dụng khác\""),
                "3" to tr("Bấm ← quay lại đây"),
            ).forEach { (n, s) ->
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(6), 0, dp(6)) }
                row.addView(text(n, 14f, bold = true, color = t.onCoral).apply { gravity = Gravity.CENTER; background = t.round(t.coral, 13) },
                    LinearLayout.LayoutParams(dp(26), dp(26)).apply { rightMargin = dp(12) })
                row.addView(text(s, 14.5f, bold = true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                how.addView(row)
            }
            v.addView(how, lp(top = 22))
            v.addView(text(tr("🔒 Măm chỉ nhìn màn hình khi bạn kéo Măm thả lên một món, và chỉ gửi đúng món đó đi."), 13f, color = t.muted).apply { gravity = Gravity.CENTER }, lp(top = 14))
        }
        v.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
        if (ok) {
            v.addView(bigButton(tr("Kéo thử Măm 😋")) { show(2) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(54)))
        } else {
            v.addView(bigButton(tr("Cho phép")) {
                askNotifications()
                runCatching { startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))) }
                    .onFailure { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(54)))
            v.addView(text(tr("Để sau, kéo thử trước"), 14f, bold = true, color = t.muted).apply {
                gravity = Gravity.CENTER; setOnClickListener { show(2) }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)).apply { topMargin = dp(4) })
        }
        if (ok) askNotifications()
        return v
    }

    /** Thông báo "Măm đang trực" có nút Ẩn/Hiện Măm: Android 13+ phải xin phép mới hiện. */
    private fun askNotifications() {
        if (Build.VERSION.SDK_INT >= 33 && !prefs.sp.getBoolean("asked_notif", false) &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            prefs.sp.edit().putBoolean("asked_notif", true).apply()
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIF)
        }
    }

    // ------------------------------------------------------------ 3. kéo thử

    private fun practice(): View {
        val v = FrameLayout(this)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(text(tr("Kéo thử Măm nè!"), 25f, bold = true).apply { t.style(this, 900) }, lp(top = 8))
        val sub = text(tr("Giữ Măm ở góc dưới, kéo thả lên bài viết bên dưới"), 15f, color = t.muted)
        col.addView(sub, lp(top = 4))

        // Bài viết mẫu (kiểu tin cần kiểm chứng hay gặp trên mạng).
        val post = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = t.round(t.card, 18, if (t.dark) null else t.line)
            setPadding(dp(14), dp(12), dp(14), dp(14))
            elevation = dp(2).toFloat()
        }
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(View(this).apply { background = t.gradient(18, Color.parseColor("#4F7CAC"), Color.parseColor("#2E4A6B")) }, LinearLayout.LayoutParams(dp(36), dp(36)).apply { rightMargin = dp(10) })
        val hn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        hn.addView(text(tr("Tin Nóng 24h"), 14.5f, bold = true))
        hn.addView(text(tr("2 giờ · 🌏"), 12f, color = t.muted))
        head.addView(hn)
        post.addView(head)
        post.addView(text(tr("KHẨN: Từ ngày 1/1, ai chưa tiêm mũi vắc-xin thứ 5 sẽ bị phạt 5 triệu đồng. Chia sẻ ngay cho người thân!!!"), 14.5f), lp(top = 10))
        post.addView(View(this).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Color.parseColor("#7FB0C4"), Color.parseColor("#3D5C80"))).apply { cornerRadius = dp(12).toFloat() }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(120)).apply { topMargin = dp(10) })
        col.addView(post, lp(top = 18))

        // Chỗ hiện kết quả sau khi ăn.
        val result = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }
        col.addView(result, lp(top = 16))
        v.addView(col)

        val size = dp(78)
        val mam = MamView(this).apply { mood = MamView.Mood.HAPPY; facingLeft = true }
        v.addView(mam, FrameLayout.LayoutParams(size, size, Gravity.BOTTOM or Gravity.END).apply { bottomMargin = dp(8) })
        val hint = text(tr("Kéo mình nè 👉"), 14f, bold = true, color = Color.WHITE).apply {
            background = t.round(Color.parseColor("#2B2220"), 14); setPadding(dp(12), dp(7), dp(12), dp(7))
        }
        v.addView(hint, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.END).apply {
            bottomMargin = dp(30); rightMargin = size + dp(8)
        })
        // Nhún nhảy cho người mới biết là kéo được.
        mam.animate().translationY(-dp(10).toFloat()).setDuration(450).withEndAction(object : Runnable {
            var up = false
            override fun run() { if (mam.isAttachedToWindow && hint.visibility == View.VISIBLE) mam.animate().translationY(if (up) -dp(10).toFloat() else 0f).setDuration(450).withEndAction(this).start().also { up = !up } }
        }).start()

        var eaten = false
        var downX = 0f; var downY = 0f; var dragging = false
        val postRect = Rect()
        val normalBg = post.background
        val hotBg = t.round(t.card, 18, t.coral).apply { setStroke(dp(3), t.coral) }
        fun over(): Boolean {
            post.getGlobalVisibleRect(postRect)
            val loc = IntArray(2); mam.getLocationOnScreen(loc)
            val cx = loc[0] + mam.width / 2; val cy = loc[1] + mam.height / 2
            return postRect.contains(cx, cy) || hypot((cx - postRect.centerX()).toFloat(), (cy - postRect.centerY()).toFloat()) < dp(40)
        }
        mam.setOnTouchListener { _, e ->
            if (eaten) return@setOnTouchListener false
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downX = e.rawX; downY = e.rawY; dragging = false; mam.animate().cancel(); mam.translationY = 0f }
                MotionEvent.ACTION_MOVE -> {
                    if (!dragging && hypot(e.rawX - downX, e.rawY - downY) > dp(6)) {
                        dragging = true; hint.visibility = View.GONE; mam.mood = MamView.Mood.DRAG
                        sub.text = tr("Thả lên bài viết là Măm ăn liền!")
                    }
                    if (dragging) {
                        mam.translationX = e.rawX - downX; mam.translationY = e.rawY - downY - dp(40)
                        val hot = over()
                        post.background = if (hot) hotBg else normalBg
                        mam.mood = if (hot) MamView.Mood.HUNGRY else MamView.Mood.DRAG
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (dragging && over()) {
                        eaten = true
                        post.background = normalBg
                        val area = Rect(); post.getGlobalVisibleRect(area)
                        Demo.gather(this, mam, Store.currentHero(this), area)
                        post.postDelayed({ post.visibility = View.INVISIBLE }, 120)
                        post.postDelayed({
                            post.visibility = View.GONE
                            mam.animate().translationX(0f).translationY(0f).setDuration(350).start()
                            showResult(result, sub)
                        }, 1300)
                    } else {
                        post.background = normalBg
                        mam.mood = MamView.Mood.HAPPY
                        mam.animate().translationX(0f).translationY(0f).setDuration(250).start()
                        if (dragging) sub.text = tr("Gần rồi! Thả Măm ngay trên bài viết nha")
                        else sub.text = tr("Giữ Măm rồi kéo lên bài viết nha 👆")
                    }
                }
            }
            true
        }
        return v
    }

    private fun showResult(result: LinearLayout, sub: TextView) {
        sub.text = tr("Ngon! 😋 Măm ăn xong là hiện các câu hỏi:")
        result.removeAllViews()
        listOf(tr("🔎  Có thật không? Kiểm chứng giúp tôi") to true, tr("📝  Tóm tắt giúp tôi") to false, tr("💡  Giải thích dễ hiểu") to false).forEach { (s, hero) ->
            result.addView(text(s, 14.5f, bold = true, color = if (hero) t.onCoral else t.ink).apply {
                gravity = Gravity.CENTER_VERTICAL; setPadding(dp(16), 0, dp(16), 0)
                background = if (hero) t.gradient(18, t.coral, t.pink, orientation = GradientDrawable.Orientation.LEFT_RIGHT) else t.round(t.chip, 18, t.chipStroke)
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)).apply { bottomMargin = dp(8) })
        }
        result.addView(text(tr("Chọn một câu là Măm mở ChatGPT / Gemini / Claude với câu hỏi điền sẵn, bạn chỉ cần bấm Gửi."), 13.5f, color = t.muted), lp(top = 2))
        result.addView(bigButton(tr("Xong! Vào app 🎉")) { finishOnboarding() }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(54)).apply { topMargin = dp(16) })
        result.visibility = View.VISIBLE
        t.fontify(result)
        MamTheme.popIn(result, 0, 16f)
        Confetti.show(root)
    }

    private fun finishOnboarding() {
        prefs.sp.edit().putBoolean(KEY_DONE, true).apply()
        if (hidFloating) { prefs.mamVisible = true; hidFloating = false }
        if (MamOverlayService.canRun(this)) { prefs.overlayOn = true; MamOverlayService.startIfAllowed(this) }
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP))
        finish()
    }

    // ------------------------------------------------------------ tiện ích

    private fun text(s: String, size: Float, bold: Boolean = false, color: Int = t.ink) = TextView(this).apply {
        text = s; textSize = size; setTextColor(color)
        t.style(this, if (bold) 800 else 500)
    }

    private fun bigButton(label: String, onClick: () -> Unit) = TextView(this).apply {
        text = label; textSize = 17f; gravity = Gravity.CENTER; setTextColor(t.onCoral)
        t.style(this, 900)
        background = t.pressable(t.gradient(27, t.coral, t.pink, orientation = GradientDrawable.Orientation.LEFT_RIGHT))
        elevation = dp(4).toFloat()
        setOnClickListener { onClick() }
        MamTheme.squishy(this)
    }

    private fun lp(top: Int = 0) = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(top) }
}
