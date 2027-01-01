package com.askai.mam

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.animation.OvershootInterpolator
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Lõi của Măm: bong bóng nổi trên mọi app, kéo thả lên chữ/hình, "ăn" nội dung rồi hỏi AI.
 * Chạy được dưới hai "chủ nhà" (MamHost): dịch vụ Trợ năng (đọc chữ chính xác)
 * hoặc dịch vụ nổi thường (chỉ cần quyền hiện trên app khác + chụp màn hình).
 */
class MamCore(private val ctx: Context, private val host: MamHost) : PanelView.Callbacks {

    private lateinit var wm: WindowManager
    private lateinit var prefs: Prefs
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()

    private lateinit var mam: MamView
    private lateinit var mamLp: WindowManager.LayoutParams
    private var mamHiddenForTyping = false
    private var highlight: HighlightView? = null
    private var panel: PanelView? = null
    private var panelLp: WindowManager.LayoutParams? = null

    private val items = mutableListOf<Eaten>()
    /** Khung của món chữ vừa ăn, để có thể chụp lại thành ảnh nếu người dùng muốn. */
    private var lastTextBounds: Rect? = null
    private var claude: ClaudeClient? = null
    private var claudeKey = ""
    /** Tăng mỗi lần đóng phiên, để bỏ qua kết quả trả về muộn của phiên cũ. */
    private var session = 0

    // ---- Ăn nhiều món ----
    /** Ngón tay đang kéo Măm. */
    private var dragActive = false
    /** Số món đang bay vào miệng (chưa nuốt xong). */
    private var pendingEats = 0
    /** Chế độ gom món: bảng ẩn, ăn xong không bật bảng, chạm Măm để hỏi. */
    private var collecting = false
    /** Danh sách món đã đổi từ lần mở bảng gần nhất (cần gợi ý lại). */
    private var dirty = false

    private val d get() = ctx.resources.displayMetrics.density
    private val mamSize get() = (72 * d).toInt()

    // ------------------------------------------------------------------ vòng đời

    companion object {
        /** Lõi Măm đang chạy (dưới chủ nhà nào), null = không chạy. Dùng cho màn cài đặt và ô thông báo. */
        @Volatile var runningHost: String? = null
            private set
        val running get() = runningHost != null
    }

    fun start() {
        wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        prefs = Prefs(ctx)
        createHighlight()
        addMam()
        prefs.sp.registerOnSharedPreferenceChangeListener(visibilityListener)
        applyVisibility()
        runningHost = host.name
        MamTile.refresh(ctx)
    }

