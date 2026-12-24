package com.askai.mam

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Bundle
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.Executors
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min

/**
 * Đổi hình Măm từ một tấm ảnh, 2 bước:
 * 1. Măm tự tìm thú cưng trong ảnh và đặt khung tròn vào đầu nó (kéo/chụm để chỉnh lại).
 * 2. Tách nền thành sticker, đặt vị trí miệng để con vật há miệng khi ăn.
 */
class AvatarActivity : Activity() {

    private lateinit var t: MamTheme
    private lateinit var prefs: Prefs
    private val worker = Executors.newSingleThreadExecutor()
    private var ai: PetCutout? = null
    private var head: PetCutout.Head? = null
    private var cutoutOn = true

    private lateinit var root: FrameLayout
    private lateinit var cropper: CropView
    private lateinit var hint: TextView
    private lateinit var busy: LinearLayout
    private lateinit var busyText: TextView
    private lateinit var cutChip: TextView
    /** Ngăn ảnh để lưu: "Hình của Măm" hay ảnh của nhân vật tự tạo. */
    private val slot: PhotoSlot get() = if (intent.getBooleanExtra(EXTRA_STUDIO, false)) StudioPhoto else Avatar

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        t = MamTheme(this); prefs = Prefs(this)
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK
        val uri = intent.data ?: run { finish(); return }

        root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        setContentView(root)
        Bars.fit(root)
        root.viewTreeObserver.addOnGlobalLayoutListener { t.fontify(root) }
        showCropStep()
        setBusy(tr("Măm đang tìm bé cưng trong ảnh…"))

