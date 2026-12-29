package com.askai.mam

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * Xưởng tự tạo nhân vật: chọn ảnh (người thân, thú cưng, hình tự vẽ) hoặc thân vẽ, cách gom,
 * màu thân, mũ/tóc, mặt, mắt và câu thoại. Thiết kế + xem thử miễn phí; dùng trên màn hình cần
 * mở khoá gói "studio" một lần qua Google Play.
 */
class StudioActivity : Activity() {

    private lateinit var t: MamTheme
    private lateinit var prefs: Prefs
    private fun dp(v: Int) = t.dp(v)

    private lateinit var preview: MamView
    private lateinit var previewName: TextView
    private lateinit var options: LinearLayout
    private lateinit var actions: LinearLayout
    private lateinit var nameField: EditText
    private val shoutFields = ArrayList<EditText>()
    private lateinit var root: View

    // Bản thiết kế đang sửa.
    private var emoji = "🎨"
    private var style = Hero.Style.HUG
    private var tool = true
    private var hat = ""
    private var face = ""
    private var body = "coral"
    private var eyes = ""
    private var photo = false

    private var store: Store.Session? = null
    /** Bấm "Mở khoá & dùng": mua xong thì tự chuyển sang nhân vật này. */
    private var useAfterBuy = false
    /** Thiết kế lúc mở Xưởng: thoát mà khác cái này thì tự lưu nháp. */
    private var startKey = ""

    /** Thoát Xưởng (nút ‹ hoặc Back): có thay đổi thì tự lưu bản nháp, không để mất thiết kế. */
    private fun leave() {
        val d = draft()
        if (startKey.isNotEmpty() && Studio.key(d) != startKey) {
            Studio.save(this, d); startKey = Studio.key(d)
            toast(tr("Đã lưu bản nháp ✓"))
        }
        finish()
    }

    @Deprecated("Activity API")
    override fun onBackPressed() = leave()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        t = MamTheme(this); prefs = Prefs(this)
        window.statusBarColor = t.bg; window.navigationBarColor = t.bg
        if (!t.dark) window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        store = Store.Session(this, storeListener).also { it.start() }

