package com.askai.gridchecker

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.google.ar.core.Anchor
import com.google.ar.core.ArCoreApk
import com.google.ar.core.Camera
import com.google.ar.core.Config
import com.google.ar.core.DepthPoint
import com.google.ar.core.Frame
import com.google.ar.core.HitResult
import com.google.ar.core.Plane
import com.google.ar.core.Point
import com.google.ar.core.Pose
import com.google.ar.core.Session
import com.google.ar.core.TrackingFailureReason
import com.google.ar.core.TrackingState
import com.google.ar.core.exceptions.CameraNotAvailableException
import com.google.ar.core.exceptions.UnavailableUserDeclinedInstallationException
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * Màn hình đo bằng camera. Hai chế độ:
 * - đo tường ([WallFlow]): trả về một [Wall] cho [MainActivity];
 * - đo tự do ([FREE]): bấm hai điểm bất kỳ, xem khoảng cách và khoảng cách tới vật đang ngắm.
 *
 * Mọi thứ của ARCore và [flow] chỉ đụng tới trên luồng GL.
 */
class MeasureActivity : Activity(), GLSurfaceView.Renderer {
    private lateinit var ui: Ui
    private lateinit var gl: GLSurfaceView
    private lateinit var overlay: OverlayView
    private lateinit var title: TextView
    private lateinit var hint: TextView
    private lateinit var add: TextView
    private lateinit var undo: TextView
    private lateinit var done: View
    private val free by lazy { intent.getBooleanExtra(FREE, false) }

    @Volatile private var session: Session? = null
    private var askedInstall = false
    private var askedCamera = false
    private var leaving = false

    // ---- luồng GL ----
    private var background: CameraBackground? = null
    private var width = 0
    private var height = 0
    private val flow = WallFlow()
    private var floor: Plane? = null
    private var anchorA: Anchor? = null
    private var anchorB: Anchor? = null
    /** Các điểm đã chấm ở chế độ tự do, cứ hai điểm là một đoạn. */
    private val marks = ArrayList<Anchor>()
    private var lastRay: Ray? = null
    private var lastTarget: V3? = null
    private var lastHit: HitResult? = null

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        ui = Ui(this)
        askedCamera = state?.getBoolean("askedCamera") ?: false
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        gl = GLSurfaceView(this).apply {
            preserveEGLContextOnPause = true
            setEGLContextClientVersion(2)
            setEGLConfigChooser(8, 8, 8, 8, 16, 0)
            setRenderer(this@MeasureActivity)
        }
        overlay = OverlayView(this)
        val root = FrameLayout(this)
        root.addView(gl); root.addView(overlay)