        worker.execute {
            val bmp = runCatching {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, uri)) { dec, info, _ ->
                    dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    // Ảnh điện thoại có thể rất lớn: thu nhỏ về cạnh dài ~2048px cho nhẹ.
                    val longSide = max(info.size.width, info.size.height)
                    if (longSide > 2048) dec.setTargetSampleSize((longSide + 2047) / 2048)
                }
            }.getOrElse {
                runOnUiThread { Toast.makeText(this, tr("Không mở được ảnh này, chọn ảnh khác nhé"), Toast.LENGTH_LONG).show(); finish() }
                return@execute
            }
            runOnUiThread { cropper.setImage(bmp) }
            val found = runCatching { model().findHead(bmp) }
                .onFailure { android.util.Log.w("Mam", "findHead", it) }.getOrNull()
            runOnUiThread {
                setBusy(null)
                head = found
                if (found != null) {
                    cropper.focus(found.cx, found.cy, found.size)
                    hint.text = trf("Măm đã tìm thấy {0} 🎯\nKéo/chụm 2 ngón nếu muốn chỉnh lại", PetCutout.className(found.cls))
                } else {
                    cutoutOn = false; refreshChip()
                    hint.text = tr("Măm chưa nhận ra thú cưng nào 🤔\nKéo/chụm 2 ngón để đặt đầu bé vào vòng tròn")
                }
            }
        }
    }

    override fun onDestroy() {
        worker.execute { ai?.close(); ai = null }
        worker.shutdown()
        super.onDestroy()
    }

    private fun model(): PetCutout = ai ?: PetCutout(this).also { ai = it }

    // ------------------------------------------------------------ bước 1: căn khung

    private fun showCropStep() {
        root.removeAllViews()
        if (!::cropper.isInitialized) cropper = CropView(this)
        (cropper.parent as? ViewGroup)?.removeView(cropper)
        root.addView(cropper, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        hint = TextView(this).apply {
            text = tr("Kéo để dời ảnh · chụm 2 ngón để phóng to")
            setTextColor(Color.WHITE); textSize = 15f; gravity = Gravity.CENTER
            setPadding(t.dp(24), t.dp(36), t.dp(24), 0)
        }
        root.addView(hint, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP))

        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            setPadding(t.dp(20), 0, t.dp(20), t.dp(36))
        }
        cutChip = TextView(this).apply {
            textSize = 14f; gravity = Gravity.CENTER; setPadding(t.dp(16), 0, t.dp(16), 0)
            setOnClickListener { cutoutOn = !cutoutOn; refreshChip() }
        }
        refreshChip()
        bottom.addView(cutChip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, t.dp(40)).apply { bottomMargin = t.dp(16) })
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        bar.addView(button(tr("Huỷ"), filled = false) { finish() }, LinearLayout.LayoutParams(0, t.dp(50), 1f).apply { rightMargin = t.dp(12) })
        bar.addView(button(tr("Tiếp"), filled = true) { next() }, LinearLayout.LayoutParams(0, t.dp(50), 1.6f))
        bottom.addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(bottom, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))

        addBusyOverlay()
    }

    private fun refreshChip() {
        cutChip.text = if (cutoutOn) tr("✂  Tách nền + há miệng: BẬT") else tr("✂  Tách nền + há miệng: TẮT")
        cutChip.setTextColor(if (cutoutOn) Color.WHITE else Color.parseColor("#CCFFFFFF"))
        cutChip.background = t.pressable(if (cutoutOn) t.coralDeep else Color.parseColor("#33FFFFFF"), 20)
    }

    private fun next() {
        if (busy.visibility == View.VISIBLE) return
        val crop = cropper.crop() ?: return
        if (!cutoutOn) { saveCircle(crop); return }
        setBusy(tr("Măm đang tách nền…"))
        worker.execute {
            val cut = runCatching { model().cutout(crop, head?.cls) }
                .onFailure { android.util.Log.w("Mam", "cutout", it) }.getOrNull()
            val sticker = cut?.let { PetCutout.sticker(it, Avatar.SIZE) }
            val mouth = sticker?.let { PetCutout.guessMouth(it) }
            runOnUiThread {
                setBusy(null)
                if (sticker == null || mouth == null) {
                    Toast.makeText(this, tr("Măm chưa tách được nền ảnh này, dùng ảnh tròn nhé"), Toast.LENGTH_LONG).show()
                    saveCircle(crop)
                } else showMouthStep(sticker, mouth.x, mouth.y)
            }
        }
    }

    private fun saveCircle(crop: Bitmap) {
        slot.save(this, crop)
        if (prefs.avatarStyle == Prefs.STYLE_JAW) prefs.avatarStyle = Prefs.STYLE_WHOLE
        Toast.makeText(this, tr("Măm đã đổi hình ✓"), Toast.LENGTH_SHORT).show()
        setResult(RESULT_OK); finish()
    }

    // ------------------------------------------------------------ bước 2: đặt miệng

    private fun showMouthStep(sticker: Bitmap, mx: Float, my: Float) {
        root.removeAllViews()
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(t.bg)
            setPadding(t.dp(20), t.dp(36), t.dp(20), t.dp(36))
        }
        col.addView(TextView(this).apply {
            text = tr("Đặt miệng cho bé"); textSize = 22f; setTextColor(t.ink); setTypeface(typeface, Typeface.BOLD); gravity = Gravity.CENTER
        })
        col.addView(TextView(this).apply {
            text = tr("Kéo vạch cam vào đúng khe miệng. Thả tay ra để xem bé há miệng ăn.")
            textSize = 14.5f; setTextColor(t.muted); gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = t.dp(6) })

        val editor = MouthEditView(this, sticker, mx, my, 0.16f)
        col.addView(editor, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply { topMargin = t.dp(12) })

        col.addView(TextView(this).apply { text = tr("Độ rộng miệng"); textSize = 14f; setTextColor(t.ink); setTypeface(typeface, Typeface.BOLD) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = t.dp(12) })
        col.addView(SeekBar(this).apply {
            max = 100; progress = ((0.16f - 0.10f) / 0.20f * 100).toInt()
            progressTintList = android.content.res.ColorStateList.valueOf(t.coral)
            thumbTintList = android.content.res.ColorStateList.valueOf(t.coral)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar, p: Int, fromUser: Boolean) { if (fromUser) editor.setWidth(0.10f + 0.20f * p / 100f) }
                override fun onStartTrackingTouch(sb: SeekBar) { editor.editing = true }
                override fun onStopTrackingTouch(sb: SeekBar) { editor.editing = false }
            })
        })

        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        bar.addView(button(tr("Quay lại"), filled = false, dark = false) { showCropStep(); hint.text = tr("Kéo/chụm 2 ngón để chỉnh lại khung") },
            LinearLayout.LayoutParams(0, t.dp(50), 1f).apply { rightMargin = t.dp(12) })
        bar.addView(button("Xong", filled = true) {
            slot.saveRig(this, sticker, editor.mx, editor.my, editor.mw)
            prefs.avatarStyle = Prefs.STYLE_JAW
            Toast.makeText(this, tr("Măm đã đổi hình ✓"), Toast.LENGTH_SHORT).show()
            setResult(RESULT_OK); finish()
        }, LinearLayout.LayoutParams(0, t.dp(50), 1.6f))
        col.addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = t.dp(16) })
        root.addView(col, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        window.statusBarColor = t.bg; window.navigationBarColor = t.bg
    }

    // ------------------------------------------------------------ tiện ích

    private fun addBusyOverlay() {
        busyText = TextView(this).apply { setTextColor(Color.WHITE); textSize = 15f; gravity = Gravity.CENTER }
        busy = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            setBackgroundColor(0x99000000.toInt()); isClickable = true; visibility = View.GONE
            addView(ProgressBar(this@AvatarActivity).apply {
                indeterminateTintList = android.content.res.ColorStateList.valueOf(t.coral)
            })
            addView(busyText, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = t.dp(12) })
        }
        root.addView(busy, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    private fun setBusy(msg: String?) {
        if (!::busy.isInitialized) return
        busy.visibility = if (msg == null) View.GONE else View.VISIBLE
        if (msg != null) busyText.text = msg
    }

    private fun button(label: String, filled: Boolean, dark: Boolean = true, onClick: () -> Unit) = TextView(this).apply {
        text = label; textSize = 16f; gravity = Gravity.CENTER
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(if (filled || dark) Color.WHITE else t.coral)
        background = when {
            filled -> t.pressable(t.coral, 25)
            dark -> t.pressable(Color.parseColor("#33FFFFFF"), 25)
            else -> t.pressable(t.card, 25, t.coral)
        }
        setOnClickListener { onClick() }
    }

    /** Xem trước sticker: kéo để đặt miệng; thả tay thì bé há miệng liên tục để xem thử. */
    @SuppressLint("ViewConstructor")
    private class MouthEditView(context: Context, val sticker: Bitmap, var mx: Float, var my: Float, var mw: Float) : View(context) {
        private val d = resources.displayMetrics.density
        private var rig = PetRig(sticker, mx, my, mw)
        var editing = false
            set(v) { field = v; if (!v) rig = PetRig(sticker, mx, my, mw); invalidate() }
        private val start = SystemClock.uptimeMillis()
        private val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x14000000 }
        private val guide = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FF7A59"); style = Paint.Style.STROKE; strokeWidth = 4 * d; strokeCap = Paint.Cap.ROUND
        }
        private val guideDash = Paint(guide).apply { strokeWidth = 2 * d; pathEffect = DashPathEffect(floatArrayOf(8 * d, 6 * d), 0f) }
        private val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG)
        private val path = Path()
        private var grabDx = 0f; private var grabDy = 0f

        fun setWidth(w: Float) { mw = w; invalidate() }

        private fun box(): RectF {
            val s = min(width, height) * 0.92f
            return RectF((width - s) / 2, (height - s) / 2, (width + s) / 2, (height + s) / 2)
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(e: MotionEvent): Boolean {
            val b = box()
            val fx = (e.x - b.left) / b.width(); val fy = (e.y - b.top) / b.height()
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { grabDx = mx - fx; grabDy = my - fy; editing = true; parent.requestDisallowInterceptTouchEvent(true) }
                MotionEvent.ACTION_MOVE -> {
                    mx = (fx + grabDx).coerceIn(0.15f, 0.85f); my = (fy + grabDy).coerceIn(0.3f, 0.9f); invalidate()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> editing = false
            }
            return true
        }

        override fun onDraw(canvas: Canvas) {
            val b = box()
            canvas.drawRoundRect(b, 24 * d, 24 * d, bg)
            if (editing) {
                canvas.drawBitmap(sticker, null, b, bmpPaint)
                // Đường môi và vùng cằm sẽ hạ xuống
                val s = b.width(); val cx = b.left + mx * s; val cy = b.top + my * s; val rx = mw * s; val ry = rx * 0.84f; val arch = ry * 0.1f
                path.reset()
                for (k in 0..24) { val x = cx - rx + 2 * rx * k / 24; val u = (x - cx) / rx; val y = cy - arch * (1 - u * u); if (k == 0) path.moveTo(x, y) else path.lineTo(x, y) }
                canvas.drawPath(path, guide)
                canvas.drawArc(RectF(cx - rx, cy - ry, cx + rx, cy + ry), 0f, 180f, false, guideDash)
            } else {
                // Há – ngậm liên tục, nghỉ một nhịp giữa các lần.
                val tt = ((SystemClock.uptimeMillis() - start) % 1600) / 1600f
                val open = if (tt < 0.7f) (0.5f - 0.5f * cos(tt / 0.7f * 2 * Math.PI).toFloat()) else 0f
                canvas.save(); canvas.translate(b.left, b.top)
                rig.draw(canvas, b.width(), open)
                canvas.restore()
                postInvalidateOnAnimation()
            }
        }
    }

    /** Ảnh có thể dời/phóng to, phủ lớp tối với một lỗ tròn ở giữa. */
    @SuppressLint("ViewConstructor")
    private class CropView(context: Context) : View(context) {
        private val d = resources.displayMetrics.density
        private var bmp: Bitmap? = null
        private val m = Matrix()
        private var scale = 1f; private var minScale = 1f
        private var tx = 0f; private var ty = 0f
        private val circle = RectF()
        private var pendingFocus: FloatArray? = null
        private val dim = Paint().apply { color = 0xB3000000.toInt() }
        private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FF7A59"); style = Paint.Style.STROKE; strokeWidth = 3 * d
        }
        private val imgPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        private val hole = Path()
        private var lastX = 0f; private var lastY = 0f; private var pointer = -1

        private val scaler = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(det: ScaleGestureDetector): Boolean {
                val ns = (scale * det.scaleFactor).coerceIn(minScale, minScale * 12f)
                val f = ns / scale
                // Phóng to quanh tâm 2 ngón tay.
                tx = det.focusX - (det.focusX - tx) * f
                ty = det.focusY - (det.focusY - ty) * f
                scale = ns; clamp(); invalidate(); return true
            }
        })

        fun setImage(b: Bitmap) { bmp = b; fit(); invalidate() }

        /** Đặt khung tròn đúng vào vùng (cx, cy, size) của ảnh gốc. */
        fun focus(cx: Float, cy: Float, size: Float) {
            if (circle.isEmpty || bmp == null) { pendingFocus = floatArrayOf(cx, cy, size); return }
            scale = max(minScale, circle.width() / size)
            tx = circle.centerX() - cx * scale; ty = circle.centerY() - cy * scale
            clamp(); invalidate()
        }

        override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
            val r = min(w, h) * 0.42f
            circle.set(w / 2f - r, h / 2f - r, w / 2f + r, h / 2f + r)
            hole.reset(); hole.addRect(0f, 0f, w.toFloat(), h.toFloat(), Path.Direction.CW)
            hole.addCircle(w / 2f, h / 2f, r, Path.Direction.CCW)
            fit()
            pendingFocus?.let { pendingFocus = null; focus(it[0], it[1], it[2]) }
        }

        /** Ảnh vừa phủ kín vòng tròn, căn giữa. */
        private fun fit() {
            val b = bmp ?: return
            if (circle.isEmpty) return
            minScale = max(circle.width() / b.width, circle.height() / b.height)
            scale = minScale
            tx = circle.centerX() - b.width * scale / 2
            ty = circle.centerY() - b.height * scale / 2
        }

        /** Không để lộ khoảng trống trong vòng tròn. */
        private fun clamp() {
            val b = bmp ?: return
            tx = tx.coerceIn(circle.right - b.width * scale, circle.left)
            ty = ty.coerceIn(circle.bottom - b.height * scale, circle.top)
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(e: MotionEvent): Boolean {
            scaler.onTouchEvent(e)
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { pointer = e.getPointerId(0); lastX = e.x; lastY = e.y }
                MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_POINTER_DOWN -> {
                    // Đổi ngón đang dẫn để ảnh không bị giật.
                    val keep = if (e.actionMasked == MotionEvent.ACTION_POINTER_UP && e.actionIndex == 0) 1 else 0
                    if (keep < e.pointerCount) { pointer = e.getPointerId(keep); lastX = e.getX(keep); lastY = e.getY(keep) }
                }
                MotionEvent.ACTION_MOVE -> {
                    val i = e.findPointerIndex(pointer)
                    if (i >= 0 && !scaler.isInProgress) {
                        tx += e.getX(i) - lastX; ty += e.getY(i) - lastY
                        clamp(); invalidate()
                    }
                    if (i >= 0) { lastX = e.getX(i); lastY = e.getY(i) }
                }
            }
            return true
        }

        override fun onDraw(canvas: Canvas) {
            val b = bmp ?: return
            m.setScale(scale, scale); m.postTranslate(tx, ty)
            canvas.drawBitmap(b, m, imgPaint)
            canvas.drawPath(hole, dim)
            canvas.drawOval(circle, ringPaint)
        }

        /** Cắt phần ảnh trong vòng tròn thành ảnh vuông 512px. */
        fun crop(): Bitmap? {
            val b = bmp ?: return null
            val out = Bitmap.createBitmap(Avatar.SIZE, Avatar.SIZE, Bitmap.Config.ARGB_8888)
            val k = Avatar.SIZE / circle.width()
            val mm = Matrix().apply {
                setScale(scale, scale); postTranslate(tx - circle.left, ty - circle.top); postScale(k, k)
            }
            Canvas(out).drawBitmap(b, mm, imgPaint)
            return out
        }
    }
}

const val EXTRA_STUDIO = "studio"
