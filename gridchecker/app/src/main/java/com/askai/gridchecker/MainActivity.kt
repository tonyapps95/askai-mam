package com.askai.gridchecker

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.text.method.DigitsKeyListener
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.google.ar.core.ArCoreApk
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import org.json.JSONArray

/** Màn hình chính: các bức tường, loại đồ dán và số lượng cần mua. */
class MainActivity : Activity() {
    private lateinit var ui: Ui
    private lateinit var store: Store
    private lateinit var wallBox: LinearLayout
    private lateinit var chipRow: LinearLayout
    private lateinit var fields: LinearLayout
    private lateinit var resultBox: LinearLayout
    private var walls = emptyList<Wall>()
    /** Lựa chọn đang nhập; null khi ô kích thước còn trống hoặc sai. */
    private var material: Material? = null
    private var kind = Kind.TILE

    private class Preset(val name: String, val kind: Kind, val w: Double, val h: Double)
    private val presets = listOf(
        Preset("Xốp dán 70 × 77", Kind.TILE, 70.0, 77.0),
        Preset("Miếng 30 × 30", Kind.TILE, 30.0, 30.0),
        Preset("Miếng 30 × 60", Kind.TILE, 30.0, 60.0),
        Preset("Miếng 60 × 60", Kind.TILE, 60.0, 60.0),
        Preset("Decal cuộn 45 cm × 10 m", Kind.ROLL, 45.0, 1000.0),
        Preset("Giấy cuộn 53 cm × 10 m", Kind.ROLL, 53.0, 1000.0),
        Preset("Giấy cuộn 106 cm × 15,6 m", Kind.ROLL, 106.0, 1560.0),
    )

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        ui = Ui(this); store = Store(this)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        walls = store.walls
        store.material.let { material = it; kind = it.kind }

        val body = ui.column()
        body.addView(ui.text("GridChecker", 28, bold = true))
        body.addView(ui.text("Quét phòng, ô hiện ngay trên tường kèm kích thước.", 15, ui.color(R.color.muted)), ui.lp(2))
        body.addView(ui.primary("Quét phòng bằng camera") { measure(false) }, ui.lp(16))
        body.addView(ui.row().apply {
            addView(ui.secondary("Đo khoảng cách") { measure(true) }, ui.weight())
            addView(ui.secondary("Nhập tay") { edit(-1) }, ui.weight(8))
        }, ui.lp(8))