        title = ui.text("", 18, Color.WHITE, true).apply { accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }
        hint = ui.text("", 15, 0xFFE3EAE6.toInt())
        val top = ui.column().apply {
            background = ui.round(0xCC101613.toInt(), 14); setPadding(ui.dp(16), ui.dp(12), ui.dp(16), ui.dp(12))
            addView(title); addView(hint, ui.lp(2))
        }
        val glass = 0xCC101613.toInt()
        undo = ui.button("Hoàn tác", glass, Color.WHITE) { act(::undoGl) }
        add = ui.button("Chấm điểm", Color.parseColor("#F6C667"), Color.parseColor("#17231E")) { act(::addGl) }
        done = ui.button(if (free) "Đóng" else "Lưu tường", glass, Color.WHITE) { if (free) finish() else act(::saveGl) }
        val bar = ui.row().apply {
            addView(undo, ui.weight()); addView(add, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1.4f).apply { leftMargin = ui.dp(8) })
            addView(done, ui.weight(8))
        }
        root.addView(top, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.TOP))
        root.addView(bar, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM))
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, i ->
            val b = i.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val m = ui.dp(12)
            (top.layoutParams as FrameLayout.LayoutParams).setMargins(b.left + m, b.top + m, b.right + m, 0)
            (bar.layoutParams as FrameLayout.LayoutParams).setMargins(b.left + m, 0, b.right + m, b.bottom + m)
            root.requestLayout(); i
        }
        setContentView(root)
        show(Panel("Đang mở camera…", "", null, false, free))
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out); out.putBoolean("askedCamera", askedCamera)
    }

    override fun onResume() {
        super.onResume()
        if (leaving) return
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            if (!askedCamera) { askedCamera = true; requestPermissions(arrayOf(Manifest.permission.CAMERA), 1) }
            return
        }
        if (session == null && !createSession()) return
        try {
            session!!.resume()
        } catch (e: CameraNotAvailableException) {
            stop("Camera đang bận", "Đóng app khác đang dùng camera rồi thử lại."); return
        }
        gl.onResume()
    }

    override fun onPause() {
        super.onPause()
        gl.onPause()            // dừng luồng vẽ trước, rồi mới dừng camera
        session?.pause()
    }

    override fun onDestroy() {
        session?.close(); session = null
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(code: Int, p: Array<String>, r: IntArray) {
        if (r.isEmpty()) { askedCamera = false; return }   // hộp thoại bị ngắt giữa chừng, onResume sẽ hỏi lại
        if (r[0] == PackageManager.PERMISSION_GRANTED) return   // onResume sẽ chạy tiếp
        stop("Cần quyền camera", "Không có camera thì app không đo được. Anh/chị có thể bật quyền trong Cài đặt, hoặc nhập kích thước bằng tay.", settings = true)
    }

    private fun createSession(): Boolean {
        try {
            if (ArCoreApk.getInstance().requestInstall(this, !askedInstall) == ArCoreApk.InstallStatus.INSTALL_REQUESTED) {
                askedInstall = true; return false      // CH Play mở ra, quay lại sẽ chạy onResume
            }
            val s = Session(this)
            s.configure(Config(s).apply {
                planeFindingMode = Config.PlaneFindingMode.HORIZONTAL_AND_VERTICAL
                focusMode = Config.FocusMode.AUTO
                lightEstimationMode = Config.LightEstimationMode.DISABLED
                updateMode = Config.UpdateMode.LATEST_CAMERA_IMAGE
                if (s.isDepthModeSupported(Config.DepthMode.AUTOMATIC)) depthMode = Config.DepthMode.AUTOMATIC
            })
            session = s
            return true
        } catch (e: UnavailableUserDeclinedInstallationException) {
            stop("Cần cài thêm ARCore", "Đo bằng camera cần \"Dịch vụ Google Play cho AR\" (miễn phí). Không cài thì anh/chị vẫn nhập kích thước bằng tay được.")
        } catch (e: Exception) {
            Log.w("GridChecker", "ARCore", e)
            stop("Máy này chưa đo bằng camera được", "Điện thoại không hỗ trợ ARCore của Google, hoặc ARCore cần cập nhật. Anh/chị vẫn nhập kích thước bằng tay được.")
        }
        return false
    }

    private fun stop(t: String, msg: String, settings: Boolean = false) {
        if (leaving || isFinishing) return
        leaving = true
        AlertDialog.Builder(this).setTitle(t).setMessage(msg).setCancelable(false)
            .setPositiveButton("Đóng") { _, _ -> finish() }
            .apply {
                if (settings) setNeutralButton("Mở Cài đặt") { _, _ ->
                    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))); finish()
                }
            }.show()
    }

    private fun act(f: () -> Unit) {
        overlay.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        gl.queueEvent(f)
    }

    // ================= Luồng GL =================

    override fun onSurfaceCreated(g: GL10?, c: EGLConfig?) {
        background = CameraBackground()
    }

    override fun onSurfaceChanged(g: GL10?, w: Int, h: Int) {
        GLES20.glViewport(0, 0, w, h); width = w; height = h
    }

    override fun onDrawFrame(g: GL10?) {
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        val s = session ?: return
        val bg = background ?: return
        try {
            // Đặt lại ở mỗi khung hình: lần đầu xin quyền thì mặt vẽ có trước cả session.
            s.setCameraTextureName(bg.texture)
            @Suppress("DEPRECATION")
            s.setDisplayGeometry(windowManager.defaultDisplay.rotation, width, height)
            val frame = s.update()
            bg.draw(frame)
            val cam = frame.camera
            if (cam.trackingState != TrackingState.TRACKING) {
                lastRay = null; lastTarget = null; lastHit = null
                publish(Scene(), Panel("Đang nhận diện không gian", lost(cam), null, false, free))
                return
            }
            val vp = viewProjection(cam)
            lastRay = centerRay(vp)
            if (free) drawFree(frame, Projector(vp, width.toFloat(), height.toFloat()))
            else drawWall(s, cam, Projector(vp, width.toFloat(), height.toFloat()))
        } catch (e: Exception) {
            // Một khung hình lỗi (vd camera vừa bị tạm dừng) không được làm sập app.
            Log.w("GridChecker", "frame", e)
        }
    }

    private fun lost(cam: Camera) = when (cam.trackingFailureReason) {
        TrackingFailureReason.INSUFFICIENT_LIGHT -> "Chỗ này hơi tối, bật thêm đèn nhé."
        TrackingFailureReason.EXCESSIVE_MOTION -> "Di chuyển điện thoại chậm lại."
        TrackingFailureReason.INSUFFICIENT_FEATURES -> "Chĩa vào chỗ có hoa văn, đồ đạc hoặc vân sàn."
        TrackingFailureReason.CAMERA_UNAVAILABLE -> "Camera đang bị app khác dùng."
        else -> "Đưa điện thoại qua lại chậm chậm, chĩa xuống sàn."
    }

    private fun viewProjection(cam: Camera): FloatArray {
        val v = FloatArray(16); val p = FloatArray(16); val vp = FloatArray(16)
        cam.getViewMatrix(v, 0); cam.getProjectionMatrix(p, 0, 0.05f, 50f)
        Matrix.multiplyMM(vp, 0, p, 0, v, 0)
        return vp
    }

    /** Tia đi qua đúng tâm màn hình. */
    private fun centerRay(vp: FloatArray): Ray {
        val inv = FloatArray(16); Matrix.invertM(inv, 0, vp, 0)
        fun at(z: Float): V3 {
            val o = FloatArray(4); Matrix.multiplyMV(o, 0, inv, 0, floatArrayOf(0f, 0f, z, 1f), 0)
            return V3(o[0] / o[3], o[1] / o[3], o[2] / o[3])
        }
        val n = at(-1f)
        return Ray(n, (at(0.9f) - n).unit())
    }

    private fun Pose.v() = V3(tx(), ty(), tz())

    /** Sàn = mặt phẳng ngang thấp nhất, thấp hơn điện thoại ít nhất 0,9 m để không nhầm với mặt bàn. */
    private fun findFloor(s: Session, cam: Camera): Plane? = s.getAllTrackables(Plane::class.java).filter {
        it.trackingState == TrackingState.TRACKING && it.subsumedBy == null && it.type == Plane.Type.HORIZONTAL_UPWARD_FACING &&
            it.extentX * it.extentZ >= 0.15f && cam.pose.ty() - it.centerPose.ty() >= 0.9f
    }.minByOrNull { it.centerPose.ty() }

    private fun drawWall(s: Session, cam: Camera, pr: Projector) {
        if (flow.step == Step.FLOOR || flow.step == Step.CORNER_A) {
            floor = findFloor(s, cam)
            flow.step = if (floor == null) Step.FLOOR else Step.CORNER_A
        }
        // Neo được ARCore hiệu chỉnh dần, nên đọc lại vị trí ở mỗi khung hình.
        anchorA?.let { flow.a = it.pose.v() }
        anchorB?.let { flow.b = it.pose.v() }
        val ray = lastRay!!
        val target = flow.target(ray, floor?.centerPose?.ty())
        lastTarget = target

        val lines = ArrayList<Scene.Line>(); val fills = ArrayList<Scene.Fill>()
        val dots = ArrayList<FloatArray>(); val labels = ArrayList<Scene.Label>()
        fun line(p: V3, q: V3, live: Boolean, label: String? = null) {
            val l = pr.line(p, q) ?: return
            lines += Scene.Line(l, live)
            if (label != null) labels += Scene.Label((l[0] + l[2]) / 2, (l[1] + l[3]) / 2, label)
        }
        val a = flow.a; val f = flow.frame
        if (a != null && f == null) {
            pr.point(a)?.let { dots += it }
            if (target != null) line(a, target, true, Fmt.both((target - a).len.toDouble()))
        }
        if (f != null) {
            val live = flow.step == Step.HEIGHT
            val h = if (live) flow.heightAt(ray) ?: 0f else flow.height
            val quad = listOf(f.at(0f, 0f), f.at(f.width, 0f), f.at(f.width, h), f.at(0f, h))
            line(quad[0], quad[1], false, Fmt.both(f.width.toDouble()))
            if (h > 0f) {
                line(quad[1], quad[2], live); line(quad[2], quad[3], live)
                line(quad[3], quad[0], live, Fmt.both(h.toDouble()))
                fill(pr, quad, false)?.let { fills += it }
            }
            val pending = flow.corner?.let { c -> if (target == null) null else flow.onWall(ray)?.let { WallFlow.rect(c, it) } }
            for (o in flow.openings + listOfNotNull(pending)) {
                val x0 = o.x.toFloat(); val y0 = o.y.toFloat(); val x1 = x0 + o.w.toFloat(); val y1 = y0 + o.h.toFloat()
                val q = listOf(f.at(x0, y0), f.at(x1, y0), f.at(x1, y1), f.at(x0, y1))
                fill(pr, q, true)?.let { fills += it }
                val c = pr.point(f.at((x0 + x1) / 2, (y0 + y1) / 2)) ?: continue
                labels += Scene.Label(c[0], c[1], "${Fmt.num(o.w)} × ${Fmt.m(o.h)}")
            }
        }
        publish(Scene(lines, fills, dots, labels, target != null), wallPanel(target != null))
    }

    private fun fill(pr: Projector, q: List<V3>, hole: Boolean): Scene.Fill? {
        val pts = q.map { pr.point(it) ?: return null }
        return Scene.Fill(pts, hole)
    }

    private fun wallPanel(ok: Boolean): Panel {
        val canUndo = flow.step != Step.FLOOR && flow.step != Step.CORNER_A
        return when (flow.step) {
            Step.FLOOR -> Panel("Tìm mặt sàn", "Đứng thẳng, chĩa camera xuống sàn và đưa qua lại chậm chậm.", null, false, false)
            Step.CORNER_A -> Panel("1/3 · Chân tường bên trái", "Đặt tâm ngắm đúng chỗ tường chạm sàn rồi chấm. Bị đồ che thì cứ ngắm vào vị trí góc phía sau.", add("Chấm góc trái", ok), false, false)
            Step.CORNER_B -> Panel("2/3 · Chân tường bên phải", "Đi ngang sang phải, ngắm chỗ tường chạm sàn ở đầu kia.", add("Chấm góc phải", ok), canUndo, false)
            Step.HEIGHT -> Panel("3/3 · Mép trên", "Ngẩng máy lên, ngắm mép trần hoặc chỗ muốn dán tới.", add("Chốt chiều cao", ok), canUndo, false)
            Step.DONE -> {
                val w = flow.frame?.width?.toDouble() ?: 0.0
                Panel("${Fmt.num(w)} × ${Fmt.m(flow.height.toDouble())}",
                    "Diện tích ${Fmt.num(w * flow.height)} m². Có cửa thì trừ ra, không thì lưu luôn.", "Trừ cửa" to true, canUndo, true)
            }
            Step.OPEN_A -> Panel("Trừ cửa · góc thứ nhất", "Ngắm một góc của cửa hoặc cửa sổ.", add("Chấm góc cửa", ok), canUndo, false)
            Step.OPEN_B -> Panel("Trừ cửa · góc đối diện", "Ngắm góc chéo với góc vừa chấm.", add("Chấm góc đối", ok), canUndo, false)
        }
    }

    private fun add(s: String, on: Boolean) = s to on

    private fun drawFree(frame: Frame, pr: Projector) {
        val hit = frame.hitTest(width / 2f, height / 2f).firstOrNull {
            val t = it.trackable
            (t is Plane && t.isPoseInPolygon(it.hitPose)) || t is DepthPoint ||
                (t is Point && t.orientationMode == Point.OrientationMode.ESTIMATED_SURFACE_NORMAL)
        }
        lastHit = hit
        val target = hit?.hitPose?.v()
        val pts = marks.map { it.pose.v() }
        val lines = ArrayList<Scene.Line>(); val labels = ArrayList<Scene.Label>()
        fun line(p: V3, q: V3, live: Boolean) {
            val l = pr.line(p, q) ?: return
            lines += Scene.Line(l, live)
            labels += Scene.Label((l[0] + l[2]) / 2, (l[1] + l[3]) / 2, Fmt.both((q - p).len.toDouble()))
        }
        for (i in 0 until pts.size - 1 step 2) line(pts[i], pts[i + 1], false)
        val open = pts.size % 2 == 1
        if (open && target != null) line(pts.last(), target, true)
        val far = hit?.let { "Cách máy ${Fmt.both(it.distance.toDouble())}" } ?: "Chưa bắt được bề mặt"
        val tip = when {
            hit == null -> "Đưa máy qua lại chậm chậm, chĩa vào chỗ có hoa văn."
            open -> "Ngắm điểm cuối rồi chấm để có khoảng cách."
            else -> "Ngắm điểm đầu của vật cần đo rồi chấm."
        }
        publish(Scene(lines, emptyList(), pts.mapNotNull { pr.point(it) }, labels, hit != null),
            Panel(far, tip, (if (open) "Chấm điểm cuối" else "Chấm điểm đầu") to (hit != null), pts.isNotEmpty(), true))
    }

    private fun addGl() {
        if (free) { lastHit?.let { h -> runCatching { marks += h.createAnchor() }; lastHit = null }; return }
        val ray = lastRay ?: return
        when (flow.step) {
            Step.CORNER_A -> anchor(lastTarget)?.let { anchorA = it; flow.a = it.pose.v(); flow.step = Step.CORNER_B }
            Step.CORNER_B -> anchor(lastTarget)?.let { anchorB = it; flow.b = it.pose.v(); flow.step = Step.HEIGHT }
            Step.DONE -> flow.step = Step.OPEN_A
            else -> flow.mark(ray)
        }
        lastTarget = null
    }

    private fun anchor(p: V3?): Anchor? = p?.let {
        val pose = Pose.makeTranslation(it.x, it.y, it.z)
        runCatching { floor?.takeIf { f -> f.trackingState == TrackingState.TRACKING }?.createAnchor(pose) ?: session?.createAnchor(pose) }.getOrNull()
    }

    private fun undoGl() {
        if (free) { marks.removeLastOrNull()?.detach(); return }
        flow.undo()
        if (flow.a == null) { anchorA?.detach(); anchorA = null }
        if (flow.b == null) { anchorB?.detach(); anchorB = null }
    }

    private fun saveGl() {
        val f = flow.frame ?: return
        if (flow.step != Step.DONE) return
        val wall = Wall("", f.width.toDouble(), flow.height.toDouble(), flow.openings.toList())
        runOnUiThread {
            setResult(RESULT_OK, Intent().putExtra(WALL, wall.toJson().toString()))
            Toast.makeText(this, "Đã lưu tường", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    // ================= Giao diện =================

    /** [button]: chữ và trạng thái của nút giữa, null = ẩn. */
    private data class Panel(val title: String, val hint: String, val button: Pair<String, Boolean>?, val undo: Boolean, val done: Boolean)

    private var shown: Panel? = null

    private fun publish(scene: Scene, panel: Panel) = runOnUiThread { overlay.scene = scene; show(panel) }

    private fun show(p: Panel) {
        if (p == shown) return
        shown = p
        title.text = p.title; hint.text = p.hint
        hint.visibility = if (p.hint.isEmpty()) View.GONE else View.VISIBLE
        add.visibility = if (p.button == null) View.INVISIBLE else View.VISIBLE
        p.button?.let { add.text = it.first; add.isEnabled = it.second; add.alpha = if (it.second) 1f else 0.5f }
        undo.visibility = if (p.undo) View.VISIBLE else View.INVISIBLE
        done.visibility = if (p.done) View.VISIBLE else View.INVISIBLE
    }

    companion object {
        const val FREE = "free"
        const val WALL = "wall"
    }
}
