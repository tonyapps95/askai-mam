package com.askai.gridchecker

import android.Manifest
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.util.Log
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.AspectRatio
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import org.json.JSONArray

/**
 * Đo cho máy không có ARCore. Biết độ cao của máy và góc nghiêng thì tính được điểm đang ngắm trên sàn,
 * từ đó dựng tường bằng [WallFlow] như bản ARCore. Người đo phải đứng yên một chỗ và xoay người.
 */
class SensorActivity : ComponentActivity(), SensorEventListener {
    private lateinit var hud: Hud
    private lateinit var preview: PreviewView
    private lateinit var store: Store
    private lateinit var material: Material
    private val sensors by lazy { getSystemService(SENSOR_SERVICE) as SensorManager }
    private val sensor by lazy {
        // Ưu tiên loại không dùng la bàn: trong nhà nhiều sắt thép, la bàn hay nhảy.
        listOf(Sensor.TYPE_GAME_ROTATION_VECTOR, Sensor.TYPE_ROTATION_VECTOR, Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR)
            .firstNotNullOfOrNull { sensors.getDefaultSensor(it) }
    }

    private enum class Mode { SCAN, WALL, CALIBRATE }
    private var mode = Mode.SCAN
    private val flow = WallFlow()
    private val kept = ArrayList<Pair<WallFrame, Wall>>()
    /** Tư thế máy lúc chấm hai đầu vật mẫu khi chỉnh chuẩn. */
    private val marks = ArrayList<FloatArray>()
    /** Khác null = vừa bấm chấm điểm, đang lấy trung bình trong lúc giữ yên máy. */
    private var steady: Steady? = null
    private var smooth: FloatArray? = null
    private var pose: TurnPose? = null
    /** Góc nhìn camera: tiêu cự (mm) và cỡ cảm biến; giá trị đầu là cỡ phổ biến, dùng tạm tới khi đọc được của máy. */
    private var lens = floatArrayOf(4.3f, 5.6f, 4.2f)
    private var asking = false
    private var started = false

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        store = Store(this); material = store.material
        preview = PreviewView(this).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
        hud = Hud(this, preview, ::left, ::main, ::right)
        hud.show(Panel("Đang mở camera…", "", null, null, "Đóng"))
        if (sensor == null) return stop("Máy thiếu cảm biến", "Điện thoại không có cảm biến xoay nên không đo bằng camera được. ")
        if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) begin()
        else if (state == null) requestPermissions(arrayOf(Manifest.permission.CAMERA), 1)
    }

    @Deprecated("Deprecated in Java")
    override fun onRequestPermissionsResult(code: Int, p: Array<String>, r: IntArray) {
        @Suppress("DEPRECATION") super.onRequestPermissionsResult(code, p, r)
        if (r.firstOrNull() == PackageManager.PERMISSION_GRANTED) begin()
        else stop("Cần quyền camera", "Không có camera thì app không đo được. Anh/chị có thể bật quyền trong Cài đặt, rồi quét lại.", true)
    }

    override fun onResume() {
        super.onResume()
        sensor?.let { sensors.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
    }

    override fun onPause() { super.onPause(); sensors.unregisterListener(this) }

    private fun begin() {
        if (started) return
        started = true
        openCamera()
        if (!store.calibrated) mode = Mode.CALIBRATE
        if (store.eyeHeight <= 0f) askHeight()
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun openCamera() {
        val wait = ProcessCameraProvider.getInstance(this)
        wait.addListener({
            if (isDestroyed) return@addListener
            try {
                val p = wait.get()
                val view = Preview.Builder().setResolutionSelector(ResolutionSelector.Builder().setAspectRatioStrategy(
                    AspectRatioStrategy(AspectRatio.RATIO_4_3, AspectRatioStrategy.FALLBACK_RULE_AUTO)).build()).build()
                view.surfaceProvider = preview.surfaceProvider
                p.unbindAll()
                val cam = p.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, view)
                val info = Camera2CameraInfo.from(cam.cameraInfo)
                val f = info.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull()
                val s = info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
                if (f != null && s != null && f > 0 && s.width > 0 && s.height > 0) lens = floatArrayOf(f, s.width, s.height)
            } catch (e: Exception) {
                Log.w("GridChecker", "camera", e)
                stop("Không mở được camera", "Đóng app khác đang dùng camera rồi thử lại.")
            }
        }, ContextCompat.getMainExecutor(this))
    }

    // ---------------- Cảm biến ----------------

    override fun onAccuracyChanged(s: Sensor?, a: Int) {}

    override fun onSensorChanged(e: SensorEvent) {
        val r = FloatArray(9)
        SensorManager.getRotationMatrixFromVector(r, e.values)
        // Làm mượt rung tay, trễ chừng 50 ms.
        smooth = smooth?.let { old -> FloatArray(9) { old[it] + (r[it] - old[it]) * 0.35f } } ?: r
        pose = TurnPose.from(smooth!!, store.tilt)
        steady?.add(r, e.timestamp)?.let { s ->
            steady = null
            if (s.steady) mark(s.rotation)
            else Toast.makeText(this, "Máy hơi rung, giữ chắc hai tay rồi chấm lại nhé", Toast.LENGTH_SHORT).show()
        }
        if (started && !asking && !isFinishing) draw()
    }

    private fun floorY() = -(store.eyeHeight.takeIf { it > 0 } ?: 1.5f)

    private fun floorAt(r: FloatArray) = TurnPose.from(r, store.tilt).ray.floor(floorY())

    private fun draw() {
        val o = hud.overlay
        val w = o.width.toFloat(); val h = o.height.toFloat()
        val p = pose ?: return
        if (w == 0f || h == 0f) return
        val f = TurnPose.focalPx(lens[0], lens[1], lens[2], w, h)
        val b = SceneBuilder(Projector(p.viewProjection(2 * f / w, 2 * f / h), w, h), w, h)
        val y = floorY()
        when (mode) {
            Mode.SCAN -> {
                b.keep = { c -> kept.none { (fr, _) -> fr.hides(c, p.eye) } }
                val r = 3.5f
                b.surface(Surface("Sàn", false, V3(0f, y, 0f), V3(1f, 0f, 0f), V3(0f, 0f, -1f), listOf(-r to -r, r to -r, r to r, -r to r)),
                    CellSize.of(material), kept.isEmpty(), summary = false) { 1f }
                for ((fr, wall) in kept) b.wall(fr, wall, material, true)
                o.scene = b.build(false)
                hud.show(Panel(if (kept.isEmpty()) "Đứng yên một chỗ, máy ngang mắt" else "Đã có ${kept.size} bức tường",
                    "Xoay người để ngắm, đừng bước đi. Ô cam lệch sàn thì bấm Chỉnh lại.",
                    "Chỉnh lại", "Kẻ tường" to true, if (kept.isEmpty()) "Đóng" else "Xong"))
            }
            Mode.WALL -> {
                val t = flow.target(p.ray, y)
                for ((fr, wall) in kept) b.wall(fr, wall, material, false)
                b.flow(flow, p.ray, t, material)
                o.scene = b.build(t != null)
                val far = t != null && flow.step <= Step.CORNER_B && V3(t.x, 0f, t.z).len > 5f
                val panel = wallPanel(flow, t != null, material)
                present(if (far) panel.copy(hint = "Điểm này xa hơn 5 m nên dễ sai. Đứng gần tường hơn rồi kẻ lại thì chuẩn hơn.")
                else if (flow.step == Step.CORNER_B) panel.copy(hint = "Đứng yên, xoay người sang phải, ngắm chỗ tường chạm sàn ở đầu kia.") else panel)
            }
            Mode.CALIBRATE -> {
                val t = p.ray.floor(y)
                val first = marks.firstOrNull()?.let(::floorAt)
                if (first != null) { b.dot(first); if (t != null) b.line(first, t, true, Fmt.both((t - first).len.toDouble())) }
                o.scene = b.build(t != null)
                present(Panel("Chỉnh chuẩn cho máy của anh/chị",
                    if (first == null) "Chọn một vật nằm trên sàn, gần chân tường, đã biết độ dài (vd dãy 3 viên gạch). Ngắm một đầu rồi chấm."
                    else "Giờ ngắm đầu bên kia rồi chấm.",
                    if (first == null) "Bỏ qua" else UNDO, (if (first == null) "Chấm đầu này" else "Chấm đầu kia") to (t != null), null))
            }
        }
    }

    /** Trong lúc lấy mẫu thì khoá nút và nhắc giữ yên. */
    private fun present(p: Panel) = hud.show(if (steady == null) p else p.copy(title = "Giữ yên máy…", main = p.main?.copy(second = false)))

    // ---------------- Nút ----------------

    private fun left() {
        steady = null
        when (mode) {
            Mode.SCAN -> { marks.clear(); mode = Mode.CALIBRATE }
            Mode.WALL -> if (flow.step == Step.CORNER_A) mode = Mode.SCAN else flow.undo()
            Mode.CALIBRATE -> if (marks.removeLastOrNull() == null) mode = Mode.SCAN
        }
    }

    private fun main() {
        if (mode == Mode.SCAN) { flow.reset(); flow.step = Step.CORNER_A; mode = Mode.WALL }
        else if (mode == Mode.WALL && flow.step == Step.DONE) flow.step = Step.OPEN_A
        else steady = Steady()   // chấm điểm: đợi lấy trung bình xong mới ghi, xem mark()
    }

    /** Ghi điểm đang ngắm theo tư thế trung bình [r]. */
    private fun mark(r: FloatArray) {
        val p = TurnPose.from(r, store.tilt)
        if (mode == Mode.CALIBRATE) {
            if (floorAt(r) == null) return
            marks += r
            if (marks.size == 2) askLength()
        } else if (mode == Mode.WALL) when (flow.step) {
            Step.CORNER_A -> flow.target(p.ray, floorY())?.let { flow.a = it; flow.step = Step.CORNER_B }
            Step.CORNER_B -> flow.target(p.ray, floorY())?.let { flow.b = it; flow.step = Step.HEIGHT }
            else -> flow.mark(p.ray)
        }
    }

    private fun right() {
        if (mode != Mode.WALL) return finish()
        val f = flow.frame ?: return
        if (flow.step != Step.DONE) return
        kept += f to Wall("Tường ${kept.size + 1}", f.width.toDouble(), flow.height.toDouble(), flow.openings.toList())
        mode = Mode.SCAN
        setResult(RESULT_OK, Intent().putExtra(MeasureActivity.WALLS, JSONArray().also { a -> kept.forEach { a.put(it.second.toJson()) } }.toString()))
        Toast.makeText(this, "Đã lưu tường, kẻ tiếp bức khác hoặc bấm Xong", Toast.LENGTH_SHORT).show()
    }

    // ---------------- Hộp thoại ----------------

    private fun askHeight() = ask("Anh/chị cao bao nhiêu?",
        "App dùng chiều cao để biết máy cách sàn bao xa. Khi đo, cầm máy ngang mắt.", "Chiều cao (cm)", "165", 100.0, 220.0, cancel = false) {
        store.eyeHeight = (it / 100 - EYE_BELOW_TOP).toFloat(); store.bodyEye = store.eyeHeight
    }

    private fun askLength() = ask("Độ dài thật là bao nhiêu?",
        "Nhập độ dài giữa hai đầu vừa chấm. Ví dụ 3 viên gạch 60 cm là 180.", "Độ dài thật (cm)", "", 20.0, 1000.0, cancel = true) {
        val c = Calibration.solve(marks[0], marks[1], (it / 100).toFloat(), store.bodyEye)
        if (c == null) Toast.makeText(this, "Số này lệch quá nhiều, thử chấm lại hai đầu nhé", Toast.LENGTH_LONG).show()
        else {
            store.eyeHeight = c.eye; store.tilt = c.tilt; store.calibrated = true
            Toast.makeText(this, if (kept.isEmpty()) "Đã chỉnh chuẩn, giờ kẻ tường thôi" else "Đã chỉnh chuẩn. Tường kẻ trước đó giữ số cũ, nên kẻ lại.", Toast.LENGTH_LONG).show()
        }
    }

    private fun ask(title: String, msg: String, label: String, value: String, min: Double, max: Double, cancel: Boolean, ok: (Double) -> Unit) {
        asking = true
        val m = (20 * resources.displayMetrics.density).toInt()
        val e = EditText(this).apply {
            hint = label; contentDescription = label; setText(value); setSelectAllOnFocus(true)
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            keyListener = android.text.method.DigitsKeyListener.getInstance("0123456789.,")
        }
        val d = AlertDialog.Builder(this).setTitle(title).setMessage(msg)
            .setView(FrameLayout(this).apply { setPadding(m, 0, m, 0); addView(e) })
            .setPositiveButton("Xong", null).setCancelable(cancel)
            .apply { if (cancel) setNegativeButton("Huỷ", null) }
            .setOnDismissListener { asking = false; if (marks.size == 2) { marks.clear(); mode = if (store.calibrated) Mode.SCAN else Mode.CALIBRATE } }.show()
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val v = Fmt.parse(e.text.toString())
            if (v == null || v < min || v > max) e.error = "Nhập từ ${Fmt.input(min)} đến ${Fmt.input(max)}" else { ok(v); d.dismiss() }
        }
    }

    private fun stop(t: String, msg: String, settings: Boolean = false) {
        if (isFinishing) return
        asking = true
        AlertDialog.Builder(this).setTitle(t).setMessage(msg).setCancelable(false)
            .setPositiveButton("Đóng") { _, _ -> finish() }
            .apply {
                if (settings) setNeutralButton("Mở Cài đặt") { _, _ ->
                    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))); finish()
                }
            }.show()
    }

    private companion object {
        /** Mắt thấp hơn đỉnh đầu chừng 12 cm. */
        const val EYE_BELOW_TOP = 0.12
    }
}
