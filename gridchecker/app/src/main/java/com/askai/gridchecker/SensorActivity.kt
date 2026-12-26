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
    private val free by lazy { intent.getBooleanExtra(MeasureActivity.FREE, false) }

    private enum class Mode { SCAN, WALL, POINTS, CALIBRATE }
    private var mode = Mode.SCAN
    private val flow = WallFlow()
    private val kept = ArrayList<Pair<WallFrame, Wall>>()
    /** Các điểm chấm trên sàn (đo tự do hoặc chỉnh chuẩn). */
    private val marks = ArrayList<V3>()
    private var smooth: FloatArray? = null
    private var pose: TurnPose? = null
    /** Góc nhìn camera: tiêu cự (mm) và cỡ cảm biến; giá trị đầu là cỡ phổ biến, dùng tạm tới khi đọc được của máy. */
    private var lens = floatArrayOf(4.3f, 5.6f, 4.2f)
    private var asking = false
    private var started = false

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        store = Store(this); material = store.material
        if (free) mode = Mode.POINTS
        preview = PreviewView(this).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
        hud = Hud(this, preview, ::left, ::main, ::right)
        hud.show(Panel("Đang mở camera…", "", null, null, "Đóng"))
        if (sensor == null) return stop("Máy thiếu cảm biến", "Điện thoại không có cảm biến xoay nên không đo bằng camera được. Anh/chị vẫn nhập kích thước bằng tay được.")
        if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) begin()
        else if (state == null) requestPermissions(arrayOf(Manifest.permission.CAMERA), 1)
    }

    @Deprecated("Deprecated in Java")
    override fun onRequestPermissionsResult(code: Int, p: Array<String>, r: IntArray) {
        @Suppress("DEPRECATION") super.onRequestPermissionsResult(code, p, r)
        if (r.firstOrNull() == PackageManager.PERMISSION_GRANTED) begin()
        else stop("Cần quyền camera", "Không có camera thì app không đo được. Anh/chị có thể bật quyền trong Cài đặt, hoặc nhập kích thước bằng tay.", true)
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
        pose = TurnPose.from(smooth!!)
        if (started && !asking && !isFinishing) draw()
    }

    private fun floorY() = -(store.eyeHeight.takeIf { it > 0 } ?: 1.5f)

    private fun aimFloor() = pose?.ray?.floor(floorY())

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
                val panel = wallPanel(flow, t != null, material)
                hud.show(if (flow.step == Step.CORNER_B) panel.copy(hint = "Đứng yên, xoay người sang phải, ngắm chỗ tường chạm sàn ở đầu kia.") else panel)
            }
            Mode.POINTS, Mode.CALIBRATE -> {
                val t = aimFloor()
                for (i in 0 until marks.size - 1 step 2) b.line(marks[i], marks[i + 1], false, Fmt.both((marks[i + 1] - marks[i]).len.toDouble()))
                val open = marks.size % 2 == 1
                if (open && t != null) b.line(marks.last(), t, true, Fmt.both((t - marks.last()).len.toDouble()))
                marks.forEach(b::dot)
                o.scene = b.build(t != null)
                val button = (if (open) "Chấm điểm cuối" else "Chấm điểm đầu") to (t != null)
                hud.show(if (mode == Mode.CALIBRATE) Panel("Chỉnh chuẩn", "Chấm hai đầu một vật nằm trên sàn mà anh/chị biết độ dài, càng dài càng tốt: dãy 3 viên gạch, tờ A4 (29,7 cm).",
                    if (open) UNDO else BACK, button, null)
                else Panel(t?.let { "Cách chỗ đứng ${Fmt.both(V3(it.x, 0f, it.z).len.toDouble())}" } ?: "Chĩa máy xuống sàn",
                    "Máy này đo được khoảng cách giữa hai điểm trên sàn. Đứng yên, máy ngang mắt.", if (marks.isEmpty()) null else UNDO, button, "Đóng"))
            }
        }
    }

    // ---------------- Nút ----------------

    private fun left() {
        when (mode) {
            Mode.SCAN -> { marks.clear(); mode = Mode.CALIBRATE }
            Mode.WALL -> if (flow.step == Step.CORNER_A) mode = Mode.SCAN else flow.undo()
            Mode.POINTS -> marks.removeLastOrNull()
            Mode.CALIBRATE -> if (marks.removeLastOrNull() == null) mode = Mode.SCAN
        }
    }

    private fun main() {
        val p = pose ?: return
        when (mode) {
            Mode.SCAN -> { flow.reset(); flow.step = Step.CORNER_A; mode = Mode.WALL }
            Mode.WALL -> {
                val t = flow.target(p.ray, floorY())
                when (flow.step) {
                    Step.CORNER_A -> if (t != null) { flow.a = t; flow.step = Step.CORNER_B }
                    Step.CORNER_B -> if (t != null) { flow.b = t; flow.step = Step.HEIGHT }
                    Step.DONE -> flow.step = Step.OPEN_A
                    else -> flow.mark(p.ray)
                }
            }
            Mode.POINTS, Mode.CALIBRATE -> {
                marks += aimFloor() ?: return
                if (mode == Mode.CALIBRATE && marks.size == 2) askLength((marks[1] - marks[0]).len)
            }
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
        store.eyeHeight = (it / 100 - EYE_BELOW_TOP).toFloat()
    }

    private fun askLength(measured: Float) = ask("Độ dài thật là bao nhiêu?",
        "App đang đo được ${Fmt.num(measured * 100.0, 1)} cm. Nhập số đúng để app tự chỉnh.", "Độ dài thật (cm)", "", 5.0, 1000.0, cancel = true) {
        val eye = -floorY() * (it / 100 / measured).toFloat()
        // Lệch quá xa nghĩa là chấm nhầm, không lưu số vô lý.
        if (measured > 0.03f && eye in 0.6f..2.3f) {
            store.eyeHeight = eye
            Toast.makeText(this, if (kept.isEmpty()) "Đã chỉnh chuẩn" else "Đã chỉnh chuẩn. Tường kẻ trước đó giữ số cũ, nên kẻ lại.", Toast.LENGTH_LONG).show()
        } else Toast.makeText(this, "Số này lệch quá nhiều, thử chấm lại hai đầu nhé", Toast.LENGTH_LONG).show()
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
            .setOnDismissListener { asking = false; if (mode == Mode.CALIBRATE) { marks.clear(); mode = Mode.SCAN } }.show()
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
