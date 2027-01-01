package com.askai.mam

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView

/** Bong bóng Măm "ợ" ra: món đã ăn, chọn app AI, câu hỏi gợi ý, ô hỏi khác và câu trả lời. */
@SuppressLint("ViewConstructor")
class PanelView(context: Context, private val cb: Callbacks) : FrameLayout(context) {

    interface Callbacks {
        /** label: chữ hiện cho người dùng; prompt: nội dung thật gửi AI. */
        fun onAsk(label: String, prompt: String)
        fun onClose()
        fun onCopy(text: String)
        fun onInputFocusChanged(wantsKeyboard: Boolean)
        /** Chế độ miễn phí: chọn app AI để chuyển sang ("" = để Android hỏi app nào). */
        fun onPickApp(pkg: String)
        /** Món vừa ăn là chữ nhưng người dùng muốn lấy dạng ảnh của vùng đó. */
        fun onRetakeAsImage()
        /** Cất bảng để gom thêm món. */
        fun onCollectMore()
        /** Bật/tắt "📝 Chỉ gửi chữ" ngay trên bảng (đỡ tốn lượt gửi ảnh): đổi món sang chữ hoặc trả lại ảnh. */
        fun onTextModeChanged(on: Boolean) {}
        /** Bỏ món thứ index khỏi bụng Măm. */
        fun onRemoveItem(index: Int)
    }

    private val t = MamTheme(context)
    private fun dp(v: Int) = t.dp(v)
    private fun tv(size: Float, color: Int = t.ink, weight: Int = 500) =
        TextView(context).apply { textSize = size; setTextColor(color); t.style(this, weight) }

