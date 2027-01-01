package com.askai.mam

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.Toast
import java.util.concurrent.Executors

/**
 * "Hỏi Măm" không cần cấp quyền gì: bôi đen chữ ở app bất kỳ → menu "Hỏi Măm",
 * hoặc Chia sẻ ảnh/chữ → "Hỏi Măm". Hiện bảng hỏi của Măm đè lên app đang xem.
 */
class AskActivity : Activity(), PanelView.Callbacks {

    private lateinit var prefs: Prefs
    private lateinit var panel: PanelView
    private val items = mutableListOf<Eaten>()
    private val worker = Executors.newSingleThreadExecutor()
    private var claude: ClaudeClient? = null
    private var session = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashLog.install(this)
        prefs = Prefs(this)
        window.setBackgroundDrawableResource(android.R.color.transparent)
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        window.setDimAmount(0.35f)

        items += readItems(intent)
        if (items.isEmpty()) {
            Toast.makeText(this, tr("Măm không thấy chữ hay hình nào để ăn 😅"), Toast.LENGTH_SHORT).show()
            finish(); return
        }

        val root = FrameLayout(this).apply { setOnClickListener { finish() } }
        panel = PanelView(this, this).apply {
            standalone = true
            persona = Persona.byId(prefs.persona)
            isClickable = true   // chạm trong bảng không đóng
        }
        root.addView(panel, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
        setContentView(root)
        Bars.fit(root, bottomTarget = panel, top = false)
        MamTheme(this).fontify(root)
        showResults()
        // Đang bật "Chỉ gửi chữ": ảnh được chia sẻ vào cũng tự đổi sang chữ.
        if (prefs.textOnly && items.any { it is Eaten.Image }) onTextModeChanged(true)
    }

    private fun readItems(i: Intent): List<Eaten> {
        val out = mutableListOf<Eaten>()
        when (i.action) {
            Intent.ACTION_PROCESS_TEXT -> i.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()?.takeIf { it.isNotBlank() }?.let { out += Eaten.Text(it) }
            Intent.ACTION_SEND -> {
                i.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() }?.let { out += Eaten.Text(it) }
                @Suppress("DEPRECATION")
                (i.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))?.let { u -> load(u)?.let { out += Eaten.Image(it) } }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                @Suppress("DEPRECATION")
                i.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)?.take(5)?.forEach { u -> load(u)?.let { out += Eaten.Image(it) } }
            }
        }
        return out
    }

    private fun load(u: Uri): Bitmap? = runCatching {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, u)) { d, info, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val side = maxOf(info.size.width, info.size.height)
            if (side > 2000) d.setTargetSampleSize((side + 1999) / 2000)
        }
    }.getOrNull()

    private fun showResults() {
        val persona = Persona.byId(prefs.persona)
        panel.textMode = prefs.textOnly
        panel.showItems(items)
        if (!prefs.useApi) {
            val apps = AiApps.installed(this)
            val sel = freeSelection(apps)
            panel.showFreeMode(MyAsks.chips(this, AiApps.templates(items).questions), apps, sel)
            return
        }
        if (persona.asks.isNotEmpty()) {
            panel.showSuggestions(Suggestions("", "", emptyList()), MyAsks.chips(this, emptyList()))
            return
        }
        val client = client() ?: return panel.showError(tr("Chưa có API key Claude. Mở app Măm để nhập key."))
        panel.showChewing(items.size)
        val snapshot = items.toList(); val my = session
        worker.execute {
            val r = runCatching { client.suggest(snapshot) }
            runOnUiThread {
                if (my != session || isFinishing) return@runOnUiThread
                r.onSuccess { panel.showSuggestions(it, MyAsks.chips(this, it.questions)) }.onFailure { panel.showError(friendlyError(it)) }
            }
        }
    }

    private fun freeSelection(apps: List<AiApp>): String {
        val saved = prefs.freeApp
        if (saved == "*" || apps.any { it.pkg == saved }) return saved
        return apps.firstOrNull()?.pkg ?: "*"
    }

    private fun client(): ClaudeClient? {
        val key = prefs.apiKey
        if (key.isBlank()) return null
        return claude ?: ClaudeClient(key).also { claude = it }
    }

    // ------------------------------------------------------------ PanelView.Callbacks

    override fun onAsk(label: String, prompt: String) {
        val question = MyAsks.withContext(this, prompt)
        if (!prefs.useApi) {
            val sel = freeSelection(AiApps.installed(this))
            val ok = runCatching { AiApps.send(this, sel.takeIf { it != "*" }, items.toList(), question) }.getOrDefault(false)
            Toast.makeText(this,
                if (ok) tr("Câu hỏi đã copy sẵn. Nếu ô nhập còn trống: nhấn giữ ô nhập → Dán → Gửi")
                else tr("Không mở được app AI 😕 Câu hỏi đã được copy, bạn tự mở app và dán nhé."), Toast.LENGTH_LONG).show()
            if (ok) finish()
            return
        }
        val client = client() ?: return panel.showError(tr("Chưa có API key Claude."))
        val model = prefs.answerModel
        panel.showAsking(label, ClaudeClient.ANSWER_MODELS[model]?.substringBefore(" (") ?: model)
        val snapshot = items.toList(); val my = session
        worker.execute {
            var last = 0L
            val r = runCatching {
                client.ask(snapshot, question, model) { partial ->
                    val now = System.currentTimeMillis()
                    if (now - last > 60) { last = now; runOnUiThread { if (my == session) panel.showPartialAnswer(partial) } }
                }
            }
            runOnUiThread {
                if (my != session || isFinishing) return@runOnUiThread
                r.onSuccess { panel.showAnswer(it) }.onFailure { panel.showError(friendlyError(it)) }
            }
        }
    }

    override fun onClose() = finish()

    override fun onTextModeChanged(on: Boolean) {
        prefs.textOnly = on
        if (!on) { Ocr.toImages(items); showResults(); return }
        Ocr.prepare(this)
        Ocr.toText(items) { ok, fail ->
            if (isFinishing) return@toText
            showResults()
            if (ok == 0 && fail != null) panel.note(Ocr.message(fail))
        }
    }

    @Deprecated("Vẫn dùng vì manifest tắt enableOnBackInvokedCallback")
    override fun onBackPressed() {
        if (::panel.isInitialized && panel.backOnPreview()) return
        @Suppress("DEPRECATION") super.onBackPressed()
    }

    override fun onCopy(text: String) {
        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(tr("Măm"), text))
        Toast.makeText(this, tr("Đã copy, dán vào khung chat nhé"), Toast.LENGTH_SHORT).show()
    }

    override fun onInputFocusChanged(wantsKeyboard: Boolean) {
        val imm = getSystemService(android.view.inputmethod.InputMethodManager::class.java)
        if (wantsKeyboard) panel.input.post { panel.input.requestFocus(); imm.showSoftInput(panel.input, 0) }
        else imm.hideSoftInputFromWindow(panel.windowToken, 0)
    }

    override fun onPickApp(pkg: String) {
        prefs.freeApp = pkg.ifEmpty { "*" }
        showResults()
    }

    override fun onRetakeAsImage() {}
    override fun onCollectMore() {}

    override fun onRemoveItem(index: Int) {
        if (index !in items.indices) return
        items.removeAt(index); session++; claude?.reset()
        if (items.isEmpty()) finish() else showResults()
    }

    override fun onDestroy() {
        session++
        worker.shutdownNow()
        super.onDestroy()
    }

}