    /** Giữ tham chiếu mạnh: SharedPreferences chỉ giữ listener bằng tham chiếu yếu. */
    private val visibilityListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == Prefs.KEY_VISIBLE) main.post { applyVisibility() }
    }

    /** Ẩn/hiện bong bóng Măm theo nút bật/tắt (thanh thông báo hoặc trong app). */
    private fun applyVisibility() {
        if (prefs.mamVisible) {
            mam.visibility = android.view.View.VISIBLE
            updateCoach(mamLp.x, mamLp.y)
        } else {
            if (panel != null || items.isNotEmpty()) onClose()
            clearHighlight()
            highlight?.showCoach(null, true)
            mam.visibility = android.view.View.GONE
        }
    }

    fun onConfigurationChanged() {
        if (!::mam.isInitialized) return
        main.postDelayed({
            runCatching {
                dockAt(prefs.dockLeft, mamLp.y, animate = false)
                wm.updateViewLayout(mam, mamLp)
            }
        }, 300)
    }

    fun stop() {
        if (runningHost == host.name) runningHost = null
        if (::prefs.isInitialized) prefs.sp.unregisterOnSharedPreferenceChangeListener(visibilityListener)
        MamTile.refresh(ctx)
        removePanel()
        highlight?.let { runCatching { wm.removeView(it) } }
        if (::mam.isInitialized) runCatching { wm.removeView(mam) }
        worker.shutdownNow()
    }

    private fun screen(): Rect = if (android.os.Build.VERSION.SDK_INT >= 30) wm.currentWindowMetrics.bounds else wm.screenBounds()

    private fun overlayParams(w: Int, h: Int, flags: Int) = WindowManager.LayoutParams(
        w, h, host.overlayType,
        flags or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
    }

    // ------------------------------------------------------------------ Măm

    @SuppressLint("ClickableViewAccessibility")
    private fun addMam() {
        mam = MamView(ctx)
        mamLp = overlayParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        )
        val s = screen()
        val y = prefs.dockY.takeIf { it >= 0 } ?: (s.height() * 0.4f).toInt()
        dockAt(prefs.dockLeft, y, animate = false)
        wm.addView(mam, mamLp)
        mam.setOnTouchListener(DragHandler())
    }

    private fun dockX(left: Boolean): Int = if (left) -(mamSize * 0.3f).toInt() else screen().width() - (mamSize * 0.7f).toInt()

    private fun dockAt(left: Boolean, y: Int, animate: Boolean) {
        val s = screen()
        val ty = y.coerceIn(s.height() / 10, s.height() * 8 / 10)
        mam.facingLeft = !left
        prefs.dockLeft = left; prefs.dockY = ty
        if (!animate) { mamLp.x = dockX(left); mamLp.y = ty; updateCoach(mamLp.x, ty); updateTray(mamLp.x, ty); return }
        val fromX = mamLp.x; val fromY = mamLp.y; val toX = dockX(left)
        updateCoach(toX, ty); updateTray(toX, ty)
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 350; interpolator = OvershootInterpolator(1.2f)
            addUpdateListener {
                val f = it.animatedValue as Float
                mamLp.x = (fromX + (toX - fromX) * f).toInt(); mamLp.y = (fromY + (ty - fromY) * f).toInt()
                runCatching { wm.updateViewLayout(mam, mamLp) }
            }
            start()
        }
    }

    /** Lời nhắc lần đầu: hiện cạnh Măm cho tới khi Măm ăn món đầu tiên. */
    private fun updateCoach(x: Int, y: Int) {
        val h = highlight ?: return
        val show = !prefs.coachDone && prefs.mamVisible && panel == null
        h.showCoach(if (show) Rect(x, y, x + mamSize, y + mamSize) else null, !prefs.dockLeft)
    }

    /** Bong bóng nhỏ cạnh Măm khi đang gom món: "🍱 3 món · chạm mình để hỏi". */
    private fun updateTray(x: Int, y: Int) {
        val h = highlight ?: return
        val text = when {
            !collecting || dragActive -> null
            items.isEmpty() -> tr("Kéo mình lên các món\nmuốn hỏi chung nha 🍱")
            else -> trf("🍱 {0} món · chạm mình\nđể hỏi AI nha!", items.size)
        }
        h.showTray(if (text != null) Rect(x, y, x + mamSize, y + mamSize) else null, !prefs.dockLeft, text)
    }

    private fun haptic(kind: Int) {
        @Suppress("DEPRECATION")
        mam.performHapticFeedback(kind, android.view.HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING)
    }

    /** Tâm Măm (cũng là "miệng" để dò mục tiêu) theo toạ độ màn hình. */
    private fun mamCenter(): Pair<Int, Int> {
        val loc = IntArray(2); mam.getLocationOnScreen(loc)
        return Pair(loc[0] + mam.width / 2, loc[1] + mam.height / 2)
    }

    /** Các món đã ăn trong lần kéo hiện tại (để không ăn lại; sét của Lôi Cầu cũng ghi vào đây). */
    private val eatenBounds = mutableListOf<Rect>()

    private inner class DragHandler : android.view.View.OnTouchListener {
        private val slop = ViewConfiguration.get(ctx).scaledTouchSlop
        private var downX = 0f; private var downY = 0f
        private var dragging = false
        private var lastFind = 0L
        private var target: Target? = null
        /** Panel đang mở trước khi kéo (để mở lại nếu không ăn gì). */
        private var panelWasOpen = false
        /** Số món ăn được trong lần kéo này (giữ Măm trên món ~1 giây là ăn, không cần thả tay). */
        private var ateThisDrag = 0
        private var dwellBounds: Rect? = null
        private var dwellStart = 0L
        /** Chỗ ngón tay lúc bắt đầu giữ: lướt qua (dù chậm) thì không tính là giữ. */
        private var dwellX = 0f; private var dwellY = 0f
        private val dwellGrace get() = if (heroStyle == Hero.Style.SWAT) 80L else 250L
        private val dwellMs get() = if (heroStyle == Hero.Style.SWAT) 420L else 900L
        private var heroStyle = Hero.Style.CHOMP
        /** Măm đang nằm trên nút ✕ dưới đáy: thả tay là ẩn Măm. */
        private var overDismiss = false
        private var dragStartY = 0
        private fun dismissPoint(): Pair<Float, Float> { val s = screen(); return Pair(s.width() / 2f, s.height() - 110 * d) }
        /** Vệt kéo của Ông Ba (toạ độ miệng), để nhận ra lúc khép vòng lưới. */
        private val trail = ArrayList<Float>()
        private var trailLen = FloatArray(0)
        private val dwellTick = object : Runnable {
            override fun run() {
                if (!dragActive) return
                val t = target
                val b = dwellBounds
                if (heroStyle != Hero.Style.GRAVITY && heroStyle != Hero.Style.WATER && heroStyle != Hero.Style.WIND && t != null && b != null && t.bounds == b && eatenBounds.none { it == b } && pendingEats == 0) {
                    val el = SystemClock.uptimeMillis() - dwellStart
                    highlight?.progress = ((el - dwellGrace).toFloat() / (dwellMs - dwellGrace)).coerceIn(0f, 1f)
                    if (el >= dwellMs) {
                        eatenBounds += Rect(b); ateThisDrag++
                        highlight?.progress = 0f
                        eat(t)
                    }
                } else highlight?.progress = 0f
                main.postDelayed(this, 40)
            }
        }
        private val longPress = Runnable {
            if (!dragging) {
                ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }

        override fun onTouch(v: android.view.View, e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY; dragging = false; target = null
                    host.onTouchDown()
                    main.postDelayed(longPress, 650)
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!dragging && hypot(e.rawX - downX, e.rawY - downY) > slop) {
                        dragging = true
                        main.removeCallbacks(longPress)
                        mam.mood = MamView.Mood.DRAG
                        highlight?.showCoach(null, true)
                        // Cất bảng đi để thấy hết nội dung bên dưới, kéo qua nhiều món cho dễ.
                        panel?.releaseKeyboard()
                        panelWasOpen = panel?.visibility == android.view.View.VISIBLE
                        panel?.visibility = android.view.View.GONE
                        dragActive = true; ateThisDrag = 0; eatenBounds.clear(); dwellBounds = null
                        heroStyle = hero().style; trail.clear()
                        overDismiss = false; dragStartY = mamLp.y
                        dismissPoint().let { (x, y) -> highlight?.showDismiss(x, y, 1) }
                        host.onDragStart(panelWasOpen)
                        updateTray(0, 0)
                        main.post(dwellTick)
                    }
                    if (dragging && hypot(e.rawX - dwellX, e.rawY - dwellY) > 14 * d) {
                        dwellX = e.rawX; dwellY = e.rawY; dwellStart = SystemClock.uptimeMillis(); highlight?.progress = 0f
                    }
                    if (dragging) {
                        // Măm nằm phía trên ngón tay một chút để ngón tay không che mất mục tiêu.
                        mamLp.x = (e.rawX - mamSize / 2f).toInt()
                        mamLp.y = (e.rawY - mamSize / 2f - 48 * d).toInt()
                        mam.facingLeft = e.rawX > screen().width() / 2f
                        // Nút ✕ dưới đáy: Măm lại gần là bị hút vào nút, thả tay là ẩn.
                        val (dx, dy) = dismissPoint()
                        val near = hypot(e.rawX - dx, e.rawY - 48 * d - dy) < (if (overDismiss) 80 else 64) * d
                        if (near != overDismiss) {
                            overDismiss = near
                            highlight?.showDismiss(dx, dy, if (near) 2 else 1)
                            if (near) {
                                haptic(android.view.HapticFeedbackConstants.LONG_PRESS)
                                target = null; dwellBounds = null; clearHighlight(); highlight?.progress = 0f
                                trail.clear(); highlight?.showNetTrail(null, false)
                                mam.mood = MamView.Mood.IDLE
                            } else mam.mood = MamView.Mood.DRAG
                        }
                        if (overDismiss) {
                            mamLp.x = (dx - mamSize / 2f).toInt(); mamLp.y = (dy - mamSize / 2f).toInt()
                            wm.updateViewLayout(mam, mamLp)
                            return true
                        }
                        wm.updateViewLayout(mam, mamLp)
                        val now = System.currentTimeMillis()
                        if (now - lastFind > 70) {
                            lastFind = now
                            val (cx, cy) = Pair(e.rawX.toInt(), (e.rawY - 48 * d).toInt())
                            val prev = target
                            target = when (heroStyle) {
                                Hero.Style.GRAVITY -> Target(screen(), null, true, tr("🌀 Hút cả màn hình"), fixed = true)
                                Hero.Style.WATER -> waterTarget(cy)
                                Hero.Style.WIND -> windTarget(cy)
                                Hero.Style.HUG -> host.findWide(cx, cy)
                                else -> host.find(cx, cy)
                            }
                            if (heroStyle == Hero.Style.NET) netTrack(cx.toFloat(), cy.toFloat())
                            val t = target
                            val eaten = t != null && eatenBounds.any { it == t.bounds }
                            highlight?.target = t?.bounds
                            highlight?.label = t?.let { if (eaten) tr("✓ Đã ăn") else it.label ?: if (it.isImage || it.text.isNullOrBlank()) tr("Hình") else tr("Chữ") }
                            // Rung nhẹ khi Măm vừa "ngửi" thấy món mới.
                            if (t != null && t.bounds != prev?.bounds) haptic(android.view.HapticFeedbackConstants.CLOCK_TICK)
                            if (t?.bounds != dwellBounds) { dwellBounds = t?.bounds?.let { Rect(it) }; dwellStart = SystemClock.uptimeMillis(); highlight?.progress = 0f }
                            if (pendingEats == 0) mam.mood = if (target != null && !eaten) MamView.Mood.HUNGRY else MamView.Mood.DRAG
                        }
                    }
                }
                MotionEvent.ACTION_CANCEL -> {
                    main.removeCallbacks(longPress)
                    clearHighlight()
                    if (dragging) { endDrag(); afterDrag(e.rawX) }
                }
                MotionEvent.ACTION_UP -> {
                    main.removeCallbacks(longPress)
                    if (!dragging) { onMamTapped(); return true }
                    val dismissed = overDismiss
                    endDrag()
                    if (dismissed) { hideByDismiss(dragStartY); return true }
                    val cx = e.rawX.toInt(); val cy = (e.rawY - 48 * d).toInt()
                    val s = screen()
                    val nearEdge = e.rawX < 56 * d || e.rawX > s.width() - 56 * d
                    // Hắc Tinh: thả ở mép = huỷ (không hút).
                    val t = if (heroStyle == Hero.Style.WATER) waterTarget(cy)
                            else if (heroStyle == Hero.Style.WIND) windTarget(cy)
                            else if (heroStyle == Hero.Style.GRAVITY && nearEdge) null
                            else target ?: if (heroStyle == Hero.Style.HUG) host.findWide(cx, cy) else host.find(cx, cy)
                    val already = t != null && eatenBounds.any { it == t.bounds }
                    when {
                        // Đã ăn trong lúc kéo rồi thả ở mép màn hình = xong, không đớp thêm.
                        ateThisDrag > 0 && nearEdge -> afterDrag(e.rawX)
                        t != null && !already -> eat(t)
                        ateThisDrag > 0 || already -> afterDrag(e.rawX)
                        !nearEdge -> {
                            // Không nhận ra phần tử nào: ăn một vùng vuông quanh miệng Măm.
                            val half = (150 * d).toInt()
                            eat(Target(Rect(cx - half, cy - half, cx + half, cy + half).apply { intersect(s) }, null, true))
                        }
                        else -> {
                            clearHighlight()
                            mam.mood = MamView.Mood.IDLE
                            dockAt(e.rawX < s.width() / 2f, mamLp.y, animate = true)
                            if (panelWasOpen) panel?.visibility = android.view.View.VISIBLE
                            updateTray(mamLp.x, mamLp.y)
                        }
                    }
                }
            }
            return true
        }

        /** Ông Ba: ghi vệt kéo; vệt quay lại gần chỗ cũ (đã đi đủ xa, đủ rộng) = khép vòng → quăng lưới. */
        private fun netTrack(x: Float, y: Float) {
            val n = trail.size / 2
            if (n > 0 && hypot(x - trail[trail.size - 2], y - trail[trail.size - 1]) < 6 * d) return
            trail += x; trail += y
            val m = trail.size / 2
            if (trailLen.size < m) trailLen = trailLen.copyOf(m * 2)
            trailLen[m - 1] = if (m == 1) 0f else trailLen[m - 2] + hypot(x - trail[trail.size - 4], y - trail[trail.size - 3])
            var closedAt = -1
            if (pendingEats == 0) for (i in 0 until m - 3) {
                if (trailLen[m - 1] - trailLen[i] < 200 * d) break
                if (hypot(x - trail[i * 2], y - trail[i * 2 + 1]) < 40 * d) { closedAt = i; break }
            }
            if (closedAt < 0) {
                // Giữ vệt gần đây (đủ cho một vòng lớn).
                if (m > 160) { trail.subList(0, 40).clear(); trailLen = trailLen.copyOfRange(20, trailLen.size).copyOf(trailLen.size) }
                highlight?.showNetTrail(trail.toList(), false)
                return
            }
            val loop = trail.subList(closedAt * 2, trail.size).toList()
            var x0 = Float.MAX_VALUE; var y0 = Float.MAX_VALUE; var x1 = -Float.MAX_VALUE; var y1 = -Float.MAX_VALUE
            for (k in loop.indices step 2) { x0 = minOf(x0, loop[k]); x1 = maxOf(x1, loop[k]); y0 = minOf(y0, loop[k + 1]); y1 = maxOf(y1, loop[k + 1]) }
            trail.clear()
            if (x1 - x0 < 50 * d || y1 - y0 < 40 * d) { highlight?.showNetTrail(null, false); return }
            highlight?.showNetTrail(loop, true)
            Sfx.play(ctx, Sfx.Kind.NET_THROW)
            haptic(android.view.HapticFeedbackConstants.CONFIRM)
            val r = Rect(x0.toInt(), y0.toInt(), x1.toInt(), y1.toInt()).apply { intersect(screen()) }
            eatenBounds += Rect(r); ateThisDrag++
            main.postDelayed({ eat(Target(r, null, true, tr("Mẻ lưới"), fixed = true)) }, 220)
        }

        private fun endDrag() {
            trail.clear(); highlight?.showNetTrail(null, false)
            overDismiss = false
            highlight?.showDismiss(0f, 0f, 0)
            dragActive = false
            host.onDragEnd()
            main.removeCallbacks(dwellTick)
            highlight?.progress = 0f
        }

        /** Thả tay mà không có món mới: mở kết quả cho các món đã ăn trong lúc kéo, hoặc quay về như cũ. */
        private fun afterDrag(rawX: Float) {
            clearHighlight()
            if (pendingEats > 0) return   // món cuối còn đang bay, nuốt xong sẽ tự mở bảng
            if (ateThisDrag > 0) { finishEating(); return }
            mam.mood = MamView.Mood.IDLE
            dockAt(rawX < screen().width() / 2f, mamLp.y, animate = true)
            if (panelWasOpen) panel?.visibility = android.view.View.VISIBLE
        }
    }

    /** Kéo Măm vào nút ✕: ẩn Măm (bật lại ở thanh thông báo, ô cài đặt nhanh hoặc trong app). */
    private fun hideByDismiss(startY: Int) {
        clearHighlight()
        mam.mood = MamView.Mood.IDLE
        dockAt(prefs.dockLeft, startY, animate = false)
        runCatching { wm.updateViewLayout(mam, mamLp) }
        prefs.mamVisible = false
        applyVisibility()
        MamTile.refresh(ctx)
        host.onVisibilityChanged()
        Toast.makeText(ctx, tr("Đã ẩn Măm 🙈\nMuốn gọi lại: kéo thanh thông báo xuống → \"Hiện Măm\""), Toast.LENGTH_LONG).show()
    }

    private fun onMamTapped() {
        if (collecting || (dirty && items.isNotEmpty())) {
            collecting = false
            if (items.isEmpty()) { updateTray(mamLp.x, mamLp.y); panel?.visibility = android.view.View.VISIBLE; return }
            openResults(); return
        }
        val p = panel
        if (p != null) { p.visibility = if (p.visibility == android.view.View.VISIBLE) android.view.View.GONE else android.view.View.VISIBLE; return }
        Toast.makeText(ctx, tr("Kéo Măm thả lên hình hoặc chữ để hỏi AI 😋\nNhấn giữ Măm để mở cài đặt."), Toast.LENGTH_SHORT).show()
    }

    // ------------------------------------------------------------------ ăn

    /** Lớp tô viền tạo sẵn một lần, nằm dưới Măm (không nhận chạm), để không phải gỡ Măm khi đang kéo. */
    private fun createHighlight() {
        val h = HighlightView(ctx)
        val lp = overlayParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        )
        wm.addView(h, lp)
        highlight = h
    }

    private fun clearHighlight() { highlight?.target = null }

    /** Đưa Măm lên lớp trên cùng (chỉ gọi khi không có ngón tay đang chạm Măm). */
    private fun bringMamToFront() {
        runCatching { wm.removeView(mam); wm.addView(mam, mamLp) }
    }

    private fun eat(t: Target) {
        pendingEats++
        val (mx, my) = mamCenter()
        val mouthX = (if (mam.facingLeft) mx - mam.width * 0.3f else mx + mam.width * 0.3f)
        highlight?.target = null
        mam.mood = MamView.Mood.HUNGRY

        val style = hero().style
        if (style == Hero.Style.ZAP) { pendingEats--; eatZap(t, mouthX, my.toFloat()); return }
        val (toX, toY) = if (style == Hero.Style.GRAVITY) mx.toFloat() to my.toFloat() else mouthX to my.toFloat()
        if (!t.isImage && !t.text.isNullOrBlank()) {
            lastTextBounds = Rect(t.bounds)
            playEatSound(style)
            highlight?.fly(t.bounds, null, toX, toY, style) { swallow(Eaten.Text(t.text)) }
            return
        }
        host.capture(t, mx, my) { crop, bounds, err ->
            if (crop == null) { failEat(err ?: tr("Không cắt được ảnh 😕")); return@capture }
            playEatSound(style)
            if (style == Hero.Style.GRAVITY) haptic(android.view.HapticFeedbackConstants.LONG_PRESS)
            highlight?.fly(bounds, crop, toX, toY, style) { swallowCapture(crop, bounds) }
        }
    }

    private fun hero() = Store.currentHero(ctx)

    /** Phong Cầu: vùng từ đỉnh màn hình tới chỗ thả (ít nhất 90dp). */
    private fun windTarget(y: Int): Target {
        val s = screen()
        val bottom = y.coerceIn(s.top + (90 * d).toInt(), s.bottom)
        return Target(Rect(s.left, s.top, s.right, bottom), null, true, tr("🌪️ Cuốn từ đây lên"), fixed = true)
    }

    /** Thuỷ Cầu: vùng từ chỗ thả xuống tới đáy màn hình (ít nhất 90dp). */
    private fun waterTarget(y: Int): Target {
        val s = screen()
        val top = y.coerceIn(s.top, s.bottom - (90 * d).toInt())
        return Target(Rect(s.left, top, s.right, s.bottom), null, true, tr("🌊 Cuốn từ đây xuống"), fixed = true)
    }

    // ------------------------------------------------------------------ Lôi Cầu: sét giật dây chuyền

    /** Từ món đầu, dò các món kề ngay trên và dưới (bong bóng chat, bài viết, hình), tối đa 5 món. */
    private fun zapChain(first: Target): List<Target> {
        val s = screen()
        val list = mutableListOf(first)
        val maxArea = 0.35f * s.width() * s.height()
        fun overlaps(a: Rect, b: Rect): Boolean {
            val i = Rect(); if (!i.setIntersect(a, b)) return false
            val small = minOf(a.width() * a.height(), b.width() * b.height()).coerceAtLeast(1)
            return i.width() * i.height() > 0.3f * small
        }
        fun usable(t: Target?) = t != null && t.bounds.width() * t.bounds.height() < maxArea &&
            list.none { overlaps(it.bounds, t.bounds) } && eatenBounds.none { overlaps(it, t.bounds) }
        val xs = { r: Rect -> listOf(r.centerX(), s.width() / 4, s.width() / 2, s.width() * 3 / 4) }
        val cur = arrayOf(first.bounds, first.bounds)            // [lên, xuống]
        val open = booleanArrayOf(true, true)
        var turn = 0
        while (list.size < 5 && (open[0] || open[1])) {
            val dir = turn % 2; turn++
            if (!open[dir]) continue
            val from = cur[dir]
            var found: Target? = null
            var gap = 6 * d
            while (found == null && gap <= 90 * d) {
                val y = (if (dir == 0) from.top - gap else from.bottom + gap).toInt()
                if (y < s.top + 28 * d || y > s.bottom - 56 * d) break
                for (x in xs(from)) { val t = host.find(x, y); if (usable(t)) { found = t; break } }
                gap += 14 * d
            }
            if (found == null) open[dir] = false else { list += found; cur[dir] = found.bounds }
        }
        return list
    }

    private fun eatZap(first: Target, toX: Float, toY: Float) {
        val chain = zapChain(first)
        chain.forEach { b -> if (eatenBounds.none { it == b.bounds }) eatenBounds += Rect(b.bounds) }
        pendingEats += chain.size
        highlight?.target = null
        mam.mood = MamView.Mood.HUNGRY
        val (mx, my) = mamCenter()
        val got = ArrayList<Triple<Rect, Bitmap?, Eaten>>()
        var lastErr: String? = null
        fun next(i: Int) {
            if (i < chain.size) {
                val t = chain[i]
                if (!t.isImage && !t.text.isNullOrBlank()) {
                    lastTextBounds = Rect(t.bounds)
                    got += Triple(Rect(t.bounds), null, Eaten.Text(t.text)); next(i + 1); return
                }
                host.capture(t, mx, my) { crop, bounds, err ->
                    if (crop != null) got += Triple(bounds, crop, Eaten.Image(crop)) else lastErr = err
                    next(i + 1)
                }
                return
            }
            val missed = chain.size - got.size
            if (got.isEmpty()) { pendingEats -= chain.size - 1; failEat(lastErr ?: tr("Không cắt được ảnh 😕")); return }
            pendingEats -= missed
            playEatSound(Hero.Style.ZAP)
            haptic(android.view.HapticFeedbackConstants.LONG_PRESS)
            highlight?.zap(got.map { it.first to it.second }, toX, toY) {
                got.forEach { (b, crop, item) -> if (item is Eaten.Image && crop != null) swallowCapture(crop, b) else swallow(item) }
            }
        }
        next(0)
    }

    private fun playEatSound(style: Hero.Style) = Sfx.play(ctx, when (style) {
        Hero.Style.CHOMP -> Sfx.Kind.CHOMP
        Hero.Style.SWAT -> Sfx.Kind.SWAT
        Hero.Style.NET -> Sfx.Kind.NET_CATCH
        Hero.Style.HUG -> Sfx.Kind.HUG
        Hero.Style.GRAVITY -> Sfx.Kind.GRAVITY
        Hero.Style.ZAP -> Sfx.Kind.ZAP
        Hero.Style.WATER -> Sfx.Kind.WATER
        Hero.Style.FIRE -> Sfx.Kind.FIRE
        Hero.Style.WIND -> Sfx.Kind.WIND
        Hero.Style.EARTH -> Sfx.Kind.EARTH
        Hero.Style.LIGHT -> Sfx.Kind.LIGHT
        Hero.Style.DARK -> Sfx.Kind.DARK
    })

    /** Ẩn Măm và bảng (để không lọt vào ảnh chụp màn hình). */
    fun setOverlaysHidden(hidden: Boolean) {
        val a = if (hidden) 0f else 1f
        mam.alpha = a; panel?.alpha = a
    }

    /** Khung Măm hiện tại trên màn hình (để che khỏi ảnh chụp). */
    fun mamRect(): Rect = Rect(mamLp.x, mamLp.y, mamLp.x + mamSize, mamLp.y + mamSize)

    val handler get() = main

    private fun failEat(msg: String) {
        android.util.Log.w("Mam", "failEat: $msg")
        pendingEats = (pendingEats - 1).coerceAtLeast(0)
        if (!dragActive) clearHighlight()
        mam.mood = MamView.Mood.SAD
        Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
        main.postDelayed({ if (mam.mood == MamView.Mood.SAD) mam.mood = if (dragActive) MamView.Mood.DRAG else MamView.Mood.IDLE }, 1500)
        if (!dragActive && pendingEats == 0) {
            if (items.isNotEmpty() && dirty) finishEating()
            else {
                dockAt(mamLp.x + mamSize / 2 < screen().width() / 2, mamLp.y, animate = true)
                if (!collecting && items.isNotEmpty()) panel?.visibility = android.view.View.VISIBLE
                updateTray(mamLp.x, mamLp.y)
            }
        }
    }

    /** Măm nuốt xong một món. Đang kéo hoặc đang gom món thì chỉ cất vào bụng; xong hết mới mở bảng. */
    /** Bấm "📷 Lấy dạng ảnh": lần ăn kế tiếp giữ nguyên ảnh dù đang bật "Chỉ gửi chữ". */
    private var forceImageOnce = false

    /**
     * Ảnh vừa chụp: bật "📝 Chỉ gửi chữ" thì đọc chữ trong ảnh và nuốt dạng chữ (đỡ tốn lượt gửi ảnh
     * của tài khoản AI miễn phí); không thấy chữ nào thì vẫn giữ ảnh và báo cho người dùng.
     */
    private fun swallowCapture(crop: Bitmap, bounds: Rect) {
        if (!prefs.textOnly || forceImageOnce) { forceImageOnce = false; swallow(Eaten.Image(crop)); return }
        Ocr.read(crop) { text, fail ->
            if (text != null) { lastTextBounds = Rect(bounds); swallow(Eaten.Text(text, crop)) }
            else {
                Toast.makeText(ctx, if (fail == Ocr.Fail.NO_TEXT) tr("Không thấy chữ nào, Măm giữ dạng ảnh nha")
                    else Ocr.message(fail ?: Ocr.Fail.ERROR) + "\n" + tr("Lần này Măm giữ dạng ảnh."), Toast.LENGTH_LONG).show()
                swallow(Eaten.Image(crop))
            }
        }
    }

    private fun swallow(item: Eaten) {
        pendingEats = (pendingEats - 1).coerceAtLeast(0)
        if (!dragActive) clearHighlight()
        items += item
        dirty = true
        mam.bellyCount = items.size
        mam.mood = MamView.Mood.CHOMP
        haptic(android.view.HapticFeedbackConstants.CONFIRM)
        val persona = persona()
        mam.badge = persona.badge
        val h = hero()
        mamCenter().let { (x, y) -> highlight?.burst(x.toFloat(), y.toFloat(), if (h.id == Hero.MAM) persona.burstWords else h.shout) }
        if (!prefs.coachDone) { prefs.coachDone = true; highlight?.showCoach(null, true) }
        if (dragActive) {
            // Vẫn đang kéo: nhai xong lại đói, sẵn sàng món tiếp theo.
            main.postDelayed({ if (dragActive && mam.mood == MamView.Mood.CHEW) mam.mood = MamView.Mood.DRAG }, 650)
            return
        }
        if (pendingEats == 0) finishEating()
    }

    /** Ăn xong (thả tay): đang gom món thì cất bảng và hiện bong bóng đếm món, không thì mở bảng. */
    private fun finishEating() {
        // Vừa nhai vừa lướt về mép để không che nội dung.
        dockAt(mamLp.x + mamSize / 2 < screen().width() / 2, mamLp.y, animate = true)
        if (collecting) {
            panel?.visibility = android.view.View.GONE
            mam.mood = MamView.Mood.HAPPY
            updateTray(dockX(prefs.dockLeft), prefs.dockY)
            return
        }
        openResults()
    }

    /** Mở bảng với toàn bộ món trong bụng và gợi ý câu hỏi. */
    private fun openResults() {
        dirty = false
        collecting = false
        updateTray(mamLp.x, mamLp.y)
        if (items.isEmpty()) { onClose(); return }
        val persona = persona()
        val p = showPanel()
        p.textMode = prefs.textOnly
        p.showItems(items)

        if (!prefs.useApi) { showFree(); return }
        // Tính cách có bộ câu hỏi riêng (Combat, Thám tử…): hiện ngay, không cần nhờ AI gợi ý.
        if (persona.asks.isNotEmpty()) {
            p.showSuggestions(Suggestions("", "", emptyList()), chipAsks(emptyList()))
            mam.mood = persona.mood
            return
        }

        p.showChewing(items.size)
        val client = client() ?: run {
            p.showError(tr("Chưa có API key Claude. Nhấn giữ Măm để mở cài đặt và nhập key."))
            mam.mood = MamView.Mood.SAD
            return
        }
        val snapshot = items.toList()
        val mySession = session
        worker.execute {
            val result = runCatching { client.suggest(snapshot) }
            main.post {
                if (mySession != session) return@post
                result.onSuccess { panel?.showSuggestions(it, chipAsks(it.questions)); mam.mood = persona().mood }
                    .onFailure { panel?.showError(friendlyError(it)); mam.mood = MamView.Mood.SAD }
            }
        }
    }

    // ------------------------------------------------------------------ chế độ miễn phí

    /** App AI đang chọn: package, hoặc "*" = để Android hỏi app nào. */
    private fun freeSelection(apps: List<AiApp>): String {
        val saved = prefs.freeApp
        if (saved == "*" || apps.any { it.pkg == saved }) return saved
        return apps.firstOrNull()?.pkg ?: "*"
    }

    private fun showFree() {
        val apps = AiApps.installed(ctx)
        panel?.showFreeMode(chipAsks(AiApps.templates(items).questions), apps, freeSelection(apps))
        mam.mood = persona().mood
    }

    private fun persona() = Persona.byId(prefs.persona)

    /**
     * Các nút câu hỏi trên bảng: nút chính của tính cách (vd "Có! Combat lại đứa này") lên đầu,
     * rồi tới câu hỏi tự đặt ⭐ của người dùng, rồi các câu còn lại.
     */
    private fun chipAsks(base: List<String>): List<Ask> = MyAsks.chips(ctx, base)

    override fun onTextModeChanged(on: Boolean) {
        prefs.textOnly = on
        claude?.reset(); session++
        if (!on) { Ocr.toImages(items); openResults(); return }
        Ocr.prepare(ctx)
        Ocr.toText(items) { ok, fail ->
            if (panel == null) return@toText
            openResults()
            if (ok == 0 && fail != null) panel?.note(Ocr.message(fail))
        }
    }

    override fun onRetakeAsImage() {
        val b = lastTextBounds ?: return
        if (items.lastOrNull() !is Eaten.Text) return
        items.removeAt(items.size - 1)
        mam.bellyCount = items.size
        // Nới khung ra (ít nhất 260x180dp quanh chỗ chữ) để lấy được cả ảnh bên cạnh.
        val s = screen()
        val w = maxOf(b.width(), (260 * d).toInt()) / 2
        val h = maxOf(b.height(), (180 * d).toInt()) / 2
        val r = Rect(b.centerX() - w, b.centerY() - h, b.centerX() + w, b.centerY() + h).apply { intersect(s) }
        lastTextBounds = null
        forceImageOnce = true
        eat(Target(r, null, true))
    }

    override fun onPickApp(pkg: String) {
        prefs.freeApp = pkg.ifEmpty { "*" }
        showFree()
    }

    private fun askFree(prompt: String) {
        val sel = freeSelection(AiApps.installed(ctx))
        val ok = runCatching { AiApps.send(ctx, sel.takeIf { it != "*" }, items.toList(), MyAsks.withContext(ctx, prompt)) }
            .getOrElse { android.util.Log.w("Mam", "share failed", it); false }
        if (!ok) {
            Toast.makeText(ctx, tr("Không mở được app AI 😕 Câu hỏi đã được copy, bạn tự mở app và dán nhé."), Toast.LENGTH_LONG).show()
            return
        }
        Toast.makeText(ctx, tr("Câu hỏi đã copy sẵn. Nếu ô nhập còn trống: nhấn giữ ô nhập → Dán → Gửi"), Toast.LENGTH_LONG).show()
        onClose()
    }

    private fun client(): ClaudeClient? {
        val key = prefs.apiKey
        if (key.isBlank()) return null
        if (claude == null || key != claudeKey) { claude = ClaudeClient(key); claudeKey = key }
        return claude
    }

    // ------------------------------------------------------------------ bảng hỏi đáp

    private fun showPanel(): PanelView {
        panel?.let { it.visibility = android.view.View.VISIBLE; return it }
        val p = PanelView(ctx, this).apply { persona = persona() }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT,
            host.overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }
        wm.addView(p, lp)
        panel = p; panelLp = lp
        bringMamToFront()
        return p
    }

    private fun removePanel() {
        panel?.let { runCatching { wm.removeView(it) } }
        panel = null; panelLp = null
        if (mamHiddenForTyping) { mam.visibility = android.view.View.VISIBLE; mamHiddenForTyping = false }
    }

    override fun onAsk(label: String, prompt: String) {
        if (!prefs.useApi) { askFree(prompt); return }
        val question = MyAsks.withContext(ctx, prompt)
        val p = panel ?: return
        val client = client() ?: run { p.showError(tr("Chưa có API key Claude.")); return }
        val model = prefs.answerModel
        val modelLabel = ClaudeClient.ANSWER_MODELS[model]?.substringBefore(" (") ?: model
        p.showAsking(label, modelLabel)
        mam.mood = MamView.Mood.CHEW
        val snapshot = items.toList()
        val mySession = session
        worker.execute {
            var lastPost = 0L
            val result = runCatching {
                client.ask(snapshot, question, model) { partial ->
                    val now = System.currentTimeMillis()
                    if (now - lastPost > 60) {
                        lastPost = now
                        main.post { if (mySession == session) panel?.showPartialAnswer(partial) }
                    }
                }
            }
            main.post {
                if (mySession != session) return@post
                result.onSuccess { panel?.showAnswer(it); mam.mood = persona().mood }
                    .onFailure { panel?.showError(friendlyError(it)); mam.mood = MamView.Mood.SAD }
            }
        }
    }

    override fun onCollectMore() {
        collecting = true
        panel?.releaseKeyboard()
        panel?.visibility = android.view.View.GONE
        mam.mood = MamView.Mood.HUNGRY
        main.postDelayed({ if (mam.mood == MamView.Mood.HUNGRY && !dragActive) mam.mood = MamView.Mood.IDLE }, 1200)
        updateTray(mamLp.x, mamLp.y)
    }

    override fun onRemoveItem(index: Int) {
        if (index !in items.indices) return
        items.removeAt(index)
        mam.bellyCount = items.size
        claude?.reset()
        session++
        if (items.isEmpty()) { onClose(); return }
        openResults()
    }

    override fun onClose() {
        session++
        collecting = false; dirty = false; pendingEats = 0
        items.clear()
        claude?.reset()
        removePanel()
        mam.bellyCount = 0
        mam.badge = null
        mam.mood = MamView.Mood.IDLE
        updateTray(mamLp.x, mamLp.y)
        dockAt(prefs.dockLeft, mamLp.y, animate = true)
    }

    override fun onCopy(text: String) {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(tr("Măm"), text))
        Toast.makeText(ctx, tr("Đã copy, dán vào khung chat nhé"), Toast.LENGTH_SHORT).show()
    }

    override fun onInputFocusChanged(wantsKeyboard: Boolean) {
        val p = panel ?: return
        val lp = panelLp ?: return
        lp.flags = if (wantsKeyboard) lp.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
        else lp.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        wm.updateViewLayout(p, lp)
        val imm = ctx.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        // Măm nổi hay nằm đè lên bàn phím: tạm ẩn lúc đang gõ (T-022).
        if (wantsKeyboard && mam.visibility == android.view.View.VISIBLE) { mam.visibility = android.view.View.INVISIBLE; mamHiddenForTyping = true }
        if (!wantsKeyboard && mamHiddenForTyping) { mam.visibility = android.view.View.VISIBLE; mamHiddenForTyping = false }
        if (wantsKeyboard) {
            // Cửa sổ bảng cần chút thời gian mới nhận focus sau khi bỏ cờ NOT_FOCUSABLE: thử mở bàn phím vài lần (T-026).
            listOf(0L, 150L, 450L).forEach { d ->
                p.input.postDelayed({
                    if (panel === p && p.input.isFocusable && !imm.isActive(p.input)) p.input.requestFocus()
                    if (panel === p && p.input.isFocusable) imm.showSoftInput(p.input, InputMethodManager.SHOW_IMPLICIT)
                }, d)
            }
        } else imm.hideSoftInputFromWindow(p.windowToken, 0)
    }
}