        body.addView(section("Tường cần dán"), ui.lp(24))
        wallBox = ui.column(); body.addView(wallBox)
        body.addView(section("Loại đồ dán"), ui.lp(24))
        chipRow = ui.row()
        val chips = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(chipRow) }
        body.addView(chips, ui.lp(8))
        // Mở app là thấy ngay loại đang chọn, kể cả khi nó nằm cuối hàng.
        chips.post { (0 until chipRow.childCount).map(chipRow::getChildAt).find { it.isSelected }?.let { chips.scrollTo(it.left, 0) } }
        fields = ui.column(); body.addView(fields)
        body.addView(section("Cần mua"), ui.lp(24))
        resultBox = ui.card(); body.addView(resultBox, ui.lp(8))
        body.addView(ui.text("Phần đo bằng camera chạy trên Dịch vụ Google Play cho AR (ARCore) của Google LLC, theo Chính sách quyền riêng tư của Google. " +
            "App không lưu và không gửi hình ảnh đi đâu.", 12, ui.color(R.color.muted)), ui.lp(24))

        val scroll = ScrollView(this).apply { clipToPadding = false; addView(body) }
        ViewCompat.setOnApplyWindowInsetsListener(scroll) { v, i ->
            val b = i.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime())
            val m = ui.dp(16); v.setPadding(b.left + m, b.top + m, b.right + m, b.bottom + m); i
        }
        setContentView(scroll)
        // Hỏi trước ở nền để lúc bấm nút đã có câu trả lời.
        runCatching { ArCoreApk.getInstance().checkAvailability(this) }
        showWalls(); showChips(); showFields(); showResult()
    }

    /** Có ARCore thì dùng ARCore (chính xác hơn), không thì đo bằng cảm biến xoay. */
    private fun measure(free: Boolean) {
        fun open(c: Class<*>) = startActivityForResult(Intent(this, c).putExtra(MeasureActivity.FREE, free), if (free) REQ_FREE else REQ_WALL)
        val ar = runCatching { ArCoreApk.getInstance().checkAvailability(this) }.getOrDefault(ArCoreApk.Availability.UNKNOWN_ERROR)
        when {
            ar == ArCoreApk.Availability.SUPPORTED_INSTALLED -> open(MeasureActivity::class.java)
            store.noAr || !ar.isSupported -> open(SensorActivity::class.java)
            else -> AlertDialog.Builder(this).setTitle("Chọn cách đo")
                .setMessage("Cài thêm \"Dịch vụ Google Play cho AR\" thì đo chính xác hơn và ô tự hiện trên tường. Nếu CH Play báo máy không dùng được, chọn đo luôn.")
                .setPositiveButton("Đo luôn") { _, _ -> open(SensorActivity::class.java) }
                .setNegativeButton("Cài thêm") { _, _ -> open(MeasureActivity::class.java) }.show()
        }
    }

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        val json = data?.getStringExtra(MeasureActivity.WALLS) ?: return
        if (req != REQ_WALL || res != RESULT_OK) return
        val a = JSONArray(json)
        for (i in 0 until a.length()) save(walls + Wall.fromJson(a.getJSONObject(i)).copy(name = nextName()))
    }

    private fun section(s: String) = ui.text(s, 18, bold = true).apply { isAccessibilityHeading = true }

    private var View.isAccessibilityHeading: Boolean
        get() = false
        set(v) = ViewCompat.setAccessibilityHeading(this, v)

    private fun nextName(): String = generateSequence(1) { it + 1 }.map { "Tường $it" }.first { n -> walls.none { it.name == n } }

    private fun save(list: List<Wall>) { walls = list; store.walls = list; showWalls(); showResult() }

    // ---------------- Tường ----------------

    private fun showWalls() {
        wallBox.removeAllViews()
        if (walls.isEmpty()) {
            wallBox.addView(ui.text("Chưa có tường nào. Quét phòng hoặc nhập tay để bắt đầu.", 15, ui.color(R.color.muted)), ui.lp(8))
            return
        }
        walls.forEachIndexed { i, w ->
            wallBox.addView(ui.card().apply {
                addView(ui.row().apply {
                    addView(ui.text(w.name, 16, bold = true), ui.weight())
                    addView(ui.text("Sửa", 15, ui.color(R.color.brand), true))
                })
                addView(ui.text("Rộng ${Fmt.both(w.w)}\nCao ${Fmt.both(w.h)}", 15), ui.lp(4))
                val doors = if (w.openings.isEmpty()) "" else " (đã trừ ${w.openings.size} ô cửa)"
                addView(ui.text("Diện tích dán ${Fmt.num(w.net)} m²$doors", 15, ui.color(R.color.muted)), ui.lp(2))
                isClickable = true; isFocusable = true
                contentDescription = "Sửa ${w.name}, rộng ${Fmt.m(w.w)}, cao ${Fmt.m(w.h)}"
                setOnClickListener { edit(i) }
            }, ui.lp(8))
        }
    }

    /** Hộp thoại thêm (index = -1) hoặc sửa tường. */
    private fun edit(index: Int) {
        val old = walls.getOrNull(index)
        val box = ui.column().apply { setPadding(ui.dp(20), ui.dp(8), ui.dp(20), 0) }
        val name = field(old?.name ?: nextName(), number = false)
        val w = field(old?.let { Fmt.input(it.w) } ?: ""); val h = field(old?.let { Fmt.input(it.h) } ?: "")
        box.addView(labeled("Tên", name))
        box.addView(pair(labeled("Rộng (m)", w), labeled("Cao (m)", h)), ui.lp(8))

        val doors = ArrayList<List<EditText>>()
        val doorBox = ui.column(); box.addView(doorBox)
        fun door(o: Opening?) {
            val f = listOf(o?.w, o?.h, o?.x ?: 0.0, o?.y ?: 0.0).map { field(it?.let(Fmt::input) ?: "") }
            doors += f
            val card = ui.column()
            card.addView(ui.row().apply {
                addView(ui.text("Cửa / cửa sổ", 15, bold = true), ui.weight())
                addView(ui.text("Bỏ ô này", 15, ui.color(R.color.danger), true).apply {
                    minHeight = ui.dp(48); gravity = android.view.Gravity.CENTER_VERTICAL
                    setOnClickListener { doors.remove(f); doorBox.removeView(card) }
                })
            })
            card.addView(pair(labeled("Rộng (m)", f[0]), labeled("Cao (m)", f[1])))
            card.addView(pair(labeled("Cách mép trái (m)", f[2]), labeled("Cách sàn (m)", f[3])), ui.lp(4))
            doorBox.addView(card, ui.lp(12))
        }
        old?.openings?.forEach(::door)
        box.addView(ui.secondary("Trừ thêm cửa / cửa sổ") { door(null) }, ui.lp(12))

        val dialog = AlertDialog.Builder(this).setTitle(if (old == null) "Nhập kích thước tường" else "Sửa tường")
            .setView(ScrollView(this).apply { addView(box) })
            .setPositiveButton("Lưu", null).setNegativeButton("Huỷ", null)
            .apply { if (old != null) setNeutralButton("Xoá tường") { _, _ -> save(walls.filterIndexed { i, _ -> i != index }) } }
            .show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            // Số không bị sửa thì giữ nguyên độ chính xác đã đo, không lấy số làm tròn trong ô.
            fun read(e: EditText, was: Double?, min: Double, max: Double): Double? {
                val v = if (was != null && e.text.toString() == Fmt.input(was)) was else Fmt.parse(e.text.toString())
                e.error = if (v == null || v < min || v > max) "Nhập từ ${Fmt.input(min)} đến ${Fmt.input(max)}" else null
                return v.takeIf { e.error == null }
            }
            val ww = read(w, old?.w, 0.1, 50.0); val hh = read(h, old?.h, 0.1, 20.0)
            val list = doors.map { f ->
                val a = read(f[0], null, 0.05, 50.0); val b = read(f[1], null, 0.05, 20.0)
                val x = read(f[2], null, 0.0, 50.0); val y = read(f[3], null, 0.0, 20.0)
                if (a == null || b == null || x == null || y == null) null else Opening(x, y, a, b)
            }
            if (ww == null || hh == null || list.any { it == null }) return@setOnClickListener
            val wall = Wall(name.text.toString().trim().ifEmpty { nextName() }, ww, hh, list.filterNotNull())
            if (wall.net < 0.01) { w.error = "Cửa đã chiếm hết tường"; return@setOnClickListener }
            save(if (old == null) walls + wall else walls.mapIndexed { i, x -> if (i == index) wall else x })
            dialog.dismiss()
        }
    }

    // ---------------- Đồ dán ----------------

    private fun showChips() {
        chipRow.removeAllViews()
        val m = material
        fun chip(s: String, on: Boolean, click: () -> Unit) {
            val v = ui.button(s, ui.color(if (on) R.color.brand else R.color.card), ui.color(if (on) R.color.on_brand else R.color.ink),
                if (on) null else ui.color(R.color.line), click)
            v.textSize = 14f; v.minHeight = ui.dp(48); v.isSelected = on
            chipRow.addView(v, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { rightMargin = ui.dp(8) })
        }
        for (p in presets) chip(p.name, m != null && m.kind == p.kind && m.w == p.w && m.h == p.h) {
            choose(Material(p.kind, p.w, p.h, spare(p.kind)))
        }
        val custom = m == null || presets.none { m.kind == it.kind && m.w == it.w && m.h == it.h }
        chip("Miếng khác", custom && kind == Kind.TILE) { choose(Material(Kind.TILE, 50.0, 50.0, spare(Kind.TILE))) }
        chip("Cuộn khác", custom && kind == Kind.ROLL) { choose(Material(Kind.ROLL, 60.0, 500.0, spare(Kind.ROLL))) }
    }

    /** Cuộn thì phần thừa mỗi cuộn đã là dự phòng, miếng thì hay cắt hỏng. */
    private fun spare(k: Kind) = if (k == Kind.TILE) 10 else 0

    private fun choose(m: Material) {
        material = m; kind = m.kind; store.material = m
        currentFocus?.clearFocus()
        showChips(); showFields(); showResult()
    }

    private fun showFields() {
        fields.removeAllViews()
        val m = material ?: return
        val roll = m.kind == Kind.ROLL
        val w = field(Fmt.input(m.w)); val h = field(Fmt.input(if (roll) m.h / 100 else m.h))
        val spare = field(m.spare.toString()); val price = field(if (m.price > 0) m.price.toString() else "").apply { hint = "Không bắt buộc" }
        fun changed() {
            val ww = Fmt.parse(w.text.toString())?.takeIf { it in 1.0..500.0 }
            val hh = Fmt.parse(h.text.toString())?.let { if (roll) it * 100 else it }?.takeIf { it in 1.0..10000.0 }
            val s = Fmt.parse(spare.text.toString().ifEmpty { "0" })?.toInt()?.takeIf { it in 0..100 }
            // Giá tiền: "15.000" hay "15,000" đều là mười lăm nghìn.
            val p = price.text.toString().filter { it.isDigit() }.ifEmpty { "0" }.toLongOrNull()?.takeIf { it <= 1_000_000_000 }
            w.error = if (ww == null) "Từ 1 đến 500 cm" else null
            h.error = if (hh == null) (if (roll) "Từ 0,01 đến 100 m" else "Từ 1 đến 10000 cm") else null
            spare.error = if (s == null) "Từ 0 đến 100" else null
            price.error = if (p == null) "Giá quá lớn" else null
            material = if (ww == null || hh == null || s == null || p == null) null else Material(m.kind, ww, hh, s, p)
            material?.let { store.material = it }
            showChips(); showResult()
        }
        val watch = object : TextWatcher {
            override fun afterTextChanged(e: Editable?) = changed()
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        }
        listOf(w, h, spare, price).forEach { it.addTextChangedListener(watch) }
        fields.addView(pair(labeled(if (roll) "Khổ rộng (cm)" else "Rộng (cm)", w), labeled(if (roll) "Dài cuộn (m)" else "Cao (cm)", h)), ui.lp(12))
        fields.addView(pair(labeled("Dự phòng (%)", spare), labeled("Giá một ${m.unit} (₫)", price)), ui.lp(8))
    }

    // ---------------- Kết quả ----------------

    private fun showResult() {
        resultBox.removeAllViews()
        val m = material
        val grey = ui.color(R.color.muted)
        if (walls.isEmpty() || m == null) {
            resultBox.addView(ui.text(if (m == null) "Kích thước đồ dán chưa đúng, xem lại các ô báo đỏ ở trên." else "Thêm một bức tường để xem số lượng cần mua.", 15, grey))
            return
        }
        val r = Calc.result(walls, m)
        resultBox.addView(ui.text("${r.buy} ${m.unit}", 36, ui.color(R.color.brand), true))
        val extra = r.buy - r.base
        resultBox.addView(ui.text((if (extra > 0) "${r.base} ${m.unit} để phủ kín + $extra ${m.unit} dự phòng cắt hỏng" else "Vừa đủ phủ kín, chưa có dự phòng") +
            "\nTổng diện tích dán ${Fmt.num(r.area)} m²", 15, grey), ui.lp(2))
        if (m.price > 0) resultBox.addView(ui.text("Khoảng ${Fmt.money(r.cost)}", 18, bold = true), ui.lp(8))
        if (r.joined) resultBox.addView(ui.text("Tường cao hơn chiều dài cuộn nên phải nối dải.", 15, ui.color(R.color.danger)), ui.lp(8))
        if (m.kind == Kind.TILE && m.w != m.h) {
            val turned = Calc.result(walls, m.copy(w = m.h, h = m.w))
            if (turned.buy < r.buy) resultBox.addView(ui.text("Xoay ngang miếng dán thì chỉ cần ${turned.buy} ${m.unit}.", 15, bold = true), ui.lp(8))
        }
        for (w in walls) {
            resultBox.addView(ui.text(w.name, 14, grey), ui.lp(16))
            resultBox.addView(WallPreview(this, w, m).apply { contentDescription = "Sơ đồ dán ${w.name}" }, ui.lp(4))
        }
        resultBox.addView(ui.text(if (m.kind == Kind.TILE) "Ô vàng là miếng phải cắt, ô xám là cửa." else "Mỗi cột là một dải giấy, cột vàng phải xén bớt.", 13, grey), ui.lp(8))
        resultBox.addView(ui.secondary("Gửi cho cửa hàng") { share(m, r) }, ui.lp(12))
    }

    private fun share(m: Material, r: Calc.Result) {
        val size = if (m.kind == Kind.TILE) "${Fmt.input(m.w)} × ${Fmt.input(m.h)} cm" else "khổ ${Fmt.input(m.w)} cm, dài ${Fmt.input(m.h / 100)} m"
        val s = buildString {
            append("Mình cần ${r.buy} ${m.unit} dán tường, $size.\n")
            for (w in walls) append("• ${w.name}: rộng ${Fmt.m(w.w)}, cao ${Fmt.m(w.h)}, dán ${Fmt.num(w.net)} m²\n")
            append("Tổng diện tích dán: ${Fmt.num(r.area)} m²")
        }
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, s), "Gửi cho cửa hàng"))
    }

    // ---------------- Ô nhập ----------------

    private fun field(value: String, number: Boolean = true) = EditText(this).apply {
        id = View.generateViewId(); isSaveEnabled = false
        if (number) {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            keyListener = DigitsKeyListener.getInstance("0123456789.,")
            setRawInputType(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        } else inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        setSingleLine(); setSelectAllOnFocus(true); textSize = 17f; setTextColor(ui.color(R.color.ink))
        setHintTextColor(ui.color(R.color.muted)); minHeight = ui.dp(48)
        background = ui.round(ui.color(R.color.card), 10, ui.color(R.color.line)); setPadding(ui.dp(12), 0, ui.dp(12), 0)
        setText(value)
    }

    private fun labeled(s: String, e: EditText) = ui.column().apply {
        addView(ui.text(s, 14, ui.color(R.color.muted)).apply { labelFor = e.id })
        addView(e, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = ui.dp(4) })
    }

    private fun pair(a: View, b: View) = ui.row().apply { addView(a, ui.weight()); addView(b, ui.weight(8)) }

    private companion object { const val REQ_WALL = 1; const val REQ_FREE = 2 }
}