        val h = Studio.hero(this)
        emoji = h.emoji; style = h.style; tool = h.look.tool != null || style == Hero.Style.CHOMP
        hat = h.look.hat; face = h.look.face; body = h.look.body; eyes = h.look.eyes; photo = h.look.photo

        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(16), dp(18), dp(32)) }

        // ---- thanh trên ----
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        bar.addView(text("‹", 30f, bold = true, color = t.coral).apply { setPadding(0, 0, dp(14), dp(4)); setOnClickListener { leave() } })
        bar.addView(text(tr("🎨 Xưởng"), 22f, bold = true).apply { t.style(this, 900) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        bar.addView(pill(tr("🎲 Ngẫu nhiên"), filled = false) { randomize() }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36)))
        col.addView(bar)

        // ---- ô xem thử ----
        val stage = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            background = t.gradient(28, 0xFFFFE3B0.toInt(), 0xFFFFC2B0.toInt(), 0xFFE7D4FF.toInt())
            setPadding(dp(16), dp(18), dp(16), dp(14))
        }
        preview = MamView(this).apply {
            mood = MamView.Mood.DRAG; facingLeft = false
            contentDescription = tr("Xem thử nhân vật")
            setOnClickListener { demo() }
        }
        stage.addView(preview, LinearLayout.LayoutParams(dp(140), dp(140)))
        previewName = text("", 18f, bold = true, color = Color.parseColor("#2B2220")).apply { gravity = Gravity.CENTER }
        stage.addView(previewName, lp(top = 4))
        stage.addView(text(tr("👆 Chạm vào nhân vật để xem thử cách gom"), 12.5f, color = Color.parseColor("#7A4A3A")).apply { gravity = Gravity.CENTER }, lp(top = 2))
        col.addView(stage, lp(top = 14))

        options = card()
        col.addView(options, lp(top = 14))

        // ---- tên + câu thoại (giữ nguyên ô nhập, không dựng lại) ----
        val words = card()
        words.addView(label(tr("✏️ Tên nhân vật")))
        nameField = field(tr("Vd: Mèo Mướp, Bà Ngoại, Siêu nhân Bin"), h.name.takeIf { Studio.hasDesign(this) } ?: "", 24)
        words.addView(nameField, lp(top = 6))
        words.addView(label(tr("💬 Câu thoại khi gom xong")), lp(top = 16))
        words.addView(text(tr("Chữ bay lên mỗi lần nhân vật ăn xong, chọn ngẫu nhiên một câu."), 12.5f, color = t.muted), lp(top = 2))
        val hints = listOf(tr("Vd: Của bà hết!"), "Vd: Meo meo, ngon!", tr("Vd: Hỏi AI liền nè"))
        for (i in 0 until 3) {
            val f = field(hints[i], h.shout.getOrNull(i)?.takeIf { Studio.hasDesign(this) } ?: "", 30)
            shoutFields += f
            words.addView(f, lp(top = 6))
        }
        val watcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(e: Editable?) = refreshPreview()
        }
        nameField.addTextChangedListener(watcher)
        shoutFields.forEach { it.addTextChangedListener(watcher) }
        col.addView(words, lp(top = 14))

        actions = card()
        col.addView(actions, lp(top = 14))

        val scroll = ScrollView(this).apply { setBackgroundColor(t.bg); isFillViewport = true; addView(col) }
        root = scroll
        setContentView(scroll)
        startKey = Studio.key(draft())
        scroll.clipToPadding = false
        Bars.fit(scroll)
        Bars.icons(window, t.bg)
        buildOptions(); buildActions(); refreshPreview()
        t.fontify(scroll)
    }

    override fun onResume() {
        super.onResume()
        store?.refresh()
        // Có thể vừa chọn ảnh xong.
        if (::options.isInitialized) { buildOptions(); refreshPreview(); t.fontify(root) }
    }

    override fun onDestroy() {
        store?.end(); store = null
        super.onDestroy()
    }

    // ------------------------------------------------------------ bản thiết kế

    private fun draft(): Hero = Studio.build(
        nameField.text.toString(), emoji, style,
        Hero.Look(tool = if (tool && style != Hero.Style.CHOMP) style else null, hat = hat, face = face, body = body, eyes = eyes,
            photo = photo && StudioPhoto.get(this) != null),
        shoutFields.map { it.text.toString() }.filter { it.isNotBlank() }.ifEmpty { Studio.DEFAULT.shout },
    )

    private fun refreshPreview() {
        val d = draft()
        preview.heroDraft = d
        previewName.text = "${d.emoji}  ${d.name}"
    }

    /** Đổi một lựa chọn: dựng lại các hàng chọn, Măm nhai một cái cho vui. */
    private fun changed() {
        buildOptions(); refreshPreview(); t.fontify(options)
        preview.mood = MamView.Mood.CHEW
        preview.removeCallbacks(backToHappy); preview.postDelayed(backToHappy, 700)
    }
    private val backToHappy = Runnable { preview.mood = MamView.Mood.DRAG }

    private fun randomize() {
        style = Studio.STYLES.random().first
        hat = Studio.HATS.drop(1).filter { it.first != hat }.random().first
        face = if (Math.random() < 0.75) Studio.FACES.drop(1).random().first else ""
        eyes = Studio.EYES.random().first
        body = Hero.BODIES.drop(1).filter { it.id != body }.random().id
        emoji = Studio.EMOJIS.random()
        tool = true
        changed()
    }

    private fun demo() = Demo.gather(this, preview, draft(), run {
        val loc = IntArray(2); options.getLocationOnScreen(loc)
        Rect(loc[0] + dp(8), loc[1] + dp(8), loc[0] + options.width - dp(8), loc[1] + dp(150))
    })

    // ------------------------------------------------------------ các hàng chọn

    private fun buildOptions() {
        options.removeAllViews()
        val hasPhoto = StudioPhoto.get(this) != null

        options.addView(label(tr("⚡ Cách gom")))
        options.addView(chips(Studio.STYLES.map { it.first.name to it.second }, style.name) { style = Hero.Style.valueOf(it); changed() }, lp(top = 6))
        options.addView(text(howTo(style), 12.5f, color = t.muted), lp(top = 6))
        if (style != Hero.Style.CHOMP) {
            options.addView(chips(listOf("1" to tr("Cầm dụng cụ trên tay"), "0" to tr("Tay không")), if (tool) "1" else "0") { tool = it == "1"; changed() }, lp(top = 8))
        }

        options.addView(label(tr("🖼️ Hình dáng")), lp(top = 18))
        options.addView(chips(listOf("0" to tr("🎨 Thân vẽ"), "1" to tr("📷 Ảnh của bạn")), if (photo) "1" else "0") { photo = it == "1"; changed() }, lp(top = 6))
        if (photo) {
            options.addView(text(
                if (hasPhoto) tr("Dùng ảnh riêng của Măm (ảnh người thân, thú cưng, hình tự vẽ). Mũ và dụng cụ vẫn đội/cầm trên ảnh.")
                else tr("Chọn ảnh người thân, thú cưng hay hình tự vẽ. Măm tự tách nền để ảnh há miệng ăn."),
                12.5f, color = t.muted), lp(top = 6))
            options.addView(pill(if (hasPhoto) tr("Đổi ảnh khác") else tr("📷 Chọn ảnh từ máy"), filled = !hasPhoto) { pickPhoto() },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(38)).apply { topMargin = dp(8) })
        } else {
            options.addView(label(tr("🎨 Màu thân")), lp(top = 16))
            options.addView(swatches(), lp(top = 6))
        }

        options.addView(label(tr("🎩 Mũ & tóc")), lp(top = 18))
        options.addView(chips(Studio.HATS, hat) { hat = it; changed() }, lp(top = 6))

        if (!photo) {
            options.addView(label(tr("😎 Phụ kiện mặt")), lp(top = 18))
            options.addView(chips(Studio.FACES, face) { face = it; changed() }, lp(top = 6))
            options.addView(label(tr("👀 Đôi mắt")), lp(top = 18))
            options.addView(chips(Studio.EYES, eyes) { eyes = it; changed() }, lp(top = 6))
        }

        options.addView(label(tr("🏷️ Biểu tượng")), lp(top = 18))
        options.addView(chips(Studio.EMOJIS.map { it to it }, emoji, big = true) { emoji = it; changed() }, lp(top = 6))
    }

    private fun howTo(s: Hero.Style) = when (s) {
        Hero.Style.CHOMP -> tr("Thả lên món nào ăn món đó, như Măm gốc.")
        Hero.Style.SWAT -> tr("Lướt qua các món, dừng nửa giây là \"bốp\" lấy món đó. Nhanh gấp đôi.")
        Hero.Style.NET -> tr("Kéo đi một vòng quanh thứ muốn lấy: lưới quây gọn cả vùng.")
        Hero.Style.HUG -> tr("Thả lên bài viết hay chuỗi tin nhắn: ôm trọn cả cụm.")
        Hero.Style.GRAVITY -> tr("Thả xuống là hố đen hút sạch cả màn hình, có rung và âm thanh.")
        Hero.Style.ZAP -> tr("Thả lên một món: sét giật lan sang các món kề trên dưới, kéo cả chuỗi về một lượt.")
        Hero.Style.WIND -> tr("Thả xuống chỗ nào: gió lốc cuốn hết chữ và hình từ đó lên tới đỉnh màn hình.")
        Hero.Style.EARTH -> tr("Thả lên món nào là đất nứt, món đó hoá đá vỡ thành tảng lăn về. Giữ yên ~1 giây để đập liên hoàn.")
        Hero.Style.LIGHT -> tr("Thả lên món nào là luồng sáng chiếu xuống, món đó tan thành hạt sáng bay về. Giữ yên ~1 giây để chiếu liên hoàn.")
        Hero.Style.DARK -> tr("Thả lên món nào là bóng tối loang ra kéo món đó chìm xuống, hoá khói tím bay về. Giữ yên ~1 giây để nuốt liên hoàn.")
        Hero.Style.FIRE -> tr("Thả lên món nào là lửa đốt món đó thành tàn tro, khói bay lên rồi hít vào. Giữ yên ~1 giây để đốt liên hoàn.")
        Hero.Style.WATER -> tr("Thả xuống chỗ nào: lốc xoáy nước cuốn hết chữ và hình từ đó xuống đáy màn hình.")
    }

    private fun chips(items: List<Pair<String, String>>, selected: String, big: Boolean = false, onPick: (String) -> Unit): View {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        items.forEach { (id, label) ->
            val on = id == selected
            row.addView(TextView(this).apply {
                text = label; textSize = if (big) 20f else 13.5f; gravity = Gravity.CENTER
                setTextColor(if (on) t.coral else t.ink)
                t.style(this, if (on) 800 else 600)
                background = t.pressable(if (on) t.chip else t.card, 18, if (on) t.coral else t.line)
                setPadding(dp(if (big) 8 else 14), 0, dp(if (big) 8 else 14), 0)
                minWidth = dp(if (big) 46 else 0)
                setOnClickListener { if (!on) onPick(id) }
                MamTheme.squishy(this)
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(if (big) 46 else 38)).apply { rightMargin = dp(8) })
        }
        return HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false; clipToPadding = false
            addView(row)
            // Cuộn tới lựa chọn đang chọn.
            post { val i = items.indexOfFirst { it.first == selected }; row.getChildAt(i)?.let { smoothScrollTo((it.left - dp(24)).coerceAtLeast(0), 0) } }
        }
    }

    private fun swatches(): View {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        Hero.BODIES.forEach { b ->
            val on = b.id == body
            val dot = FrameLayout(this).apply {
                background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Color.parseColor(b.light), Color.parseColor(b.dark))).apply {
                    shape = GradientDrawable.OVAL
                    if (on) setStroke(dp(3), t.ink) else setStroke(dp(1), t.line)
                }
                contentDescription = b.label
                setOnClickListener { if (!on) { body = b.id; changed() } }
                MamTheme.squishy(this)
            }
            row.addView(dot, LinearLayout.LayoutParams(dp(36), dp(36)).apply { rightMargin = dp(10) })
        }
        return HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(row) }
    }

    // ------------------------------------------------------------ lưu, mở khoá

    private fun buildActions() {
        actions.removeAllViews()
        val owned = Store.owns(this, Hero.CUSTOM)
        val st = store
        val product = Store.studioProduct(this)
        val price = st?.price(product) ?: Store.fallbackPrice(product)
        if (owned) {
            actions.addView(text(tr("✅ Bạn đã mở khoá Xưởng: tạo và sửa nhân vật thoả thích."), 13.5f, color = t.muted))
            actions.addView(pill(tr("💾 Lưu & dùng nhân vật này"), filled = true) { saveAndUse() },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)).apply { topMargin = dp(12) })
        } else {
            actions.addView(text(tr("Thiết kế và xem thử thoải mái. Muốn đưa nhân vật ra màn hình thì mở khoá Xưởng một lần."), 13.5f, color = t.muted))
            actions.addView(pill(tr("Lưu bản nháp"), filled = true) { Studio.save(this, draft()); startKey = Studio.key(draft()); toast(tr("Đã lưu bản nháp ✓")) },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)).apply { topMargin = dp(12) })
            actions.addView(pill(if (product == Store.ALL_IN) trf("Mở khoá bằng Trọn gói · {0}", price) else trf("Mở khoá Xưởng · {0}", price), filled = false) {
                Studio.save(this, draft()); useAfterBuy = true
                st?.buy(this, product) ?: toast(tr("Đang kết nối Google Play…"))
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42)).apply { topMargin = dp(8) })
            if (product == Store.ALL_IN) actions.addView(text(tr("Trọn gói gồm Xưởng, cả 8 nhân vật hiệu ứng và nhân vật mới sau này."), 12f, color = t.muted), lp(top = 6))
            val foot = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            foot.addView(text(when (st?.state) {
                Store.State.READY -> tr("Thanh toán qua Google Play.")
                Store.State.UNAVAILABLE -> tr("Mở khoá cần cài Măm từ Google Play.")
                else -> tr("Đang kết nối Google Play…")
            }, 12f, color = t.muted), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            foot.addView(text(tr("Khôi phục"), 12.5f, bold = true, color = t.coral).apply {
                setPadding(dp(8), dp(6), 0, dp(6)); setOnClickListener { st?.refresh(userAsked = true) }
            })
            actions.addView(foot, lp(top = 8))
        }
    }

    private fun saveAndUse() {
        val h = draft()
        Studio.save(this, h); startKey = Studio.key(h)
        prefs.hero = Hero.CUSTOM
        toast(trf("{0} {1} đã ra trực màn hình!", h.emoji, h.name))
        finish()
    }

    private val storeListener = object : Store.Listener {
        override fun onStoreChanged() {
            if (isFinishing) return
            if (useAfterBuy && Store.owns(this@StudioActivity, Hero.CUSTOM)) { useAfterBuy = false; saveAndUse(); return }
            buildActions(); t.fontify(actions)
        }
        override fun onStoreMessage(msg: String) { if (!isFinishing) toast(msg) }
    }

    // ------------------------------------------------------------ chọn ảnh (dùng chung trình tách nền của "Hình của Măm")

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
            photo = true
            startActivity(Intent(this, AvatarActivity::class.java).setData(uri).putExtra(EXTRA_STUDIO, true).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        }
    }

    companion object { private const val REQ_PICK = 8 }

    // ------------------------------------------------------------ tiện ích giao diện

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

    private fun text(s: String, size: Float, bold: Boolean = false, color: Int = t.ink) = TextView(this).apply {
        text = s; textSize = size; setTextColor(color); t.style(this, if (bold) 800 else 500)
    }

    private fun label(s: String) = text(s, 15f, bold = true)

    private fun field(h: String, v: String, max: Int) = EditText(this).apply {
        hint = h; setHintTextColor(t.muted); setTextColor(t.ink); textSize = 15f; t.style(this, 600)
        setText(v); maxLines = 1; isSingleLine = true
        filters = arrayOf(InputFilter.LengthFilter(max))
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        background = t.round(t.field, 14); setPadding(dp(14), dp(12), dp(14), dp(12))
    }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = t.round(t.card, 24, if (t.dark) null else t.line)
        setPadding(dp(18), dp(16), dp(18), dp(16))
    }

    private fun pill(label: String, filled: Boolean, onClick: () -> Unit) = TextView(this).apply {
        text = label; textSize = 14.5f; gravity = Gravity.CENTER
        t.style(this, 800)
        setTextColor(if (filled) t.onCoral else t.coral)
        background = if (filled) t.pressable(t.gradient(20, t.coral, t.pink, orientation = GradientDrawable.Orientation.LEFT_RIGHT))
                     else t.pressable(t.card, 20, t.coral)
        setPadding(dp(16), 0, dp(16), 0)
        setOnClickListener { onClick() }
        MamTheme.squishy(this)
    }

    private fun lp(top: Int = 0) = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
    ).apply { topMargin = dp(top) }
}