    // ---- Phần tử giao diện ----
    private val card: LinearLayout
    private val avatar = MamView(context).apply { mood = MamView.Mood.HAPPY; facingLeft = false }
    private val title = tv(17f, weight = 900).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
    private val status = tv(13.5f, t.muted, 600).apply { maxLines = 3 }
    private val progress = ProgressBar(context, null, android.R.attr.progressBarStyleSmall).apply {
        indeterminateTintList = android.content.res.ColorStateList.valueOf(t.coral); visibility = GONE
    }
    private val thumbs = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; clipChildren = false; clipToPadding = false }
    private val thumbActions = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    private val appLabel = sectionLabel(tr("HỎI BẰNG"))
    private val appRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
    private val appScroll = HorizontalScrollView(context).apply { addView(appRow); isHorizontalScrollBarEnabled = false; visibility = GONE }
    private val chipsLabel = sectionLabel(tr("HỎI NHANH"))
    private val chips = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private val questionView = tv(15f, t.coral, 800).apply { visibility = GONE }
    private val answer = tv(15.5f).apply { setLineSpacing(0f, 1.25f); setTextIsSelectable(true); visibility = GONE }
    private val actions = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; visibility = GONE }
    val input = EditText(context).apply {
        hint = tr("💭  Hỏi gì khác nè…")
        setHintTextColor(t.muted); setTextColor(t.ink); t.style(this, 600)
        textSize = 15f; maxLines = 3
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        imeOptions = EditorInfo.IME_ACTION_SEND
        background = t.round(t.field, 26)
        setPadding(dp(18), dp(13), dp(16), dp(13))
        isFocusable = false; isFocusableInTouchMode = false
    }
    private val scroll: ScrollView
    private var textPill: TextView? = null
    /** Dòng nhỏ dưới ảnh món: báo đang gửi dạng chữ (chế độ Chỉ gửi chữ / vừa đổi sang chữ). */
    private val textNote = tv(12.5f, t.coral, 800).apply { visibility = GONE }
    /** Đang bật "📝 Chỉ gửi chữ" trong cài đặt. */
    var textMode = false

    /** Dòng báo nhỏ dưới hàng nút món (vd không đọc được chữ). */
    fun note(msg: String) {
        textNote.text = msg
        textNote.visibility = VISIBLE
        MamTheme.popIn(textNote, 0, 0f)
    }
    private var lastAnswer = ""
    private var lastQuestion = ""

    /** Mở từ "Hỏi Măm" (bôi đen chữ / Chia sẻ): không có nút gom thêm món. */
    var standalone = false

    /** Tính cách đang dùng: đổi biểu cảm và lời thoại sau khi ăn. */
    var persona: Persona = Persona.byId(null)
        set(v) { field = v; avatar.badge = v.badge }

    init {
        clipChildren = false
        card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = t.round(t.card, 32)
            elevation = dp(18).toFloat()
            setPadding(dp(18), dp(10), dp(18), dp(16))
        }

        // Thanh nắm màu gradient ở đỉnh
        card.addView(View(context).apply { background = t.gradient(3, t.coral, t.pink, orientation = GradientDrawable.Orientation.LEFT_RIGHT) },
            LinearLayout.LayoutParams(dp(44), dp(5)).apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = dp(10) })

        // Đầu bảng: Măm + lời thoại + nút đóng
        val header = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        header.addView(avatar, LinearLayout.LayoutParams(dp(52), dp(52)).apply { rightMargin = dp(8) })
        val titles = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        titles.addView(title)
        val statusRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        statusRow.addView(progress, LinearLayout.LayoutParams(dp(14), dp(14)).apply { rightMargin = dp(6) })
        statusRow.addView(status)
        titles.addView(statusRow, lp(top = 3))
        header.addView(titles, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(MamTheme.squishy(tv(15f, t.muted, 800).apply {
            text = "✕"; gravity = Gravity.CENTER
            background = t.pressable(t.field, 20)
            contentDescription = tr("Đóng")
            setOnClickListener { cb.onClose() }
        }), LinearLayout.LayoutParams(dp(40), dp(40)).apply { leftMargin = dp(8) })
        card.addView(header)

        card.addView(HorizontalScrollView(context).apply {
            addView(thumbs); isHorizontalScrollBarEnabled = false; clipChildren = false; clipToPadding = false
            setPadding(dp(4), dp(6), dp(4), dp(6))
        }, lp(top = 8))
        card.addView(thumbActions, lp(top = 4))
        card.addView(textNote, lp(top = 4))

        card.addView(appLabel, lp(top = 10))
        card.addView(appScroll, lp(top = 6))

        val body = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; clipChildren = false }
        body.addView(chipsLabel, lp(top = 0))
        body.addView(chips, lp(top = 2))
        body.addView(questionView, lp(top = 4))
        body.addView(answer, lp(top = 8))
        body.addView(HorizontalScrollView(context).apply {
            addView(actions); isHorizontalScrollBarEnabled = false; clipToPadding = false
        }, lp(top = 12))
        scroll = MaxHeightScrollView(context, (resources.displayMetrics.heightPixels * 0.42f).toInt()).apply {
            addView(body); isVerticalScrollBarEnabled = true; clipToPadding = false; setPadding(0, 0, 0, dp(2))
        }
        card.addView(scroll, lp(top = 14))

        // Ô hỏi khác + nút gửi tròn gradient
        val inputRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        inputRow.addView(input, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        inputRow.addView(MamTheme.squishy(tv(18f, t.onCoral, 900).apply {
            text = "➤"; gravity = Gravity.CENTER
            background = t.pressable(t.gradient(26, t.coral, t.pink))
            contentDescription = tr("Gửi")
            setOnClickListener { submitInput() }
        }), LinearLayout.LayoutParams(dp(50), dp(50)).apply { leftMargin = dp(8) })
        card.addView(inputRow, lp(top = 14))

        input.setOnClickListener {
            input.isFocusable = true; input.isFocusableInTouchMode = true
            setTyping(true)
            cb.onInputFocusChanged(true)
            input.requestFocus()
        }
        input.setOnEditorActionListener { _, id, _ -> if (id == EditorInfo.IME_ACTION_SEND) { submitInput(); true } else false }

        resetActions()

        addView(card, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            setMargins(dp(8), dp(8), dp(8), dp(8))
        })

        // Trồi lên từ đáy màn hình, nảy nhẹ.
        card.translationY = dp(220).toFloat(); card.alpha = 0f
        card.post {
            card.animate().translationY(0f).alpha(1f).setDuration(420).setInterpolator(OvershootInterpolator(1.1f)).start()
        }
    }

    private fun submitInput() {
        val q = input.text.toString().trim()
        if (q.isEmpty()) { input.performClick(); return }
        input.setText("")
        releaseKeyboard()
        cb.onAsk(q, q)
    }

    /**
     * Đang gõ câu hỏi: bàn phím chiếm nửa màn hình nên thu bảng lại chỉ còn đầu bảng + ô nhập,
     * để ô nhập và nút ➤ luôn nằm ngay trên bàn phím (T-022). Đóng bàn phím thì hiện lại như cũ.
     */
    private var typing = false
    private val hiddenWhileTyping = mutableMapOf<View, Int>()
    private fun setTyping(on: Boolean) {
        if (on == typing) return
        typing = on
        val parts = listOfNotNull(thumbs.parent as? View, thumbActions, appLabel, appScroll, scroll)
        if (on) parts.forEach { hiddenWhileTyping[it] = it.visibility; it.visibility = GONE }
        else { hiddenWhileTyping.forEach { (v, vis) -> v.visibility = vis }; hiddenWhileTyping.clear() }
    }

    fun releaseKeyboard() {
        setTyping(false)
        input.clearFocus()
        input.isFocusable = false; input.isFocusableInTouchMode = false
        cb.onInputFocusChanged(false)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
            if (previewView != null) { closePreview(); return true }
            releaseKeyboard(); return true
        }
        return super.dispatchKeyEvent(event)
    }

    // ---- Cập nhật trạng thái ----

    fun showItems(items: List<Eaten>) {
        val imgs = items.count { it is Eaten.Image }
        val txts = items.size - imgs
        title.text = when {
            items.size > 1 -> trf("Măm đã ăn {0} món 🍱", items.size)
            imgs == 1 -> tr("Măm đã ăn 1 hình 📸")
            txts == 1 -> tr("Măm đã ăn 1 đoạn chữ 📝")
            else -> tr("Măm")
        }
        thumbs.removeAllViews()
        items.forEachIndexed { i, item ->
            // Ảnh/chữ đã ăn trông như những tấm polaroid dán nghiêng.
            val v: View = when (item) {
                is Eaten.Image -> ImageView(context).apply {
                    setImageBitmap(item.bitmap); scaleType = ImageView.ScaleType.CENTER_CROP
                    background = t.round(Color.WHITE, 10); setPadding(dp(3), dp(3), dp(3), dp(3))
                    clipToOutline = true
                }
                is Eaten.Text -> tv(12f, Color.parseColor("#2B2220"), 600).apply {
                    text = item.text; maxLines = 2; ellipsize = TextUtils.TruncateAt.END
                    background = t.round(Color.parseColor("#FFF7D6"), 10); setPadding(dp(10), dp(6), dp(10), dp(6))
                    gravity = Gravity.CENTER_VERTICAL
                }
            }
            v.elevation = dp(3).toFloat()
            val w = if (item is Eaten.Text) dp(150) else dp(56)
            // Mỗi món có nút ✕ nhỏ ở góc để bỏ món ăn nhầm.
            val box = FrameLayout(context).apply { clipChildren = false; clipToPadding = false; setPadding(0, dp(6), dp(6), 0) }
            box.addView(v, LayoutParams(w, dp(56)))
            box.addView(tv(12f, Color.WHITE, 900).apply {
                text = "✕"; gravity = Gravity.CENTER
                background = t.round(Color.parseColor("#2B2220"), 13)
                elevation = dp(5).toFloat()
                contentDescription = tr("Bỏ món này")
                setOnClickListener { cb.onRemoveItem(i) }
            }, LayoutParams(dp(26), dp(26), Gravity.TOP or Gravity.END).apply { topMargin = -dp(8); rightMargin = -dp(8) })
            box.contentDescription = tr("Chạm để xem to")
            box.setOnClickListener { showPreview(i, item) }
            box.rotation = if (i % 2 == 0) -3f else 3f
            thumbs.addView(box, LinearLayout.LayoutParams(w + dp(6), dp(62)).apply { rightMargin = dp(8) })
            if (i == items.lastIndex) MamTheme.popIn(box, 0, 10f)
        }
        thumbActions.removeAllViews()
        textNote.visibility = GONE
        // Pill bật/tắt "Chỉ gửi chữ": tô màu khi đang bật để nhìn là biết.
        textPill = pill(if (textMode) tr("✓ 📝 Chỉ gửi chữ") else tr("📝 Chỉ gửi chữ"), filled = textMode) {
            val on = !textMode
            textPill?.apply { if (on) { text = tr("⏳ Đang đọc chữ…"); isEnabled = false; alpha = 0.7f } }
            cb.onTextModeChanged(on)
        }.apply { textSize = 13f }
        thumbActions.addView(textPill)
        if (standalone) return
        thumbActions.addView(pill(tr("＋ Gom thêm món"), filled = true) { cb.onCollectMore() }.apply { textSize = 13f })
        if (items.lastOrNull() is Eaten.Text && (items.last() as Eaten.Text).source == null) {
            thumbActions.addView(pill(tr("📷 Lấy dạng ảnh")) { cb.onRetakeAsImage() }.apply { textSize = 13f })
        }
    }

    fun showChewing(itemCount: Int) {
        avatar.mood = MamView.Mood.CHEW
        progress.visibility = VISIBLE
        status.text = if (itemCount > 1) trf("Nhai {0} món một lúc… chờ xíu 🍪", itemCount) else tr("Nhai nhai nhai… chờ xíu 🍪")
        chips.removeAllViews(); chipsLabel.visibility = GONE
        questionView.visibility = GONE; answer.visibility = GONE; actions.visibility = GONE
        chips.visibility = VISIBLE
    }

    fun showSuggestions(s: Suggestions, asks: List<Ask>) {
        avatar.mood = persona.mood
        progress.visibility = GONE
        status.text = when {
            persona.id != Persona.CUTE -> funnyLine()
            s.summary.isNotBlank() -> "${s.kind.replaceFirstChar { it.uppercase() }} · ${s.summary}"
            else -> tr("Ngon ghê! Hỏi gì nè? 😋")
        }
        setChips(asks)
    }

    /** Chế độ miễn phí: hàng chọn app AI (có biểu tượng thật) + câu hỏi mẫu. */
    fun showFreeMode(asks: List<Ask>, apps: List<AiApp>, selected: String) {
        avatar.mood = persona.mood
        progress.visibility = GONE
        setChips(asks)
        questionView.visibility = GONE; answer.visibility = GONE; actions.visibility = GONE

        appRow.removeAllViews()
        val chosen = apps.firstOrNull { it.pkg == selected }
        for (a in apps) appRow.addView(appChip(a.label, a.pkg, a.pkg == chosen?.pkg) { cb.onPickApp(a.pkg) })
        appRow.addView(appChip(tr("App khác"), null, chosen == null) { cb.onPickApp("") })
        appLabel.visibility = VISIBLE; appScroll.visibility = VISIBLE
        status.text = when {
            apps.isEmpty() -> tr("Ơ, máy chưa có ChatGPT/Gemini/Claude 😅")
            persona.id != Persona.CUTE -> funnyLine()
            chosen != null -> trf("{0} Chọn câu hỏi, mình mở {1} cho nha", funnyLine(), chosen.label)
            else -> trf("{0} Chọn câu hỏi rồi chọn app nha", funnyLine())
        }
    }

    private fun funnyLine() = persona.lines.random()

    private fun setChips(questions: List<Ask>) {
        chips.removeAllViews()
        questions.forEachIndexed { i, q ->
            val c = chip(q, i)
            chips.addView(c, lp(top = 8))
            MamTheme.popIn(c, 60L * i)
        }
        chipsLabel.visibility = VISIBLE
        chips.visibility = VISIBLE
    }

    fun showAsking(question: String, modelLabel: String) {
        avatar.mood = MamView.Mood.CHEW
        progress.visibility = VISIBLE
        status.text = trf("Đang hỏi {0}… 🧠", modelLabel)
        chips.visibility = GONE; chipsLabel.visibility = GONE
        questionView.text = "❓ $question"; questionView.visibility = VISIBLE
        lastQuestion = question
        resetActions()
        answer.text = ""; answer.visibility = VISIBLE
        actions.visibility = GONE
    }

    fun showPartialAnswer(text: String) {
        answer.text = text
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }

    fun showAnswer(text: String) {
        avatar.mood = persona.mood
        lastAnswer = text
        progress.visibility = GONE
        status.text = tr("Xong rồi nè! ✨")
        answer.text = text
        actions.visibility = VISIBLE
        MamTheme.popIn(actions)
    }

    private fun resetActions() {
        actions.removeAllViews()
        actions.addView(pill("📋  Copy", filled = true) { cb.onCopy(lastAnswer) })
        actions.addView(pill(tr("💬  Hỏi thêm")) { input.performClick() })
        actions.addView(pill(tr("🚩 Báo cáo")) { showReportReasons() })
    }

    /** Report an AI answer (Google Play AI-generated content policy): pick a reason, the answer is hidden and sent to the developer. */
    private fun showReportReasons() {
        actions.removeAllViews()
        actions.addView(tv(13f, t.muted, 800).apply {
            text = tr("Báo cáo câu trả lời này vì:"); gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40)).apply { rightMargin = dp(8) }
        })
        for (r in listOf(tr("Xúc phạm / độc hại"), tr("Sai sự thật"), tr("Không phù hợp"), tr("Lý do khác"))) {
            actions.addView(pill(r) {
                Feedback.report(context, r, lastQuestion, lastAnswer)
                answer.text = tr("🚩 Đã báo cáo và ẩn câu trả lời này. Cảm ơn bạn!")
                actions.visibility = GONE
            })
        }
    }

    fun showError(msg: String) {
        avatar.mood = MamView.Mood.SAD
        progress.visibility = GONE
        status.text = "😵 $msg"
        chips.visibility = VISIBLE
    }

    // ---- Tiện ích giao diện ----

    private fun sectionLabel(s: String) = tv(11.5f, t.muted, 900).apply {
        text = s; letterSpacing = 0.12f; visibility = GONE
    }

    /** Emoji hợp với câu hỏi. */
    private fun emojiFor(q: String): String {
        val s = q.lowercase()
        return when {
            tr("so sánh") in s -> "⚖️"
            tr("tóm tắt") in s -> "⚡"
            tr("dịch") in s || tr("đọc chữ") in s -> "🌐"
            tr("phân tích") in s -> "🔍"
            tr("đúng không") in s || tr("kiểm") in s -> "🕵️"
            tr("soạn") in s || tr("trả lời") in s -> "✍️"
            tr("nên làm gì") in s -> "💡"
            tr("ý nghĩa") in s -> "📖"
            tr("đây là gì") in s || tr("là gì") in s -> "🤔"
            tr("giải thích") in s -> "🧐"
            else -> "💬"
        }
    }

    private fun chip(q: Ask, i: Int): View {
        val (bgc, deep) = t.pastels[i % t.pastels.size]
        // Nút "chính" của tính cách (vd Combat) nổi bật: gradient đỏ cam, chữ trắng to.
        val heroColors = if (persona.id == Persona.COMBAT) intArrayOf(Color.parseColor("#FF4D4D"), Color.parseColor("#D11F3A"))
                         else intArrayOf(t.coral, t.pink)
        return MamTheme.squishy(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = when {
                q.hero -> t.pressable(t.gradient(20, *heroColors, orientation = GradientDrawable.Orientation.LEFT_RIGHT))
                q.mine -> t.pressable(bgc, 20, deep)
                else -> t.pressable(bgc, 20)
            }
            if (q.hero) elevation = dp(3).toFloat()
            setPadding(dp(10), dp(if (q.hero) 12 else 10), dp(14), dp(if (q.hero) 12 else 10))
            addView(tv(18f).apply {
                text = q.emoji ?: emojiFor(q.label); gravity = Gravity.CENTER
                background = t.round(if (q.hero) 0x33FFFFFF else if (t.dark) 0x22FFFFFF else Color.WHITE, 16)
            }, LinearLayout.LayoutParams(dp(38), dp(38)).apply { rightMargin = dp(12) })
            addView(tv(if (q.hero) 16f else 15f, if (q.hero) Color.WHITE else t.ink, if (q.hero) 900 else 700).apply { text = q.label },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(tv(18f, if (q.hero) Color.WHITE else deep, 900).apply { text = "→"; setPadding(dp(8), 0, 0, 0) })
            setOnClickListener { cb.onAsk(q.label, q.prompt) }
        })
    }

    private fun appChip(label: String, pkg: String?, on: Boolean, onClick: () -> Unit) = MamTheme.squishy(LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        background = if (on) t.pressable(t.gradient(22, t.coral, t.pink, orientation = GradientDrawable.Orientation.LEFT_RIGHT))
                     else t.pressable(t.field, 22)
        setPadding(dp(6), dp(5), dp(14), dp(5))
        val icon = pkg?.let { runCatching { context.packageManager.getApplicationIcon(it) }.getOrNull() }
        if (icon != null) {
            addView(ImageView(context).apply {
                setImageDrawable(icon); background = t.round(Color.WHITE, 15); setPadding(dp(2), dp(2), dp(2), dp(2)); clipToOutline = true
            }, LinearLayout.LayoutParams(dp(30), dp(30)).apply { rightMargin = dp(8) })
        } else {
            addView(tv(16f, if (on) t.onCoral else t.muted, 900).apply { text = "⋯"; gravity = Gravity.CENTER },
                LinearLayout.LayoutParams(dp(30), dp(30)).apply { rightMargin = dp(4) })
        }
        addView(tv(14.5f, if (on) t.onCoral else t.ink, if (on) 900 else 700).apply { text = label })
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(42)).apply { rightMargin = dp(8) }
    })

    private fun pill(label: String, filled: Boolean = false, onClick: () -> Unit) = MamTheme.squishy(tv(14f, if (filled) t.onCoral else t.coral, 800).apply {
        text = label; gravity = Gravity.CENTER
        background = if (filled) t.pressable(t.gradient(20, t.coral, t.pink, orientation = GradientDrawable.Orientation.LEFT_RIGHT))
                     else t.pressable(t.card, 20, t.coral)
        setPadding(dp(16), 0, dp(16), 0)
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40)).apply { rightMargin = dp(8) }
    }) as TextView

    /** Xem to món đã ăn để kiểm tra Măm ăn đúng chưa (T-024). Bỏ món chỉ khi người dùng bấm hẳn nút xoá. */
    private var previewView: View? = null
    private fun showPreview(index: Int, item: Eaten) {
        closePreview()
        val maxH = (resources.displayMetrics.heightPixels * 0.55f).toInt()
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = t.round(t.card, 32); elevation = dp(18).toFloat()
            setPadding(dp(18), dp(16), dp(18), dp(16))
            isClickable = true   // chạm vào khung không lọt xuống nền (nền của AskActivity chạm là đóng)
        }
        box.addView(tv(16f, weight = 900).apply { text = tr("Món Măm đã ăn") })
        val content: View = when (item) {
            is Eaten.Image -> ImageView(context).apply {
                setImageBitmap(item.bitmap); adjustViewBounds = true; maxHeight = maxH
                scaleType = ImageView.ScaleType.FIT_CENTER
                background = t.round(t.field, 16); setPadding(dp(6), dp(6), dp(6), dp(6)); clipToOutline = true
            }
            is Eaten.Text -> MaxHeightScrollView(context, maxH).apply {
                addView(tv(15f).apply {
                    text = item.text; setLineSpacing(0f, 1.2f); setTextIsSelectable(true)
                    background = t.round(Color.parseColor("#FFF7D6"), 16); setPadding(dp(14), dp(12), dp(14), dp(12))
                })
            }
        }
        box.addView(content, lp(top = 10))
        val btns = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.END or Gravity.CENTER_VERTICAL }
        btns.addView(pill(tr("🗑 Bỏ món này")) { closePreview(); cb.onRemoveItem(index) })
        btns.addView(pill(tr("Xong"), filled = true) { closePreview() }.apply { (layoutParams as LinearLayout.LayoutParams).rightMargin = 0 })
        box.addView(btns, lp(top = 14))
        card.visibility = GONE
        addView(box, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(dp(8), dp(8), dp(8), dp(8)) })
        previewView = box
        MamTheme.popIn(box, 0, 0f)
    }

    /** Back: đang xem to thì chỉ đóng phần xem to. Trả về true nếu đã xử lý. */
    fun backOnPreview(): Boolean { if (previewView == null) return false; closePreview(); return true }

    private fun closePreview() {
        previewView?.let { removeView(it) }
        previewView = null
        card.visibility = VISIBLE
    }

    private fun lp(top: Int = 0) = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
    ).apply { topMargin = dp(top) }

    private class MaxHeightScrollView(context: Context, private val maxH: Int) : ScrollView(context) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(maxH, MeasureSpec.AT_MOST))
        }
    }
}
