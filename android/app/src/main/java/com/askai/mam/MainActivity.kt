package com.askai.mam

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.Executors

/** Màn hình cài đặt: danh sách các bước cần làm, chọn cách hỏi AI, bật/tắt Măm. */
class MainActivity : Activity() {

    private lateinit var prefs: Prefs
    private lateinit var t: MamTheme
    private fun dp(v: Int) = t.dp(v)

    private lateinit var heroMam: MamView
    private lateinit var heroStatus: TextView
    private lateinit var visibleSwitch: Switch
    private lateinit var progressText: TextView
    private lateinit var steps: LinearLayout
    private lateinit var modeCards: LinearLayout
    private lateinit var avatarCard: LinearLayout
    private lateinit var personaCard: LinearLayout
    private lateinit var charCard: LinearLayout
    private lateinit var asksCard: LinearLayout
    private lateinit var exactCard: LinearLayout
    private lateinit var root: FrameLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        t = MamTheme(this)
        CrashLog.install(this)
        // Lần đầu mở app: hướng dẫn 3 bước trước.
        if (OnboardingActivity.needed(prefs)) { OnboardingActivity.start(this); finish(); return }
        store = Store.Session(this, storeListener).also { it.start() }
        Updates.onOpen(this, intent.getBooleanExtra(Updates.EXTRA_UPDATE, false))
        Bars.edge(window, t.bg)

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(20), dp(18), dp(32))
        }

        // ---- Thẻ chào: gradient, Măm vẫy tay + công tắc hiện/ẩn ----
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = t.gradient(28, t.sun, t.coral, t.pink)
            elevation = dp(6).toFloat()
            setPadding(dp(16), dp(14), dp(16), dp(12))
        }
        val heroTop = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val mamBox = FrameLayout(this)
        heroMam = MamView(this).apply { mood = MamView.Mood.HAPPY; facingLeft = false }
        mamBox.addView(View(this).apply { background = t.round(0x33FFFFFF, 40) }, FrameLayout.LayoutParams(dp(60), dp(60)))
        mamBox.addView(heroMam, FrameLayout.LayoutParams(dp(54), dp(54), Gravity.CENTER))
        heroTop.addView(mamBox, LinearLayout.LayoutParams(dp(60), dp(60)).apply { rightMargin = dp(12) })
        val heroTitles = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val hi = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        hi.addView(text(tr("Hi, mình là Măm"), 21f, bold = true, color = Color.WHITE))
        val waveHand = text("👋", 21f)
        hi.addView(waveHand, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { leftMargin = dp(6) })
        waveHand.post { waveHand.pivotX = waveHand.width * 0.8f; waveHand.pivotY = waveHand.height * 0.9f; MamTheme.wave(waveHand) }
        // Chạm vào lời chào để đặt tên cho linh vật (dễ thấy hơn là chỉ ở Nhân vật → Hình của Măm).
        hi.addView(text("✏️", 15f), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { leftMargin = dp(8) })
        hi.setOnClickListener { renameDialog() }
        heroTitles.addView(hi)
        heroTitles.addView(text(tr("Kéo mình thả lên hình hay chữ để hỏi AI liền!"), 13f, color = 0xEEFFFFFF.toInt()), lp(top = 4))
        heroTop.addView(heroTitles, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        hero.addView(heroTop)

        val statusPill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = t.round(0x33FFFFFF, 22)
            setPadding(dp(14), dp(2), dp(6), dp(2))
        }
        heroStatus = text("", 13.5f, bold = true, color = Color.WHITE)
        statusPill.addView(heroStatus, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        visibleSwitch = Switch(this).apply {
            thumbTintList = ColorStateList.valueOf(Color.WHITE)
            trackTintList = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(0x99FFFFFF.toInt(), 0x44000000))
            contentDescription = tr("Hiện bong bóng Măm")
            setOnCheckedChangeListener { _, on ->
                prefs.mamVisible = on; MamTile.refresh(this@MainActivity); refreshHero()
            }
        }
        statusPill.addView(visibleSwitch)
        hero.addView(statusPill, lp(top = 10))
        col.addView(hero)
        MamTheme.popIn(hero)

        // ---- Trang chủ: tình trạng + lối tắt ----
        val stepsHeader = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.BOTTOM }
        stepsHeader.addView(section(tr("🛠️  Sẵn sàng chưa?")), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        progressText = text("", 13f, color = t.muted)
        stepsHeader.addView(progressText)
        col.addView(stepsHeader, lp(top = 16))
        steps = card().apply { setPadding(dp(4), dp(4), dp(4), dp(4)) }
        col.addView(steps, lp(top = 8))

        // Không lặp lại thông tin nhân vật / tính cách / cách hỏi ở trang chủ: đã có thẻ riêng dưới đáy.
        quickGrid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        // Cách dùng: 3 bước nối nhau bằng mũi tên, rồi lưới mẹo 2 cột (lấp kín trang, không phải vuốt ngang).
        col.addView(section(tr("💡  Cách dùng")), lp(top = 16))
        listOf(
            "👆" to tr("Kéo Măm thả lên hình hoặc tin nhắn để Măm ăn"),
            "💬" to tr("Chọn câu hỏi Măm gợi ý, hoặc tự gõ câu của bạn"),
            "🤖" to tr("App AI mở ra với câu hỏi điền sẵn, bấm Gửi là xong"),
        ).forEachIndexed { i, (icon, s) ->
            if (i > 0) col.addView(arrowDown(), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(26)))
            val (bgc, deep) = t.pastels[i % t.pastels.size]
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                background = t.round(bgc, 20); setPadding(dp(14), dp(12), dp(14), dp(12))
            }
            row.addView(text("${i + 1}", 14f, bold = true, color = Color.WHITE).apply {
                gravity = Gravity.CENTER; background = t.gradient(15, t.coral, t.pink)
            }, LinearLayout.LayoutParams(dp(30), dp(30)))
            row.addView(text(icon, 22f), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { leftMargin = dp(12) })
            row.addView(text(s, 14f, bold = true, color = deep), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = dp(10) })
            col.addView(row, lp(top = if (i == 0) 8 else 0))
        }

        col.addView(section(tr("✨  Mẹo hay")), lp(top = 18))
        val tips = listOf(
            "✍️" to tr("Bôi đen chữ ở app bất kỳ → chọn \"Hỏi Măm\""),
            "📤" to tr("Chia sẻ ảnh/chữ → chọn \"Hỏi Măm\", khỏi cần kéo"),
            "✕" to tr("Kéo Măm xuống nút ✕ dưới đáy để ẩn nhanh"),
            "📷" to tr("Lỡ ăn chữ mà muốn cả vùng? Bấm \"Lấy dạng ảnh\""),
            "👋" to tr("Chạm Măm để ẩn/hiện bảng, nhấn giữ để vào đây"),
            "😴" to tr("Để lâu không dùng là Măm ngủ gật đó nha"),
        )
        tips.chunked(2).forEachIndexed { r, pair ->
            val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            pair.forEachIndexed { k, (icon, s) ->
                val (bgc, deep) = t.pastels[(r * 2 + k + 1) % t.pastels.size]
                val c = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    background = t.round(bgc, 20); setPadding(dp(12), dp(10), dp(12), dp(12))
                    minimumHeight = dp(96)
                }
                c.addView(text(icon, 20f))
                c.addView(text(s, 12.5f, bold = true, color = deep), lp(top = 4))
                line.addView(c, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { if (k == 0) rightMargin = dp(10) })
            }
            col.addView(line, lp(top = if (r == 0) 8 else 10))
        }
        col.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = t.pressable(t.gradient(20, t.coral, t.pink))
            setPadding(dp(14), dp(12), dp(14), dp(12))
            addView(text("🎓", 20f))
            addView(text(tr("Xem lại hướng dẫn kéo thử Măm ›"), 14f, bold = true, color = t.onCoral), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = dp(10) })
            setOnClickListener { OnboardingActivity.start(this@MainActivity) }
            MamTheme.squishy(this)
        }, lp(top = 10))

        // ---- Trang Nhân vật ----
        val charPage = page()
        charPage.addView(pageTitle(tr("🦸  Nhân vật"), tr("Chọn ai ra trực màn hình và cách gom món")))
        charCard = card()
        charPage.addView(charCard, lp(top = 14))
        avatarCard = card()
        charPage.addView(fold(1, "🐱", tr("Hình của Măm"), avatarCard) {
            (if (L.mascot != L.DEFAULT_NAME) trf("Tên: {0} · ", L.mascot) else "") +
                (if (Avatar.get(this) != null) tr("Đang dùng ảnh của bạn") else tr("Hình gốc · đổi thành ảnh thú cưng"))
        }, lp(top = 12))
        lookFold = folds.last()

        // ---- Trang Hỏi AI ----
        val askPage = page()
        askPage.addView(pageTitle(tr("💬  Hỏi AI"), tr("Măm hỏi ai, hỏi thế nào, giọng ra sao")))
        // Mỗi mục là một dòng gọn, chạm để mở (mở mục này thì mục kia tự gập) – không phải cuộn dài.
        modeCards = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        askPage.addView(fold(2, "🤖", tr("Cách hỏi AI"), modeCards) {
            if (prefs.useApi) tr("⚡ Claude API · trả lời ngay trên màn hình")
            else tr("🆓 Miễn phí · ") + (AiApps.installed(this).joinToString(", ") { it.label }.ifEmpty { tr("chưa có app AI") }) +
                (if (prefs.textOnly) tr(" · 📝 chỉ gửi chữ") else "")
        }, lp(top = 14))
        personaCard = card()
        askPage.addView(fold(2, "🎭", tr("Tính cách"), personaCard) {
            Persona.byId(prefs.persona).let { "${it.emoji} ${it.name}" }
        }, lp(top = 10))
        asksCard = card()
        askPage.addView(fold(2, "⭐", tr("Câu hỏi của bạn"), asksCard) {
            val n = MyAsks.load(this).size
            (if (n == 0) tr("Chưa có câu nào") else trf("{0} câu luôn hiện đầu bảng", n)) + (if (prefs.aboutMe.isNotBlank()) tr(" · có bối cảnh") else "")
        }, lp(top = 10))
        exactCard = card()
        if (BuildConfig.HAS_EXACT) {
            askPage.addView(fold(2, "🎯", tr("Chế độ chính xác"), exactCard) {
                if (Prefs.isServiceOn(this)) tr("Đang bật ✓") else tr("Tuỳ chọn · đọc chữ chuẩn hơn")
            }, lp(top = 10))
        }

        val langCard = card()
        askPage.addView(fold(2, "🌐", if (L.en) "Language" else "Ngôn ngữ · Language", langCard) {
            when (L.setting(this)) { L.VI -> "Tiếng Việt"; L.EN -> "English"; else -> tr("Tự động theo máy") + " (" + (if (L.en) "English" else "Tiếng Việt") + ")" }
        }, lp(top = 10))
        langFold = folds.last()
        buildLanguage(langCard)
        val fbCard = card()
        askPage.addView(fold(2, "💌", tr("Góp ý"), fbCard) { tr("Gửi góp ý, báo lỗi cho người làm app") }, lp(top = 10))
        fbCard.addView(text(tr("Măm còn chỗ nào khó dùng, chưa dịch hay bị lỗi? Nói cho tụi mình biết nha, mọi góp ý đều được đọc."), 14f, color = t.muted))
        fbCard.addView(pill(tr("💌  Gửi góp ý"), true) { Feedback.sendFeedback(this) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)).apply { topMargin = dp(12) })

        pages = listOf(col, charPage, askPage)
        scroll = ScrollView(this).apply { setBackgroundColor(t.bg); addView(col) }
        val shell = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(t.bg) }
        shell.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        navBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
            background = t.round(t.card, 0, t.line)
            elevation = dp(10).toFloat()
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }
        shell.addView(navBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        root = FrameLayout(this)
        root.addView(shell)
        setContentView(root)
        root.setBackgroundColor(t.bg)
        Bars.fit(root, bottomTarget = navBar)
        Bars.icons(window, t.bg)
        // Vừa đổi ngôn ngữ: mở lại đúng thẻ Hỏi AI + mục Ngôn ngữ, không quay về trang chủ.
        val backToLang = savedInstanceState == null && intent.getBooleanExtra(EXTRA_LANG_DONE, false)
        val backToName = savedInstanceState == null && intent.getBooleanExtra(EXTRA_NAME_DONE, false)
        showTab(savedInstanceState?.getInt("tab") ?: if (backToLang) 2 else if (backToName) 1 else 0)
        if (backToLang) langFold?.let { f -> scroll.post { toggleFold(f) } }
        if (backToName) {
            lookFold?.let { f -> scroll.post { toggleFold(f) } }
            Toast.makeText(this, trf("Đã đổi tên thành {0} ✓", L.mascot), Toast.LENGTH_SHORT).show()
        }
        if (savedInstanceState == null && intent.getBooleanExtra(EXTRA_NAME_HOME, false))
            Toast.makeText(this, trf("Đã đổi tên thành {0} ✓", L.mascot), Toast.LENGTH_SHORT).show()
        // Chữ tạo thêm sau này (đổi kiểu, mở thẻ API…) cũng tự sang font Nunito.
        root.viewTreeObserver.addOnGlobalLayoutListener { fontify(root); refreshFolds() }
    }

    // ------------------------------------------------------------ thẻ dưới đáy

    private lateinit var scroll: ScrollView
    private lateinit var navBar: LinearLayout
    private lateinit var quickGrid: LinearLayout
    private var pages: List<LinearLayout> = emptyList()
    private var tab = 0
    private val tabs = listOf("🏠" to tr("Măm"), "🦸" to tr("Nhân vật"), "💬" to tr("Hỏi AI"))

    override fun onSaveInstanceState(out: Bundle) { super.onSaveInstanceState(out); out.putInt("tab", tab) }

    @Deprecated("Activity API")
    override fun onBackPressed() { if (tab != 0) showTab(0) else super.onBackPressed() }

    private fun showTab(i: Int) {
        tab = i
        scroll.removeAllViews()
        scroll.addView(pages[i])
        scroll.scrollTo(0, 0)
        navBar.removeAllViews()
        tabs.forEachIndexed { k, (icon, label) ->
            val on = k == i
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
                background = if (on) t.round(t.chip, 22, t.chipStroke) else null
                addView(text(icon, if (on) 19f else 21f))
                if (on) addView(text(label, 14f, bold = true, color = t.coral), LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { leftMargin = dp(6) })
                contentDescription = label
                setOnClickListener { if (!on) showTab(k) }
            }
            MamTheme.squishy(item)
            navBar.addView(item, LinearLayout.LayoutParams(0, dp(46), if (on) 1.5f else 1f).apply { leftMargin = dp(4); rightMargin = dp(4) })
        }
        if (i != 0) MamTheme.popIn(pages[i], 0, 16f)
        fontify(root)
    }

    private fun page() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(18), dp(20), dp(18), dp(28))
    }

    private fun pageTitle(title: String, sub: String) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(text(title, 26f, bold = true).apply { t.style(this, 900) })
        addView(text(sub, 14f, color = t.muted), lp(top = 2))
    }

    /** Lối tắt ở trang chủ: 4 ô vuông tóm tắt, chạm để sang thẻ tương ứng. */
    private fun buildQuick() {
        quickGrid.removeAllViews()
        val h = Store.currentHero(this)
        val p = Persona.byId(prefs.persona)
        val asks = MyAsks.load(this).size
        val items = listOf(
            Triple(t.pastels[0], tr("Nhân vật"), h.emoji + " " + h.name) to -1,
            Triple(t.pastels[2], tr("Tính cách"), p.emoji + " " + p.name) to 1,
            Triple(t.pastels[1], tr("Hỏi AI bằng"), if (prefs.useApi) "⚡ Claude API" else tr("🆓 App AI miễn phí")) to 0,
            Triple(t.pastels[3], tr("Câu hỏi của bạn"), if (asks == 0) tr("＋ Thêm câu hay hỏi") else trf("⭐ {0} câu", asks)) to 2,
        )
        items.chunked(2).forEachIndexed { r, pair ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            pair.forEachIndexed { k, (info, target) ->
                val (colors, label, value) = info
                val c = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    background = t.pressable(colors.first, 22)
                    setPadding(dp(14), dp(12), dp(12), dp(12))
                    if (r == 0 && k == 0) {
                        val top = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                        top.addView(text(label, 12.5f, bold = true, color = colors.second), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                        top.addView(MamView(this@MainActivity).apply { facingLeft = false; mood = MamView.Mood.HAPPY }, LinearLayout.LayoutParams(dp(30), dp(30)))
                        addView(top)
                    } else addView(text(label, 12.5f, bold = true, color = colors.second))
                    addView(text(value, 15f, bold = true).apply { maxLines = 2 }, lp(top = 4))
                    setOnClickListener {
                        if (target < 0) showTab(1)
                        else { showTab(2); folds.filter { it.page == 2 }.getOrNull(target)?.let { f -> if (f.body.visibility != View.VISIBLE) toggleFold(f) } }
                    }
                }
                MamTheme.squishy(c)
                row.addView(c, LinearLayout.LayoutParams(0, dp(86), 1f).apply { if (k == 0) rightMargin = dp(10) })
            }
            quickGrid.addView(row, lp(top = if (r == 0) 0 else 10))
        }
    }

    override fun onDestroy() {
        PlayUpdate.stop(this)
        store?.end(); store = null
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        store?.refresh()
        visibleSwitch.isChecked = prefs.mamVisible
        buildSteps()
        buildModes()
        buildAvatar()
        buildCharacters()
        buildPersona()
        buildAsks()
        buildExact()
        buildQuick()
        refreshHero()
        fontify(root)
        // Đã cho phép hiện trên app khác: gọi Măm dậy luôn, không bắt làm gì thêm.
        if (!MamCore.running) {
            MamOverlayService.startIfAllowed(this)
            root.postDelayed({ buildSteps(); refreshHero() }, 1200)
        }
    }

    private fun refreshHero() {
        val on = MamCore.running || MamOverlayService.canRun(this) || Prefs.isServiceOn(this)
        val dead = on && !MamCore.running
        visibleSwitch.isEnabled = on
        heroMam.mood = when {
            !on -> MamView.Mood.SAD
            prefs.mamVisible -> MamView.Mood.HAPPY
            else -> MamView.Mood.IDLE
        }
        heroStatus.text = when {
            !on -> tr("😴  Măm đang ngủ – bấm \"Cho phép\" ở bước 1 nha")
            dead -> tr("😵  Măm chưa chạy – xem bước 1")
            prefs.mamVisible -> tr("✅  Măm đang trực màn hình")
            else -> tr("🙈  Măm đang trốn – bật để gọi ra")
        }
    }

    // ------------------------------------------------------------ danh sách bước

    private var stepsOpen = false

    private var hiddenSteps = 0

    private fun buildSteps() {
        steps.removeAllViews()
        hiddenSteps = 0
        val serviceOn = Prefs.isServiceOn(this)
        val overlay = MamOverlayService.canRun(this)
        val apps = AiApps.installed(this)
        val battery = getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)

        val alive = MamCore.running
        var done = 0
        if (alive) done++
        if (apps.isNotEmpty() || prefs.useApi) done++
        if (battery) done++
        progressText.text = if (done == 3) tr("Xong hết! 🎉") else trf("Đã xong {0}/3", done)
        progressText.background = t.round(if (done == 3) t.pastels[1].first else t.pastels[0].first, 14)
        progressText.setTextColor(if (done == 3) t.pastels[1].second else t.pastels[0].second)
        progressText.setPadding(dp(12), dp(5), dp(12), dp(5))
        if (done == 3 && !prefs.sp.getBoolean("celebrated", false)) {
            prefs.sp.edit().putBoolean("celebrated", true).apply()
            root.post { Confetti.show(root) }
        }
        // Xong hết: thu gọn còn một dòng cho đỡ dài.
        if (done == 3 && !stepsOpen && CrashLog.last(this) == null) {
            addStep(true, tr("Măm đã sẵn sàng"),
                (if (prefs.useApi) "Claude API" else tr("App AI miễn phí")) + tr(" · chạy nền không bị tắt"), "Xem", force = true) { stepsOpen = true; buildSteps(); fontify(steps) }
            return
        }

        when {
            alive -> addStep(true, tr("Cho Măm hiện trên màn hình"),
                if (MamCore.runningHost == "a11y") tr("Măm đang chạy (chế độ chính xác)") else tr("Măm đang chạy"), null) {}
            overlay || serviceOn -> addStep(false, tr("Măm chưa chạy 😵"), tr("Bấm để gọi Măm dậy"), tr("Bật")) {
                prefs.overlayOn = true; MamOverlayService.startIfAllowed(this)
                root.postDelayed({ buildSteps(); refreshHero() }, 1200)
            }
            else -> addStep(false, tr("Cho Măm hiện trên màn hình"),
                tr("Bật công tắc \"Hiển thị trên ứng dụng khác\" cho Glimmo, rồi quay lại đây"), tr("Cho phép")) { openOverlaySettings() }
        }

        when {
            prefs.useApi -> addStep(prefs.apiKey.isNotBlank(), tr("Nhập API key Claude"),
                if (prefs.apiKey.isNotBlank()) tr("Đã có key") else tr("Mở thẻ \"Claude API\" bên dưới để nhập"), null) {}
            apps.isNotEmpty() -> addStep(true, tr("Có app AI trên máy"), apps.joinToString(", ") { it.label } + tr(" · dùng tài khoản miễn phí của bạn"), null) {}
            else -> addStep(false, tr("Cài một app AI"), tr("ChatGPT, Gemini hoặc Claude – rồi đăng nhập"), tr("Cài")) {
                openStore("com.openai.chatgpt")
            }
        }

        addStep(
            battery, tr("Cho Măm chạy nền"),
            if (battery) tr("Pin: không hạn chế") else
                if (isXiaomi()) tr("Xiaomi hay tắt Măm: bật \"Tự khởi chạy\" và chọn Pin → \"Không hạn chế\"")
                else tr("Chọn Pin → \"Không hạn chế\" để Măm không bị tắt"),
            if (battery) null else tr("Mở")
        ) { openAppDetails() }
        if (isXiaomi()) {
            addHint(tr("Xiaomi: bật thêm \"Tự khởi chạy\" cho Glimmo, nếu không máy tắt Măm là Măm không tự sống lại."), tr("Mở")) { openAutostart() }
        }

        CrashLog.last(this)?.let { log ->
            val time = log.substringBefore(" ·")
            addStep(false, trf("Măm bị lỗi lúc {0} 🐞", time), tr("Gửi lỗi này cho người làm app để sửa nha. Bấm Gửi rồi chọn Zalo/Messenger."), tr("Gửi")) {
                startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, trf("Lỗi Măm:\n{0}", log)), tr("Gửi lỗi Măm")))
                CrashLog.clear(this)
            }
        }

        addStep(null, tr("Ô Măm trên thanh thông báo"), tr("Tuỳ chọn: giấu/hiện Măm nhanh không cần mở app"), tr("Thêm")) { addTile() }
        if (!stepsOpen && hiddenSteps > 0) {
            steps.addView(text(tr("Xem cả các bước đã xong ›"), 13f, bold = true, color = t.coral).apply {
                gravity = Gravity.CENTER; setPadding(dp(12), dp(10), dp(12), dp(10))
                setOnClickListener { stepsOpen = true; buildSteps(); fontify(steps) }
            })
        }
    }

    /** ok = null: bước tuỳ chọn (không tính vào tiến độ). */
    private fun addStep(ok: Boolean?, title: String, sub: String, action: String?, force: Boolean = false, onAction: () -> Unit) {
        if (!stepsOpen && !force && ok != false) { hiddenSteps++; return }   // thu gọn: chỉ hiện bước chưa xong
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        row.addView(TextView(this).apply {
            gravity = Gravity.CENTER; textSize = 15f; t.style(this, 900)
            when (ok) {
                true -> { text = "✓"; setTextColor(Color.WHITE); background = t.gradient(16, Color.parseColor("#34D399"), Color.parseColor("#10B981")) }
                false -> { text = "!"; setTextColor(Color.WHITE); background = t.gradient(16, t.coral, t.pink) }
                null -> { text = "+"; setTextColor(t.pastels[2].second); background = t.round(t.pastels[2].first, 16) }
            }
        }, LinearLayout.LayoutParams(dp(32), dp(32)).apply { rightMargin = dp(12) })
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(text(title, 15f, bold = true))
        texts.addView(text(sub, 13f, color = t.muted), lp(top = 2))
        row.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (action != null) {
            row.addView(pill(action, filled = ok == false, onClick = onAction),
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36)).apply { leftMargin = dp(10) })
        }
        if (steps.childCount > 0) steps.addView(divider())
        steps.addView(row)
    }

    private fun addHint(s: String, action: String, onAction: () -> Unit) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(52), 0, dp(12), dp(12))
        }
        row.addView(text(s, 12.5f, color = t.muted), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(pill(action, filled = false, onClick = onAction),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(32)).apply { leftMargin = dp(10) })
        steps.addView(row)
    }

    // ------------------------------------------------------------ hình của Măm

    /** Đặt tên cho linh vật: lưu xong khởi động lại app để mọi chữ đổi theo tên mới. */
    private fun buildNameRow() {
        avatarCard.addView(text(tr("Tên của bé"), 14f, bold = true), lp(top = 16))
        avatarCard.addView(text(trf("Đặt tên riêng cho linh vật, vd tên bé mèo, cún nhà bạn. Để trống là dùng tên {0}.", L.DEFAULT_NAME), 12.5f, color = t.muted), lp(top = 2))
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val input = EditText(this).apply {
            hint = L.DEFAULT_NAME; setHintTextColor(t.muted); setTextColor(t.ink); textSize = 15f
            setText(if (L.mascot == L.DEFAULT_NAME) "" else L.mascot); setSingleLine()
            filters = arrayOf(android.text.InputFilter.LengthFilter(L.MAX_NAME))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            background = t.round(t.field, 14); setPadding(dp(14), dp(10), dp(14), dp(10))
        }
        row.addView(input, LinearLayout.LayoutParams(0, dp(46), 1f).apply { rightMargin = dp(10) })
        row.addView(pill(tr("Lưu tên"), true) {
            val n = input.text.toString().trim().ifEmpty { L.DEFAULT_NAME }
            if (n == L.mascot) return@pill
            L.saveMascot(this, n)
            reopen(EXTRA_NAME_DONE)
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(46)))
        avatarCard.addView(row, lp(top = 8))
    }

    /** Mũi tên nhỏ màu cam nối 2 bước "Cách dùng". */
    private fun arrowDown() = object : View(this) {
        private val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = t.coral; strokeWidth = dp(5) / 2f; style = android.graphics.Paint.Style.STROKE
            strokeCap = android.graphics.Paint.Cap.ROUND; strokeJoin = android.graphics.Paint.Join.ROUND
        }
        override fun onDraw(c: android.graphics.Canvas) {
            val x = width / 2f; val top = dp(4).toFloat(); val bot = height - dp(5).toFloat(); val w = dp(6).toFloat()
            c.drawLine(x, top, x, bot, p)
            c.drawLine(x - w, bot - w, x, bot, p); c.drawLine(x + w, bot - w, x, bot, p)
        }
    }

    /** Hộp đặt tên nhanh từ lời chào ở trang chủ. */
    private fun renameDialog() {
        val input = EditText(this).apply {
            hint = L.DEFAULT_NAME; setSingleLine(); textSize = 16f
            setText(if (L.mascot == L.DEFAULT_NAME) "" else L.mascot); setSelection(text.length)
            filters = arrayOf(android.text.InputFilter.LengthFilter(L.MAX_NAME))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
        }
        val box = FrameLayout(this).apply { setPadding(dp(22), dp(6), dp(22), 0); addView(input) }
        android.app.AlertDialog.Builder(this)
            .setTitle(tr("Đặt tên cho bé"))
            .setMessage(trf("Vd tên bé mèo, cún nhà bạn. Để trống là dùng tên {0}.", L.DEFAULT_NAME))
            .setView(box)
            .setPositiveButton(tr("Lưu tên")) { _, _ ->
                val n = input.text.toString().trim().ifEmpty { L.DEFAULT_NAME }
                if (n != L.mascot) { L.saveMascot(this, n); reopen(EXTRA_NAME_HOME) }
            }
            .setNegativeButton(tr("Huỷ"), null)
            .show()
    }

    /** Khởi động lại app (đổi ngôn ngữ / tên) rồi mở lại đúng mục vừa chỉnh. */
    private fun reopen(extra: String) {
        val i = Intent(this, MainActivity::class.java).putExtra(extra, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        startActivity(i)
        Runtime.getRuntime().exit(0)
    }

    private fun buildAvatar() {
        avatarCard.removeAllViews()
        val custom = Avatar.get(this) != null

        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val preview = MamView(this).apply {
            mood = MamView.Mood.HAPPY; facingLeft = false
            contentDescription = tr("Xem thử Măm ăn")
            setOnClickListener {
                mood = MamView.Mood.CHOMP
                postDelayed({ mood = MamView.Mood.HAPPY }, 1600)
            }
        }
        top.addView(preview, LinearLayout.LayoutParams(dp(72), dp(72)).apply { rightMargin = dp(14) })
        val titles = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titles.addView(text(if (custom) tr("Ảnh của bạn") else tr("Hình gốc"), 16f, bold = true))
        titles.addView(text(
            if (custom) tr("Chạm vào hình để xem thử Măm ăn") else tr("Đổi Măm thành bé mèo, cún cưng của bạn: Măm tự tìm bé trong ảnh, tách nền và cho bé há miệng ăn"),
            13.5f, color = t.muted
        ), lp(top = 2))
        top.addView(titles, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        avatarCard.addView(top)
        buildNameRow()

        if (custom) {
            val rig = Avatar.rig(this) != null
            avatarCard.addView(text(tr("Kiểu ăn"), 14f, bold = true), lp(top = 16))
            val styles = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val options = if (rig) listOf(Prefs.STYLE_JAW to tr("Há miệng thật"), Prefs.STYLE_WHOLE to tr("Nguyên hình"))
                          else listOf(Prefs.STYLE_WHOLE to tr("Nguyên hình"), Prefs.STYLE_WEDGE to tr("Há miệng đớp"))
            val current = prefs.avatarStyle.takeIf { st -> options.any { it.first == st } } ?: options.first().first
            options.forEachIndexed { i, (style, label) ->
                val on = style == current
                styles.addView(TextView(this).apply {
                    text = label; textSize = 14f; gravity = Gravity.CENTER
                    setTextColor(if (on) t.coral else t.ink)
                    if (on) t.style(this, 800)
                    background = t.pressable(if (on) t.chip else t.card, 18, if (on) t.coral else t.line)
                    setPadding(dp(14), 0, dp(14), 0)
                    setOnClickListener { prefs.avatarStyle = style; buildAvatar() }
                }, LinearLayout.LayoutParams(0, dp(38), 1f).apply { if (i == 0) rightMargin = dp(8) })
            }
            avatarCard.addView(styles, lp(top = 8))
            avatarCard.addView(text(
                when (current) {
                    Prefs.STYLE_JAW -> tr("Cằm bé hạ xuống, lộ miệng và lưỡi mỗi khi Măm ăn.")
                    Prefs.STYLE_WEDGE -> tr("Ảnh bị khoét miệng hình nêm, đớp y như hình gốc.")
                    else -> tr("Giữ nguyên ảnh, Măm ăn bằng cách phồng lên, lắc lư.")
                },
                12.5f, color = t.muted
            ), lp(top = 6))
            if (!rig) avatarCard.addView(text(tr("Mẹo: chọn lại ảnh và bật \"Tách nền + há miệng\" để bé há miệng thật khi ăn."), 12.5f, color = t.muted), lp(top = 4))
        }

        val btns = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        btns.addView(pill(if (custom) tr("Chọn ảnh khác") else tr("Chọn ảnh từ máy"), filled = true) { pickPhoto() },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40)))
        if (custom) btns.addView(pill(tr("Dùng hình gốc"), filled = false) {
            Avatar.clear(this); buildAvatar(); toast(tr("Đã dùng lại hình gốc"))
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40)).apply { leftMargin = dp(8) })
        avatarCard.addView(btns, lp(top = 16))
    }

    private fun pickPhoto() {
        val intent = if (Build.VERSION.SDK_INT >= 33) Intent(android.provider.MediaStore.ACTION_PICK_IMAGES)
        else Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE)
        runCatching { startActivityForResult(intent, REQ_PICK) }
            .onFailure { startActivityForResult(Intent(Intent.ACTION_GET_CONTENT).setType("image/*"), REQ_PICK) }
    }

    @Deprecated("Activity API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_PICK && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            startActivity(Intent(this, AvatarActivity::class.java).setData(uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        }
    }

    companion object { private const val REQ_PICK = 7; private const val EXTRA_LANG_DONE = "lang_done"; private const val EXTRA_NAME_DONE = "name_done"; private const val EXTRA_NAME_HOME = "name_home" }

    // ------------------------------------------------------------ tính cách

    /** Nhân vật đang xem trên thẻ (có thể là nhân vật chưa mua, để xem thử). */
    private var viewingHero: String? = null

    private fun buildCharacters() {
        charCard.removeAllViews()
        val st = store
        val using = Store.currentHero(this)
        val cur = Hero.resolve(this, viewingHero ?: using.id)
        val curOwned = Store.owns(this, cur.id)

        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val preview = MamView(this).apply {
            facingLeft = false; heroOverride = cur.id
            contentDescription = tr("Xem thử nhân vật")
            setOnClickListener { demoGather(this, cur) }
        }
        top.addView(preview, LinearLayout.LayoutParams(dp(84), dp(84)).apply { rightMargin = dp(12) })
        val titles = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titles.addView(text("${cur.emoji}  ${cur.name}" + if (!curOwned) "  🔒" else "", 16f, bold = true))
        titles.addView(text(cur.desc, 13.5f, color = t.muted), lp(top = 2))
        titles.addView(text(tr("👆 Chạm vào nhân vật để xem thử (miễn phí)"), 12f, color = t.coral), lp(top = 4))
        top.addView(titles, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        charCard.addView(top)

        // Chưa mua: một nút mở khoá nhỏ, không thúc ép (xem thử luôn miễn phí).
        if (!curOwned && !cur.isCustom) {
            val one = Store.productOf(cur.id)
            charCard.addView(pill(trf("Mở khoá · {0}", st?.price(one) ?: Store.fallbackPrice(one)), filled = false) {
                st?.buy(this, one) ?: toast(tr("Đang kết nối Google Play…"))
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(38)).apply { topMargin = dp(12) })
        }

        // Lưới 3 cột: 5 nhân vật + Xưởng tự tạo.
        val mine = Studio.hero(this)
        val tiles = Hero.ALL.map { it.id } + Hero.CUSTOM
        tiles.chunked(3).forEachIndexed { r, ids ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            ids.forEachIndexed { k, id ->
                val h = if (id == Hero.CUSTOM) mine else Hero.byId(id)
                val owned = Store.owns(this, id)
                val on = id == using.id
                val viewing = id == cur.id && !on
                val studio = id == Hero.CUSTOM
                val c = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
                    background = when {
                        on -> t.pressable(t.gradient(20, t.coral, t.pink))
                        studio -> t.pressable(t.gradient(20, 0x33FFB23F, 0x33B57BFF))
                        else -> t.pressable(t.chip, 20, if (viewing) t.coral else t.chipStroke)
                    }
                    setPadding(dp(4), dp(8), dp(4), dp(8))
                    addView(MamView(this@MainActivity).apply { facingLeft = false; heroOverride = id; mood = MamView.Mood.HAPPY },
                        LinearLayout.LayoutParams(dp(54), dp(54)))
                    val name = when { studio && !Studio.hasDesign(this@MainActivity) -> tr("Tự tạo"); else -> h.name }
                    addView(text(name, 12.5f, bold = true, color = if (on) Color.WHITE else t.ink).apply {
                        gravity = Gravity.CENTER; maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END
                    }, lp(top = 4))
                    val status = when {
                        on -> tr("✓ Đang dùng")
                        studio -> if (owned) tr("Sửa ›") else tr("Thiết kế ›")
                        !owned -> "🔒"
                        else -> ""
                    }
                    addView(text(status, 11.5f, bold = on, color = if (on) 0xE6FFFFFF.toInt() else t.muted).apply {
                        gravity = Gravity.CENTER; maxLines = 1
                    }, lp(top = 2))
                    setOnClickListener {
                        when {
                            studio -> startActivity(Intent(this@MainActivity, StudioActivity::class.java))
                            owned -> {
                                viewingHero = null
                                if (!on) { prefs.hero = id; toast(trf("{0} Đã đổi sang {1}: {2}", h.emoji, h.name, h.skill.lowercase())) }
                                buildCharacters(); buildQuick(); fontify(root)
                            }
                            else -> { viewingHero = id; buildCharacters(); fontify(root) }   // chưa mua: đưa lên thẻ để xem thử + mua
                        }
                    }
                }
                MamTheme.squishy(c)
                row.addView(c, LinearLayout.LayoutParams(0, dp(146), 1f).apply { if (k < 2) rightMargin = dp(8) })
            }
            charCard.addView(row, lp(top = if (r == 0) 14 else 8))
        }

        val how = when (cur.style) {
            Hero.Style.CHOMP -> tr("Kéo thả lên món muốn ăn. Giữ yên ~1 giây để ăn liên hoàn.")
            Hero.Style.SWAT -> tr("Kéo bà lướt qua các món, dừng nửa giây trên món nào là \"bốp\" món đó.")
            Hero.Style.NET -> tr("Kéo ông đi một vòng quanh thứ muốn lấy rồi về gần chỗ bắt đầu: lưới tự quăng xuống quây cả vùng.")
            Hero.Style.HUG -> tr("Thả bé lên bài viết hoặc chuỗi tin nhắn: bé ôm trọn cả cụm.")
            Hero.Style.GRAVITY -> tr("Thả Hắc Tinh ở giữa màn hình: hút sạch cả màn hình. Thả sát mép để huỷ.")
            Hero.Style.WIND -> tr("Thả Phong Cầu ở chỗ muốn lấy: gió lốc cuốn hết chữ và hình từ chỗ đó lên tới đỉnh màn hình (vd các tin nhắn cũ phía trên).")
            Hero.Style.EARTH -> tr("Thả Thổ Cầu lên tin nhắn hay tấm hình: món đó hoá đá vỡ vụn lăn về. Giữ yên ~1 giây trên món để đập liên hoàn nhiều món.")
            Hero.Style.LIGHT -> tr("Thả Quang Cầu lên tin nhắn hay tấm hình: món đó tan thành hạt sáng bay về. Giữ yên ~1 giây trên món để chiếu liên hoàn nhiều món.")
            Hero.Style.DARK -> tr("Thả Ám Cầu lên tin nhắn hay tấm hình: bóng tối kéo món đó chìm xuống rồi hoá khói bay về. Giữ yên ~1 giây trên món để nuốt liên hoàn.")
            Hero.Style.FIRE -> tr("Thả Hoả Cầu lên tin nhắn hay tấm hình: lửa thiêu món đó thành tro bay lên. Giữ yên ~1 giây trên món để đốt liên hoàn nhiều món.")
            Hero.Style.WATER -> tr("Thả Thuỷ Cầu ở chỗ muốn lấy: lốc xoáy nước cuốn hết chữ và hình từ chỗ đó xuống đáy màn hình (vd loạt tin nhắn mới nhất).")
            Hero.Style.ZAP -> tr("Thả Lôi Cầu lên một tin nhắn hay tấm hình: sét giật lan sang các món ngay trên và dưới (tối đa 5 món).")
        }
        charCard.addView(text(trf("Cách dùng: {0}", how), 13f, color = t.muted), lp(top = 12))

        val soundRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        soundRow.addView(text(tr("🔊  Âm thanh hiệu ứng"), 14f, bold = true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        soundRow.addView(Switch(this).apply { isChecked = prefs.sound; setOnCheckedChangeListener { _, v -> prefs.sound = v } })
        charCard.addView(soundRow, lp(top = 10))

        val foot = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        foot.addView(text(if (st?.state == Store.State.UNAVAILABLE) tr("Mua nhân vật cần cài Măm từ Google Play.")
                          else tr("Không quảng cáo, không thuê bao."), 12f, color = t.muted),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        foot.addView(text(if (Store.ownsEverything(this)) tr("Khôi phục") else tr("Gói nhân vật ›"), 12.5f, bold = true, color = t.coral).apply {
            setPadding(dp(8), dp(6), 0, dp(6))
            setOnClickListener { if (Store.ownsEverything(this@MainActivity)) st?.refresh(userAsked = true) else showPacks() }
        })
        if (!Store.FREE_FOR_TESTING) charCard.addView(foot, lp(top = 8))
        else charCard.addView(text(tr("🎁 Đang thử nghiệm: mọi nhân vật và hiệu ứng tạm thời miễn phí."), 12.5f, color = t.muted), lp(top = 8))

    }

    // ------------------------------------------------------------ cửa hàng

    /** Các gói nhân vật: chỉ hiện khi người dùng tự bấm "Gói nhân vật ›". */
    private fun showPacks() {
        val st = store
        fun price(p: String) = st?.price(p) ?: Store.fallbackPrice(p)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(22), dp(18), dp(22), dp(8)) }
        box.addView(text(tr("Gói nhân vật"), 18f, bold = true))
        box.addView(text(tr("Măm, Bà Tư, Ông Ba và Bé Mũm luôn miễn phí. Nếu bạn thích các hiệu ứng thì có thể mua một lần, dùng mãi."), 13.5f, color = t.muted), lp(top = 6))
        var dlg: android.app.AlertDialog? = null
        fun option(title: String, sub: String, product: String) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                background = t.pressable(t.chip, 16, t.chipStroke)
                setPadding(dp(14), dp(12), dp(14), dp(12))
                setOnClickListener { dlg?.dismiss(); st?.buy(this@MainActivity, product) ?: toast(tr("Đang kết nối Google Play…")) }
            }
            val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            col.addView(text(title, 15f, bold = true))
            col.addView(text(sub, 12.5f, color = t.muted), lp(top = 2))
            row.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(text(price(product), 14f, bold = true, color = t.ink).apply { setPadding(dp(10), 0, 0, 0) })
            box.addView(row, lp(top = 10))
        }
        if (!Store.ownsAllEffects(this)) option(tr("Bộ Nguyên Tố"), tr("Cả 8 nhân vật hiệu ứng"), Store.PACK)
        if (Store.studioProduct(this) == Store.ALL_IN) option(tr("Trọn gói"), tr("8 nhân vật hiệu ứng + Xưởng tự tạo + nhân vật mới sau này"), Store.ALL_IN)
        else if (!Store.owns(this, Hero.CUSTOM)) option(tr("Xưởng nhân vật"), tr("Tự tạo nhân vật với ảnh và trang phục riêng"), Store.STUDIO)
        box.addView(text(tr("Mua lẻ từng nhân vật: chạm vào nhân vật có 🔒."), 12.5f, color = t.muted), lp(top = 10))
        box.addView(text(tr("Khôi phục giao dịch"), 13.5f, bold = true, color = t.coral).apply {
            setPadding(0, dp(12), 0, dp(6))
            setOnClickListener { dlg?.dismiss(); st?.refresh(userAsked = true) }
        })
        fontify(box)
        dlg = android.app.AlertDialog.Builder(this).setView(box).setNegativeButton(tr("Đóng"), null).show()
    }

    private var store: Store.Session? = null
    private val storeListener = object : Store.Listener {
        override fun onStoreChanged() { if (!isFinishing) { buildCharacters(); fontify(root) } }
        override fun onStoreMessage(msg: String) { if (!isFinishing) toast(msg) }
    }

    /** Xem thử cách gom ngay trên màn cài đặt: nhân vật gom đoạn mô tả bên dưới. */
    private fun demoGather(preview: MamView, h: Hero) {
        val loc = IntArray(2); preview.getLocationOnScreen(loc)
        val card = IntArray(2); charCard.getLocationOnScreen(card)
        Demo.gather(this, preview, h, android.graphics.Rect(card[0] + dp(16), loc[1] + preview.height + dp(12),
            card[0] + charCard.width - dp(16), loc[1] + preview.height + dp(140)))
    }

    private fun buildPersona() {
        personaCard.removeAllViews()
        val cur = Persona.byId(prefs.persona)

        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val preview = MamView(this).apply {
            facingLeft = false; badge = cur.badge; mood = cur.mood
            contentDescription = tr("Xem thử tính cách")
            setOnClickListener {
                mood = MamView.Mood.CHOMP
                postDelayed({ mood = cur.mood }, 1400)
            }
        }
        top.addView(preview, LinearLayout.LayoutParams(dp(72), dp(72)).apply { rightMargin = dp(14) })
        val titles = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titles.addView(text("${cur.emoji}  ${cur.name}", 16f, bold = true))
        titles.addView(text(cur.desc, 13.5f, color = t.muted), lp(top = 2))
        top.addView(titles, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        personaCard.addView(top)

        // Lưới 2 cột các tính cách
        Persona.ALL.chunked(2).forEach { pair ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            pair.forEachIndexed { i, p ->
                val on = p.id == cur.id
                val c = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                    background = if (on) t.pressable(t.gradient(18, t.coral, t.pink, orientation = android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT))
                                 else t.pressable(t.chip, 18, t.chipStroke)
                    setPadding(dp(12), 0, dp(10), 0)
                    addView(text(p.emoji, 20f), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { rightMargin = dp(8) })
                    addView(text(p.name, 13.5f, bold = true, color = if (on) Color.WHITE else t.ink).apply { maxLines = 2 })
                    setOnClickListener {
                        if (!on) { prefs.persona = p.id; buildPersona(); toast(trf("{0} Măm đã sang chế độ {1}", p.emoji, p.name)) }
                    }
                }
                MamTheme.squishy(c)
                row.addView(c, LinearLayout.LayoutParams(0, dp(48), 1f).apply { if (i == 0) rightMargin = dp(8) })
            }
            if (pair.size == 1) row.addView(View(this), LinearLayout.LayoutParams(0, dp(48), 1f))
            personaCard.addView(row, lp(top = 10))
        }

    }

    // ------------------------------------------------------------ chế độ chính xác

    private fun buildExact() {
        exactCard.removeAllViews()
        val on = Prefs.isServiceOn(this)
        exactCard.addView(text(if (on) tr("Đang bật ✓") else tr("Không bắt buộc"), 15f, bold = true, color = if (on) t.good else t.ink))
        exactCard.addView(text(
            tr("Bình thường Măm nhìn màn hình như một tấm ảnh (Android hỏi \"chia sẻ màn hình\" một lần mỗi phiên) và gửi ảnh vùng đó cho AI. ") +
                tr("Bật Trợ năng thì Măm đọc đúng từng chữ, khoanh món chính xác hơn và chụp không cần hỏi."),
            13.5f, color = t.muted), lp(top = 4))
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(pill(if (on) tr("Tắt trong Trợ năng") else tr("Bật Trợ năng"), filled = false) {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(38)))
        exactCard.addView(row, lp(top = 12))
        if (!on && Build.VERSION.SDK_INT >= 33) {
            exactCard.addView(text(tr("Nút bật bị mờ / báo \"Cài đặt bị hạn chế\"? Mở thông tin app → menu ⋮ → \"Cho phép cài đặt bị hạn chế\"."), 12.5f, color = t.muted), lp(top = 8))
        }
    }

    // ------------------------------------------------------------ câu hỏi tự đặt

    private fun buildAsks() {
        asksCard.removeAllViews()
        asksCard.addView(text(tr("Những câu bạn hay hỏi, luôn hiện đầu bảng (có ⭐) mỗi lần Măm ăn."), 13.5f, color = t.muted))

        val mine = MyAsks.load(this)
        if (mine.isEmpty()) {
            asksCard.addView(text(tr("Chưa có câu nào. Thêm nhanh:"), 13.5f, bold = true), lp(top = 12))
        }
        mine.forEachIndexed { i, a ->
            val (bgc, deep) = t.pastels[i % t.pastels.size]
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                background = t.pressable(bgc, 16)
                setPadding(dp(12), dp(10), dp(6), dp(10))
                setOnClickListener { editAsk(a) }
            }
            val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            texts.addView(text("⭐  ${a.label}", 14.5f, bold = true, color = deep))
            if (a.prompt != a.label) texts.addView(text(a.prompt, 12.5f, color = t.muted).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END }, lp(top = 2))
            row.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(text("✕", 16f, bold = true, color = t.muted).apply {
                gravity = Gravity.CENTER; contentDescription = tr("Xoá")
                background = t.pressable(0, 18)
                setOnClickListener { MyAsks.remove(this@MainActivity, a.label); buildAsks() }
            }, LinearLayout.LayoutParams(dp(36), dp(36)))
            asksCard.addView(row, lp(top = 10))
        }

        // Gợi ý thêm nhanh (những câu chưa có)
        val samples = MyAsks.SAMPLES.filter { s -> mine.none { it.label == s.label } }
        if (samples.isNotEmpty()) {
            if (mine.isNotEmpty()) asksCard.addView(text(tr("Thêm nhanh:"), 13f, bold = true, color = t.muted), lp(top = 14))
            val flow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 0, dp(18), 0) }
            samples.forEach { s ->
                flow.addView(text("＋ ${s.label}", 13.5f, bold = true, color = t.coral).apply {
                    gravity = Gravity.CENTER
                    background = t.pressable(t.chip, 16, t.chipStroke)
                    setPadding(dp(12), 0, dp(12), 0)
                    setOnClickListener { MyAsks.add(this@MainActivity, s.label, s.prompt); buildAsks() }
                    MamTheme.squishy(this)
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36)).apply { rightMargin = dp(8) })
            }
            asksCard.addView(android.widget.HorizontalScrollView(this).apply { addView(flow); isHorizontalScrollBarEnabled = false }, lp(top = 8))
        }

        asksCard.addView(pill(tr("＋  Tự đặt câu hỏi"), filled = true) { editAsk(null) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40)).apply { topMargin = dp(14) })

        // Bối cảnh chung
        asksCard.addView(View(this).apply { setBackgroundColor(t.line) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).apply { topMargin = dp(18) })
        asksCard.addView(text(tr("🧑  Bối cảnh về bạn (tuỳ chọn)"), 14.5f, bold = true), lp(top = 14))
        asksCard.addView(text(tr("Gửi kèm mọi câu hỏi để AI trả lời sát hơn. Vd: \"Tôi là sinh viên năm 2, trả lời ngắn gọn, dễ hiểu\""), 12.5f, color = t.muted), lp(top = 2))
        val about = EditText(this).apply {
            hint = tr("Tôi là…"); setHintTextColor(t.muted); setTextColor(t.ink); textSize = 14.5f
            setText(prefs.aboutMe); maxLines = 4
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            background = t.round(t.field, 14); setPadding(dp(14), dp(12), dp(14), dp(12))
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(e: android.text.Editable?) { prefs.aboutMe = e?.toString() ?: "" }
            })
        }
        asksCard.addView(about, lp(top = 8))
    }

    /** Hộp thoại thêm/sửa câu hỏi: tên nút + ngữ cảnh/yêu cầu chi tiết gửi AI. */
    private fun editAsk(old: Ask?) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(22), dp(8), dp(22), 0) }
        fun field(h: String, v: String, lines: Int) = EditText(this).apply {
            hint = h; setHintTextColor(t.muted); setTextColor(t.ink); textSize = 15f; t.style(this, 600)
            setText(v); maxLines = lines
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or (if (lines > 1) InputType.TYPE_TEXT_FLAG_MULTI_LINE else 0)
            background = t.round(t.field, 14); setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        box.addView(text(tr("Chữ trên nút"), 13f, bold = true, color = t.muted))
        val label = field(tr("Vd: Điều này có thật không?"), old?.label ?: "", 2)
        box.addView(label, lp(top = 4))
        box.addView(text(tr("Ngữ cảnh / yêu cầu chi tiết gửi cho AI (tuỳ chọn)"), 13f, bold = true, color = t.muted), lp(top = 12))
        val prompt = field(tr("Vd: Xác minh giùm tôi: ý nào đúng, sai, dẫn nguồn. Trả lời ngắn gọn."), old?.prompt?.takeIf { it != old.label } ?: "", 5)
        box.addView(prompt, lp(top = 4))
        t.fontify(box)
        val dlg = android.app.AlertDialog.Builder(this)
            .setTitle(if (old == null) tr("⭐ Câu hỏi mới") else tr("⭐ Sửa câu hỏi"))
            .setView(box)
            .setPositiveButton(tr("Lưu"), null)
            .setNegativeButton(tr("Huỷ"), null)
            .create()
        dlg.setOnShowListener {
            dlg.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val l = label.text.toString().trim()
                if (l.isEmpty()) { label.error = tr("Nhập chữ cho nút nhé"); return@setOnClickListener }
                if (old != null && old.label != l) MyAsks.remove(this, old.label)
                if (old != null && old.label == l) {
                    MyAsks.save(this, MyAsks.load(this).map { if (it.label == l) Ask(l, prompt.text.toString().trim().ifEmpty { l }, mine = true) else it })
                } else MyAsks.add(this, l, prompt.text.toString())
                dlg.dismiss(); buildAsks()
            }
        }
        dlg.show()
    }

    // ------------------------------------------------------------ chọn cách hỏi

    private fun buildModes() {
        modeCards.removeAllViews()
        val api = prefs.useApi
        val apps = AiApps.installed(this)

        val free = modeCard(!api, tr("Miễn phí"), tr("Mở app ChatGPT / Gemini / Claude, gửi kèm nội dung. Bạn chỉ cần bấm Gửi.")) {
            prefs.useApi = false; buildModes(); buildSteps()
        }
        if (apps.isNotEmpty()) {
            val icons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            for (a in apps) {
                val d = runCatching { packageManager.getApplicationIcon(a.pkg) }.getOrNull() ?: continue
                icons.addView(ImageView(this).apply { setImageDrawable(d) }, LinearLayout.LayoutParams(dp(22), dp(22)).apply { rightMargin = dp(6) })
            }
            free.addView(icons, lp(top = 8))
        }
        modeCards.addView(free)

        // 📝 Chỉ gửi chữ: đọc chữ trong vùng Măm ăn, gửi dạng chữ thay vì ảnh. Chạm cả dòng để bật/tắt.
        val textRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(12), dp(12), dp(12))
        }
        val textInfo = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        textInfo.addView(text(tr("📝  Chỉ gửi chữ"), 15f, bold = true))
        val textState = text("", 13f, bold = true)
        textInfo.addView(textState, lp(top = 2))
        textInfo.addView(text(tr("Măm đọc chữ trong chỗ vừa ăn rồi gửi dạng chữ, không gửi ảnh. Đỡ tốn lượt gửi ảnh mỗi ngày của ChatGPT / Gemini / Claude bản miễn phí."), 12.5f, color = t.muted), lp(top = 3))
        textRow.addView(textInfo, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val textSwitch = Switch(this)
        fun paintText(on: Boolean) {
            textRow.background = t.pressable(if (on) t.chip else t.card, 20, if (on) t.coral else t.line)
            textState.text = if (on) tr("✓ Đang bật: chỉ gửi chữ") else tr("Đang tắt: gửi cả ảnh")
            textState.setTextColor(if (on) t.coral else t.muted)
        }
        paintText(prefs.textOnly)
        textSwitch.isChecked = prefs.textOnly
        textSwitch.setOnCheckedChangeListener { _, v ->
            prefs.textOnly = v; paintText(v); refreshFolds()
            if (v) Ocr.prepare(this)
            Toast.makeText(this, if (v) tr("Đã bật Chỉ gửi chữ ✓") else tr("Đã tắt Chỉ gửi chữ"), Toast.LENGTH_SHORT).show()
        }
        textRow.setOnClickListener { textSwitch.isChecked = !textSwitch.isChecked }
        textRow.addView(textSwitch, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { leftMargin = dp(8) })
        modeCards.addView(textRow, lp(top = 10))

        if (!BuildConfig.HAS_API) return   // bản CH Play: chỉ có cách miễn phí
        val apiCard = modeCard(api, "Claude API", tr("Trả lời ngay trên màn hình, không rời app đang xem. Cần API key đã nạp credit.")) {
            prefs.useApi = true; buildModes(); buildSteps()
        }
        if (api) addApiSettings(apiCard)
        modeCards.addView(apiCard, lp(top = 10))
    }

    private fun modeCard(selected: Boolean, title: String, sub: String, onPick: () -> Unit): LinearLayout {
        val c = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = t.pressable(if (selected) t.chip else t.card, 20, if (selected) t.coral else t.line)
            setPadding(dp(16), dp(14), dp(16), dp(14))
            setOnClickListener { if (!selected) onPick() }
        }
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(View(this).apply {
            background = if (selected)
                android.graphics.drawable.LayerDrawable(arrayOf(t.round(t.coral, 10), t.round(t.onCoral, 10))).apply {
                    setLayerInset(1, dp(6), dp(6), dp(6), dp(6))
                }
            else t.round(t.card, 10, t.muted)
        }, LinearLayout.LayoutParams(dp(20), dp(20)).apply { rightMargin = dp(10) })
        head.addView(text(title, 16f, bold = true))
        c.addView(head)
        c.addView(text(sub, 13.5f, color = t.muted), lp(top = 4))
        return c
    }

    private fun addApiSettings(box: LinearLayout) {
        val keyInput = EditText(this).apply {
            hint = "sk-ant-..."
            setHintTextColor(t.muted); setTextColor(t.ink); textSize = 15f
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setText(prefs.apiKey)
            background = t.round(t.field, 14); setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        box.addView(keyInput, lp(top = 14))
        box.addView(text(tr("Tạo key tại platform.claude.com → API Keys. Key chỉ lưu trên điện thoại này."), 12.5f, color = t.muted), lp(top = 4))
        val keyRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        keyRow.addView(pill(tr("Lưu key"), filled = true) {
            prefs.apiKey = keyInput.text.toString(); toast(tr("Đã lưu")); buildSteps()
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(38)))
        keyRow.addView(pill(tr("Kiểm tra key"), filled = false) {
            prefs.apiKey = keyInput.text.toString()
            if (prefs.apiKey.isBlank()) { toast(tr("Bạn chưa nhập key")); return@pill }
            toast(tr("Đang kiểm tra…"))
            val key = prefs.apiKey
            Executors.newSingleThreadExecutor().execute {
                val r = runCatching { ClaudeClient(key).ping() }
                runOnUiThread { r.onSuccess { toast(trf("Key dùng được ✓  Claude nói: {0}", it)) }.onFailure { toast(friendlyError(it)) } }
            }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(38)).apply { leftMargin = dp(8) })
        box.addView(keyRow, lp(top = 10))

        box.addView(text(tr("Model trả lời"), 14f, bold = true), lp(top = 16))
        ClaudeClient.ANSWER_MODELS.forEach { (id, label) ->
            val on = id == prefs.answerModel
            box.addView(TextView(this).apply {
                text = (if (on) "●  " else "○  ") + label
                textSize = 14.5f; setTextColor(if (on) t.coral else t.ink)
                setPadding(dp(4), dp(8), dp(4), dp(8))
                background = t.pressable(t.chip, 10)
                setOnClickListener { prefs.answerModel = id; buildModes() }
            }, lp(top = 2))
        }
    }

    // ------------------------------------------------------------ hành động

    private fun isXiaomi() = Build.MANUFACTURER.lowercase().let { it.contains("xiaomi") || it.contains("redmi") || it.contains("poco") }

    /** Trang "Tự khởi chạy" của Xiaomi/Redmi/POCO; không có thì mở thông tin app. */
    private fun openAutostart() {
        val miui = Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"))
        runCatching { startActivity(miui) }.onFailure { openAppDetails() }
    }

    private fun openOverlaySettings() {
        runCatching { startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))) }
            .onFailure { openAppDetails() }
    }

    private fun openAppDetails() {
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
    }

    private fun openStore(pkg: String) {
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg"))) }
            .onFailure { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$pkg"))) }
    }

    private fun addTile() {
        val howTo = tr("Vuốt thanh thông báo xuống hết cỡ → bấm biểu tượng ✏️ (Sửa) → kéo ô \"Măm\" lên vùng ô đang dùng.")
        if (Build.VERSION.SDK_INT >= 33) {
            val sbm = getSystemService(android.app.StatusBarManager::class.java)
            runCatching {
                sbm.requestAddTileService(
                    ComponentName(this, MamTile::class.java), tr("Măm"),
                    android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_tile),
                    mainExecutor
                ) { result ->
                    when (result) {
                        android.app.StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED,
                        android.app.StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED ->
                            toast(tr("Đã có ô Măm trong thanh thông báo ✓"))
                        else -> toast(howTo)
                    }
                }
            }.onFailure { toast(howTo) }
        } else {
            toast(howTo)
        }
    }

    // ------------------------------------------------------------ tiện ích

    private fun buildLanguage(box: LinearLayout) {
        box.addView(text(tr("Chọn ngôn ngữ cho app. App sẽ khởi động lại."), 14f, color = t.muted))
        val cur = L.setting(this)
        for ((v, label) in listOf(L.AUTO to tr("📱 Tự động theo máy"), L.VI to "🇻🇳 Tiếng Việt", L.EN to "🇬🇧 English")) {
            box.addView(pill(if (v == cur) "✓ $label" else label, v == cur) {
                if (v == L.setting(this)) return@pill
                L.save(this, v)
                reopen(EXTRA_LANG_DONE)
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)).apply { topMargin = dp(10) })
        }
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

    private fun text(s: String, size: Float, bold: Boolean = false, color: Int = t.ink) = TextView(this).apply {
        text = s; textSize = size; setTextColor(color)
        t.style(this, if (bold) 800 else 500)
    }

    private fun section(s: String) = text(s, 18f, bold = true).apply { t.style(this, 900) }

    /** Đổi mọi chữ còn dùng font hệ thống sang Nunito (đậm giữ đậm). */
    private fun fontify(v: View) {
        if (v is TextView && v.typeface != t.regular && v.typeface != t.bold && v.typeface != t.black) {
            v.typeface = if (v.typeface?.isBold == true) t.bold else t.regular
        }
        if (v is ViewGroup) for (i in 0 until v.childCount) fontify(v.getChildAt(i))
    }

    // ------------------------------------------------------------ mục gập/mở

    private class Fold(val page: Int, val box: LinearLayout, val body: View, val sub: TextView, val chevron: TextView, val summary: () -> String)
    private val folds = mutableListOf<Fold>()
    private var langFold: Fold? = null
    private var lookFold: Fold? = null

    /** Thẻ gập: một dòng (biểu tượng, tên, tóm tắt, ›); chạm để mở nội dung. Mỗi trang chỉ mở một mục. */
    private fun fold(page: Int, icon: String, title: String, body: LinearLayout, summary: () -> String): LinearLayout {
        body.background = null
        body.setPadding(dp(16), 0, dp(16), dp(16))
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = t.round(t.card, 22, if (t.dark) null else t.line)
        }
        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = t.pressable(0, 22)
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        head.addView(text(icon, 20f).apply { gravity = Gravity.CENTER; background = t.round(t.chip, 14) },
            LinearLayout.LayoutParams(dp(42), dp(42)).apply { rightMargin = dp(12) })
        val titles = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titles.addView(text(title, 16f, bold = true))
        val sub = text("", 13f, color = t.muted).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }
        titles.addView(sub, lp(top = 1))
        head.addView(titles, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val chevron = text("›", 24f, bold = true, color = t.muted).apply { gravity = Gravity.CENTER }
        head.addView(chevron, LinearLayout.LayoutParams(dp(28), dp(28)))
        box.addView(head)
        box.addView(body)
        body.visibility = View.GONE
        val f = Fold(page, box, body, sub, chevron, summary)
        folds += f
        head.setOnClickListener { toggleFold(f) }
        return box
    }

    private fun toggleFold(f: Fold) {
        val open = f.body.visibility != View.VISIBLE
        folds.filter { it.page == f.page && it !== f }.forEach { setFold(it, false) }
        setFold(f, open)
        // Mở xong cuộn cho đầu mục lên gần đỉnh màn hình.
        if (open) f.box.post { scroll.smoothScrollTo(0, (f.box.top - dp(12)).coerceAtLeast(0)) }
    }

    private fun setFold(f: Fold, open: Boolean) {
        f.body.visibility = if (open) View.VISIBLE else View.GONE
        f.chevron.animate().rotation(if (open) 90f else 0f).setDuration(150).start()
        if (open) MamTheme.popIn(f.body, 0, 8f)
    }

    private fun refreshFolds() {
        for (f in folds) {
            val s = runCatching(f.summary).getOrDefault("")
            if (f.sub.text.toString() != s) f.sub.text = s
            f.sub.visibility = if (f.body.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        }
    }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = t.round(t.card, 24, if (t.dark) null else t.line)
        setPadding(dp(18), dp(16), dp(18), dp(16))
    }

    private fun divider() = View(this).apply {
        setBackgroundColor(t.line)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).apply { leftMargin = dp(52); rightMargin = dp(12) }
    }

    private fun pill(label: String, filled: Boolean, onClick: () -> Unit) = TextView(this).apply {
        text = label; textSize = 14.5f; gravity = Gravity.CENTER
        t.style(this, 800)
        setTextColor(if (filled) t.onCoral else t.coral)
        background = if (filled) t.pressable(t.gradient(20, t.coral, t.pink, orientation = android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT))
                     else t.pressable(t.card, 20, t.coral)
        setPadding(dp(16), 0, dp(16), 0)
        setOnClickListener { onClick() }
        MamTheme.squishy(this)
    }

    private fun lp(top: Int = 0) = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
    ).apply { topMargin = dp(top) }
}
