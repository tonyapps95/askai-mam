package com.askai.gridchecker

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ScrollView
import android.widget.TextView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.io.File

/** Mở màn hình chính thật, bấm và nhập như người dùng. Ảnh chụp nằm ở app/build/screens. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "vi-w393dp-h852dp-port-xxhdpi")
class ScreenTest {
    private fun all(v: View): List<View> = listOf(v) + if (v is ViewGroup) (0 until v.childCount).flatMap { all(v.getChildAt(it)) } else emptyList()
    private fun View.texts() = all(this).filterIsInstance<TextView>().map { it.text.toString() }
    private fun View.tap(s: String) = all(this).first { it is TextView && it.text.toString() == s }.performClick()
    /** Ô nhập đứng ngay dưới nhãn [label]. */
    private fun View.input(label: String, n: Int = 0): EditText {
        val l = all(this).filter { it is TextView && it.text.toString() == label }[n]
        return (l.parent as ViewGroup).getChildAt(1) as EditText
    }
    private fun idle() = shadowOf(android.os.Looper.getMainLooper()).idle()
    private fun shot(v: View, name: String) {
        idle()
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(b))
        File("build/screens").mkdirs(); File("build/screens/$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun Activity.content() = findViewById<ViewGroup>(android.R.id.content)
    /** Trải hết trang cuộn ra để chụp cả trang. */
    private fun shotAll(a: Activity, name: String) {
        idle()
        val s = a.content().getChildAt(0) as ScrollView
        s.setBackgroundColor(a.getColor(R.color.bg))
        s.measure(View.MeasureSpec.makeMeasureSpec(a.content().width, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED)
        s.layout(0, 0, s.measuredWidth, s.measuredHeight); shot(s, name)
    }
    /** Máy giả không có CH Play, giống máy không hỗ trợ ARCore. */
    @org.junit.Before fun noPlayStore() = shadowOf(RuntimeEnvironment.getApplication())
        .declareActionUnbindable("com.google.android.play.core.install.BIND_INSTALL_SERVICE")

    private val door = Opening(1.0, 0.0, 0.9, 2.1)
    private fun start() = Robolectric.buildActivity(MainActivity::class.java).setup().get()
    private fun addWall(a: Activity) {
        a.content().tap("Quét phòng bằng camera"); idle()
        (ShadowDialog.getLatestDialog() as? AlertDialog)?.takeIf { it.isShowing }?.getButton(AlertDialog.BUTTON_POSITIVE)?.performClick(); idle()
        val asked = shadowOf(a).nextStartedActivityForResult
        shadowOf(a).receiveResult(asked.intent, Activity.RESULT_OK,
            Intent().putExtra(MeasureActivity.WALLS, "[${Wall("", 3.6, 2.7, listOf(door)).toJson()}]"))
    }

    @Test fun measuredWallGivesCount() {
        val a = start(); idle()
        assertEquals("lúc đầu chỉ có một nút", 1, all(a.content()).count { it.isShown && it.isClickable })
        shotAll(a, "1_trong"); addWall(a)
        val r = Calc.result(listOf(Wall("", 3.6, 2.7, listOf(door))), Material(Kind.TILE, 70.0, 77.0, 10))
        assertTrue("${r.buy} miếng" in a.content().texts())
        a.content().input("Giá một miếng (₫)").setText("15.000")
        assertTrue("Khoảng ${Fmt.money(r.buy * 15000L)}" in a.content().texts())
        shotAll(a, "2_ket_qua")
        // Mở lại app vẫn còn
        assertTrue("Tường 1" in start().content().texts())
    }

    @Test fun rollAndBadInput() {
        val a = start(); addWall(a)
        a.content().tap("Giấy cuộn 53 cm × 10 m")
        assertTrue(a.content().texts().any { it.matches(Regex("\\d+ cuộn")) })
        shotAll(a, "3_cuon")
        a.content().input("Khổ rộng (cm)").setText("")
        assertNotNull(a.content().input("Khổ rộng (cm)").error)
        assertTrue(a.content().texts().any { it.startsWith("Kích thước đồ dán chưa đúng") })
    }

    @Test fun fixMeasuredWall() {
        val a = start(); addWall(a); a.content().tap("Tường 1").let { all(a.content()).first { v -> v.contentDescription?.startsWith("Sửa Tường 1") == true }.performClick() }; idle()
        val d = ShadowDialog.getLatestDialog() as AlertDialog
        val v = d.window!!.decorView
        v.input("Rộng (m)").setText(""); d.getButton(AlertDialog.BUTTON_POSITIVE).performClick(); idle()
        assertTrue("để trống thì không lưu", d.isShowing)
        v.input("Rộng (m)").setText("4,2"); shot(v, "4_sua")
        d.getButton(AlertDialog.BUTTON_POSITIVE).performClick(); idle()
        assertEquals(Wall("Tường 1", 4.2, 2.7, listOf(door)), Store(a).walls.single())
    }

    @Test @Config(qualifiers = "+night") fun dark() { val a = start(); addWall(a); shotAll(a, "5_toi") }

    /** Mở màn đo cảm biến, hỏi chiều cao một lần rồi kẻ xong một bức tường bằng cảm biến giả. */
    @Test fun sensorMeasuresWall() {
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app).grantPermissions(android.Manifest.permission.CAMERA)
        val sm = app.getSystemService(android.hardware.SensorManager::class.java)
        val sensor = org.robolectric.shadows.ShadowSensor.newInstance(android.hardware.Sensor.TYPE_GAME_ROTATION_VECTOR)
        shadowOf(sm).addSensor(sensor)
        val a = Robolectric.buildActivity(SensorActivity::class.java).setup().get(); idle()
        // Máy giả không có camera nên có thêm hộp thoại báo lỗi camera; ở đây chỉ thử phần cảm biến.
        val d = ShadowDialog.getShownDialogs().filterIsInstance<AlertDialog>().first { x -> all(x.window!!.decorView).any { it is EditText } }
        all(d.window!!.decorView).filterIsInstance<EditText>().single().setText("172")
        d.getButton(AlertDialog.BUTTON_POSITIVE).performClick(); idle()
        assertEquals(1.6f, Store(a).eyeHeight, 0.001f)
        /** Xoay máy: [yaw] sang phải, [pitch] ngửa lên, tính bằng độ. */
        var clock = 1_000_000_000L
        fun look(yaw: Double, pitch: Double) {
            val y = Math.toRadians(-yaw) / 2; val p = Math.toRadians(90 + pitch) / 2
            fun event() = org.robolectric.shadows.SensorEventBuilder.newBuilder().setSensor(sensor).setValues(floatArrayOf(
                (Math.cos(y) * Math.sin(p)).toFloat(), (Math.sin(y) * Math.sin(p)).toFloat(), (Math.sin(y) * Math.cos(p)).toFloat(), (Math.cos(y) * Math.cos(p)).toFloat())).setTimestamp(clock).build()
            repeat(60) { clock += 20_000_000; a.onSensorChanged(event()) }
        }
        // Tường cách trục người 3 m, rộng 3 m, cao 2,6 m. Máy cách trục 0,35 m.
        val yaw = Math.toDegrees(Math.atan2(1.5, 3.0))
        fun press(button: String, yaw: Double, pitch: Double) { look(yaw, pitch); a.content().tap(button); look(yaw, pitch) }
        fun down(d: Double) = Math.toDegrees(Math.atan2(-1.6, d - 0.35))
        // Chỉnh chuẩn bằng vật dài 1,8 m nằm ngang trước mặt, cách 2,5 m
        val half = Math.toDegrees(Math.atan2(0.9, 2.5)); val reach = Math.hypot(0.9, 2.5)
        look(0.0, -20.0); shot(a.content(), "7b_chinh_chuan")
        press("Chấm đầu này", -half, down(reach)); press("Chấm đầu kia", half, down(reach)); idle()
        val q = ShadowDialog.getLatestDialog() as AlertDialog
        all(q.window!!.decorView).filterIsInstance<EditText>().single().setText("180")
        q.getButton(AlertDialog.BUTTON_POSITIVE).performClick(); idle()
        assertTrue(Store(a).calibrated); assertEquals(1.6f, Store(a).eyeHeight, 0.01f)

        val far = Math.hypot(1.5, 3.0)
        look(0.0, 0.0); a.content().tap("Kẻ tường")
        press("Chấm góc trái", -yaw, down(far)); press("Chấm góc phải", yaw, down(far))
        look(0.0, Math.toDegrees(Math.atan2(1.0, 2.65))); shot(a.content(), "8_cam_bien")
        press("Chốt chiều cao", 0.0, Math.toDegrees(Math.atan2(1.0, 2.65)))
        a.content().tap("Lưu tường"); look(0.0, -20.0); shot(a.content(), "9_cam_bien_xong")
        val w = Wall.fromJson(org.json.JSONArray(shadowOf(a).resultIntent.getStringExtra(MeasureActivity.WALLS)).getJSONObject(0))
        assertEquals(3.0, w.w, 0.02); assertEquals(2.6, w.h, 0.02)
        a.content().tap("Xong"); assertTrue(a.isFinishing)
    }

    /** Dựng cảnh quét phòng bằng đúng code vẽ thật, chỉ thiếu hình camera. */
    @Test fun roomOverlay() {
        val w = 1080f; val h = 2340f
        val o = OverlayView(RuntimeEnvironment.getApplication())
        val n = 0.05f; val f = 50f; val sy = 1.3f; val sx = sy * h / w
        val pr = Projector(floatArrayOf(sx, 0f, 0f, 0f, 0f, sy, 0f, 0f, 0f, 0f, (f + n) / (n - f), -1f, 0f, 0f, 2 * f * n / (n - f), 0f), w, h)
        val m = Material(Kind.TILE, 70.0, 77.0, 10)
        fun room(name: String, scene: (SceneBuilder) -> Unit) {
            val b = SceneBuilder(pr, w, h); scene(b); o.scene = b.build(true)
            assertTrue(o.scene.fills.size > 5)
            o.layout(0, 0, w.toInt(), h.toInt()); o.setBackgroundColor(0xFFB9B4AA.toInt()); shot(o, name)
        }
        room("6_quet") { b ->
            // Vùng quét méo như ARCore trả về, chưa phủ hết tường
            val back = Surface("Tường", true, V3(-1f, -1.4f, -4f), V3(1f, 0f, 0f), UP, listOf(0f to 0.1f, 2.1f to 0f, 2.1f to 2.0f, 1.2f to 2.4f, 0f to 2.3f))
            val floor = Surface("Sàn", false, V3(-1f, -1.4f, -4f), V3(1f, 0f, 0f), V3(0f, 0f, 1f), listOf(0f to 0f, 2.1f to 0f, 1.9f to 2f, 0.2f to 2f))
            b.surface(floor, CellSize.of(m), false) { 1f }
            b.surface(back, CellSize.of(m), true) { 1f }
        }
        room("7_tuong") { b ->
            b.wall(WallFrame(V3(-0.9f, -1.4f, -4f), V3(0.95f, -1.4f, -4f)), Wall("Tường 1", 1.85, 2.5, listOf(Opening(0.8, 0.0, 0.6, 1.5))), m, true)
        }
    }
}
