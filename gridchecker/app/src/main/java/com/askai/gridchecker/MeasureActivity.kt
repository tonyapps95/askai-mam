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
import org.json.JSONArray
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * Màn hình đo bằng camera. Hai chế độ:
 * - quét phòng: ô cam tự hiện trên tường, sàn đã nhận ra; chọn tường hoặc tự chấm góc ([WallFlow]).
 *   Trả về danh sách [Wall] cho [MainActivity];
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
    private lateinit var done: TextView
    private val free by lazy { intent.getBooleanExtra(FREE, false) }
    private val material by lazy { Store(this).material }

    @Volatile private var session: Session? = null
    private var askedInstall = false
    private var askedCamera = false
    private var leaving = false

    // ---- luồng GL ----
    private var background: CameraBackground? = null
    private var width = 0
    private var height = 0
    private val flow = WallFlow()
    /** Đang quét tự động; false = đang kẻ khung một bức tường bằng [flow]. */
    private var scanning = true
    private var aimedWall: Surface? = null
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
        undo = ui.button("", glass, Color.WHITE) { act(::undoGl) }
        add = ui.button("", Color.parseColor("#F6C667"), Color.parseColor("#17231E")) { act(::addGl) }
        done = ui.button("", glass, Color.WHITE) { if (free) finish() else act(::doneGl) }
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
        show(Panel("Đang mở camera…", "", null, null, null))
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
                lastRay = null; lastTarget = null; lastHit = null; aimedWall = null
                publish(Scene(), Panel("Đang nhận diện không gian", lost(cam), null, null, if (free || scanning) "Đóng" else null))
                return
            }
            val vp = viewProjection(cam)
            lastRay = centerRay(vp)
            val b = SceneBuilder(Projector(vp, width.toFloat(), height.toFloat()), width.toFloat(), height.toFloat())
            if (free) drawFree(frame, b) else if (scanning) drawScan(s, cam, b) else drawWall(s, cam, b)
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

    /** Lưới của mỗi mặt phẳng neo tại chỗ thấy nó lần đầu, và lúc từng ô hiện ra. */
    private class Seen(val origin: V3, val u: V3) { val born = HashMap<Pair<Int, Int>, Long>() }
    private val seen = HashMap<Plane, Seen>()

    /** Tường đã lưu trong lần quét này, vẫn vẽ tiếp để thấy cả phòng. */
    private class Kept(val a: Anchor, val b: Anchor, val wall: Wall) { val frame get() = WallFrame(a.pose.let { V3(it.tx(), it.ty(), it.tz()) }, b.pose.let { V3(it.tx(), it.ty(), it.tz()) }) }
    private val kept = ArrayList<Kept>()

    private fun surfaces(s: Session, floorY: Float?): List<Pair<Seen, Surface>> = s.getAllTrackables(Plane::class.java).mapNotNull { p ->
        if (p.trackingState != TrackingState.TRACKING || p.subsumedBy != null) return@mapNotNull null
        val wall = p.type == Plane.Type.VERTICAL
        val c = p.centerPose
        val n = c.yAxis
        val u = if (wall) V3(n[2], 0f, -n[0]).takeIf { it.len > 0.5f }?.unit() ?: return@mapNotNull null
        else c.xAxis.let { V3(it[0], 0f, it[2]) }.takeIf { it.len > 0.5f }?.unit() ?: return@mapNotNull null
        val first = seen.getOrPut(p) { Seen(c.v(), u) }
        val axisU = if (wall) u else first.u
        val axisV = if (wall) UP else V3(axisU.z, 0f, -axisU.x)
        // Kéo gốc lưới về đúng mặt phẳng hiện tại; tường thì hàng ô đầu tiên bắt đầu từ sàn.
        val normal = V3(n[0], n[1], n[2])
        var o = first.origin - normal * (first.origin - c.v()).dot(normal)
        if (wall && floorY != null) o = V3(o.x, floorY, o.z)
        val buf = p.polygon ?: return@mapNotNull null
        buf.rewind()
        val poly = ArrayList<Pair<Float, Float>>()
        while (buf.remaining() >= 2) {
            val w = c.transformPoint(floatArrayOf(buf.get(), 0f, buf.get()))
            val d = V3(w[0], w[1], w[2]) - o
            poly += d.dot(axisU) to d.dot(axisV)
        }
        if (poly.size < 3) return@mapNotNull null
        val name = when {
            wall -> "Tường"
            p.type == Plane.Type.HORIZONTAL_DOWNWARD_FACING -> "Trần"
            floorY == null || o.y - floorY < 0.1f -> "Sàn"
            else -> "Mặt cao ${Fmt.m((o.y - floorY).toDouble())}:"
        }
        val f = Surface(name, wall, o, axisU, axisV, poly)
        if (f.w * f.h < 0.2) null else first to f
    }

    /** Mặt này chính là một bức tường đã lưu, khỏi vẽ chồng. */
    private fun isKept(f: Surface) = f.wall && kept.any { k ->
        val fr = k.frame
        val (x, _) = fr.local(f.at((f.u0 + f.u1) / 2, (f.v0 + f.v1) / 2))
        x > -0.3f && x < fr.width + 0.3f && fr.near(f.at(f.u0, f.v0)) && fr.near(f.at(f.u1, f.v0))
    }

    private fun drawScan(s: Session, cam: Camera, b: SceneBuilder) {
        val floorY = findFloor(s, cam)?.also { floor = it }?.centerPose?.ty()
        val now = System.nanoTime()
        val ray = lastRay!!
        val eye = cam.pose.v()
        val list = surfaces(s, floorY).filterNot { isKept(it.second) }
            .sortedByDescending { (_, f) -> (f.at((f.u0 + f.u1) / 2, (f.v0 + f.v1) / 2) - eye).len }
        seen.keys.removeAll { it.trackingState == TrackingState.STOPPED || it.subsumedBy != null }
        val aim = list.mapNotNull { (_, f) -> f.aimed(ray)?.let { f to it } }.minByOrNull { it.second }?.first
        val size = CellSize.of(material)
        for ((mem, f) in list) b.surface(f, size, f === aim) { k -> (now - mem.born.getOrPut(k) { now }) / 1e9f }
        for (k in kept) b.wall(k.frame, k.wall, material, true)
        aimedWall = aim?.takeIf { it.wall }
        val (t, h) = when {
            list.isEmpty() && kept.isEmpty() -> "Đang quét phòng" to "Đưa máy qua lại chậm chậm, bắt đầu từ sàn rồi lên tường. Ô cam sẽ tự hiện ra."
            aimedWall != null -> "Đang ngắm tường" to "Quét hết mép tường cho đủ ô rồi bấm Chọn tường. Thiếu mép thì bấm Chấm góc."
            else -> "Đang quét phòng" to "Tường trơn không hiện ô thì bấm Chấm góc để kẻ khung."
        }
        publish(b.build(aim != null), Panel(t, h, "Chấm góc", "Chọn tường" to (aimedWall != null), if (kept.isEmpty()) "Đóng" else "Xong (${kept.size})"))
    }

    private fun drawWall(s: Session, cam: Camera, b: SceneBuilder) {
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

        for (k in kept) b.wall(k.frame, k.wall, material, false)
        val a = flow.a; val f = flow.frame
        if (a != null && f == null) {
            b.dot(a)
            if (target != null) b.line(a, target, true, Fmt.both((target - a).len.toDouble()))
        }
        if (f != null) {
            val live = flow.step == Step.HEIGHT
            val h = if (live) flow.heightAt(ray) ?: 0f else flow.height
            val pending = flow.corner?.let { c -> if (target == null) null else flow.onWall(ray)?.let { WallFlow.rect(c, it) } }
            if (h > 0f) {
                b.wall(f, Wall("", f.width.toDouble(), h.toDouble(), flow.openings + listOfNotNull(pending)), material, false)
                b.line(f.at(f.width, 0f), f.at(f.width, h), live); b.line(f.at(f.width, h), f.at(0f, h), live)
                b.line(f.at(0f, h), f.at(0f, 0f), live, Fmt.both(h.toDouble()))
            }
            b.line(f.at(0f, 0f), f.at(f.width, 0f), false, Fmt.both(f.width.toDouble()))
        }
        publish(b.build(target != null), wallPanel(target != null))
    }

    private fun wallPanel(ok: Boolean): Panel = when (flow.step) {
        Step.FLOOR -> Panel("Tìm mặt sàn", "Đứng thẳng, chĩa camera xuống sàn và đưa qua lại chậm chậm.", BACK, null, null)
        Step.CORNER_A -> Panel("1/3 · Chân tường bên trái", "Đặt tâm ngắm đúng chỗ tường chạm sàn rồi chấm. Bị đồ che thì cứ ngắm vào vị trí góc phía sau.", BACK, add("Chấm góc trái", ok), null)
        Step.CORNER_B -> Panel("2/3 · Chân tường bên phải", "Đi ngang sang phải, ngắm chỗ tường chạm sàn ở đầu kia.", UNDO, add("Chấm góc phải", ok), null)
        Step.HEIGHT -> Panel("3/3 · Mép trên", "Ngẩng máy lên, ngắm mép trần hoặc chỗ muốn dán tới.", UNDO, add("Chốt chiều cao", ok), null)
        Step.DONE -> {
            val wall = Wall("", flow.frame?.width?.toDouble() ?: 0.1, flow.height.toDouble(), flow.openings.toList())
            Panel("${Fmt.num(wall.w)} × ${Fmt.m(wall.h)} · ${Calc.result(listOf(wall), material).base} ${material.unit}",
                "Sai mép trên thì Hoàn tác để chốt lại. Có cửa thì trừ ra, không thì lưu luôn.", UNDO, "Trừ cửa" to true, "Lưu tường")
        }
        Step.OPEN_A -> Panel("Trừ cửa · góc thứ nhất", "Ngắm một góc của cửa hoặc cửa sổ.", UNDO, add("Chấm góc cửa", ok), null)
        Step.OPEN_B -> Panel("Trừ cửa · góc đối diện", "Ngắm góc chéo với góc vừa chấm.", UNDO, add("Chấm góc đối", ok), null)
    }

    private fun add(s: String, on: Boolean) = s to on

    private fun drawFree(frame: Frame, b: SceneBuilder) {
        val hit = frame.hitTest(width / 2f, height / 2f).firstOrNull {
            val t = it.trackable
            (t is Plane && t.isPoseInPolygon(it.hitPose)) || t is DepthPoint ||
                (t is Point && t.orientationMode == Point.OrientationMode.ESTIMATED_SURFACE_NORMAL)
        }
        lastHit = hit
        val target = hit?.hitPose?.v()
        val pts = marks.map { it.pose.v() }
        fun line(p: V3, q: V3, live: Boolean) = b.line(p, q, live, Fmt.both((q - p).len.toDouble()))
        for (i in 0 until pts.size - 1 step 2) line(pts[i], pts[i + 1], false)
        val open = pts.size % 2 == 1
        if (open && target != null) line(pts.last(), target, true)
        val far = hit?.let { "Cách máy ${Fmt.both(it.distance.toDouble())}" } ?: "Chưa bắt được bề mặt"
        val tip = when {
            hit == null -> "Đưa máy qua lại chậm chậm, chĩa vào chỗ có hoa văn."
            open -> "Ngắm điểm cuối rồi chấm để có khoảng cách."
            else -> "Ngắm điểm đầu của vật cần đo rồi chấm."
        }
        pts.forEach(b::dot)
        publish(b.build(hit != null), Panel(far, tip, if (pts.isEmpty()) null else UNDO,
            (if (open) "Chấm điểm cuối" else "Chấm điểm đầu") to (hit != null), "Đóng"))
    }

    private fun addGl() {
        if (free) { lastHit?.let { h -> runCatching { marks += h.createAnchor() }; lastHit = null }; return }
        val ray = lastRay ?: return
        if (scanning) { aimedWall?.let(::take); return }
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
        if (scanning) { scanning = false; return }
        if (flow.step == Step.FLOOR || flow.step == Step.CORNER_A) { scanning = true; return }
        flow.undo()
        if (flow.a == null) { anchorA?.detach(); anchorA = null }
        if (flow.b == null) { anchorB?.detach(); anchorB = null }
    }

    /** Lấy phần tường đã quét làm khung: từ sàn lên tới mép cao nhất đã thấy. */
    private fun take(f: Surface) {
        val base = floor?.takeIf { it.trackingState == TrackingState.TRACKING }?.centerPose?.ty()?.let { it - f.origin.y } ?: f.v0
        if (f.w < 0.2 || f.v1 - base < 0.2f) return
        val a = anchor(f.at(f.u0, base)) ?: return
        val b = anchor(f.at(f.u1, base)) ?: run { a.detach(); return }
        anchorA = a; anchorB = b; flow.a = a.pose.v(); flow.b = b.pose.v()
        flow.height = f.v1 - base; flow.step = Step.DONE; scanning = false
    }

    private fun doneGl() { if (scanning) runOnUiThread { finish() } else saveGl() }

    private fun saveGl() {
        val f = flow.frame ?: return
        if (flow.step != Step.DONE) return
        kept += Kept(anchorA ?: return, anchorB ?: return, Wall("Tường ${kept.size + 1}", f.width.toDouble(), flow.height.toDouble(), flow.openings.toList()))
        // Neo giờ thuộc về bức tường đã lưu; làm lại từ đầu cho bức tiếp theo.
        anchorA = null; anchorB = null
        flow.reset(); scanning = true
        val json = JSONArray().also { a -> kept.forEach { a.put(it.wall.toJson()) } }.toString()
        runOnUiThread {
            // Đặt kết quả sau mỗi lần lưu, nên bấm nút Back cũng không mất.
            setResult(RESULT_OK, Intent().putExtra(WALLS, json))
            Toast.makeText(this, "Đã lưu tường, quét tiếp bức khác hoặc bấm Xong", Toast.LENGTH_SHORT).show()
        }
    }

    // ================= Giao diện =================

    /** Chữ trên ba nút, null = ẩn. Nút giữa kèm trạng thái bấm được hay chưa. */
    private data class Panel(val title: String, val hint: String, val left: String?, val main: Pair<String, Boolean>?, val right: String?)

    private var shown: Panel? = null

    private fun publish(scene: Scene, panel: Panel) = runOnUiThread { overlay.scene = scene; show(panel) }

    private fun show(p: Panel) {
        if (p == shown) return
        shown = p
        title.text = p.title; hint.text = p.hint
        hint.visibility = if (p.hint.isEmpty()) View.GONE else View.VISIBLE
        fun put(v: TextView, t: String?) { v.visibility = if (t == null) View.INVISIBLE else View.VISIBLE; if (t != null) v.text = t }
        put(undo, p.left); put(add, p.main?.first); put(done, p.right)
        val on = p.main?.second == true
        add.isEnabled = on; add.alpha = if (on) 1f else 0.5f
    }

    companion object {
        const val FREE = "free"
        const val WALLS = "walls"
        private const val UNDO = "Hoàn tác"
        private const val BACK = "Quét tiếp"
    }
}
