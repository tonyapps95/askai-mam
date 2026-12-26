package com.askai.gridchecker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/** Mô phỏng nhiều người đo cùng một bức tường, tay rung, camera lệch, chiều cao đoán sai; so cách cũ và cách mới. */
class AccuracyTest {
    /** Ma trận kiểu SensorManager cho máy dựng dọc: [yaw] sang phải, [pitch] ngửa lên, radian. */
    private fun rot(yaw: Double, pitch: Double): FloatArray {
        val f = doubleArrayOf(sin(yaw) * cos(pitch), cos(yaw) * cos(pitch), sin(pitch))   // hướng ngắm, z lên trời
        val r = doubleArrayOf(cos(yaw), -sin(yaw), 0.0)
        val u = doubleArrayOf(-sin(yaw) * sin(pitch), -cos(yaw) * sin(pitch), cos(pitch))
        return FloatArray(9) { val k = it / 3; when (it % 3) { 0 -> r[k]; 1 -> u[k]; else -> -f[k] }.toFloat() }
    }
    private fun rad(d: Double) = d * PI / 180
    private fun gauss(r: Random) = (1..12).sumOf { r.nextDouble() } - 6

    /** Một người thật: máy cao [eye], camera lệch [tilt]; ngắm điểm ở (x, cao h so với sàn, xa z). */
    private class Person(val eye: Double, val tilt: Double)
    private fun Person.aim(x: Double, h: Double, z: Double, shake: Double, rnd: Random): FloatArray {
        val yaw = atan2(x, z); val pitch = atan2(h - eye, hypot(x, z) - TurnPose.ARM)
        return rot(yaw + shake * gauss(rnd), pitch - tilt + shake * gauss(rnd))
    }
    private fun Person.hold(x: Double, h: Double, z: Double, rnd: Random): FloatArray {
        val s = Steady(); var t = 1L
        while (true) { s.add(aim(x, h, z, rad(0.25), rnd), t)?.let { assertTrue(it.steady); return it.rotation }; t += 20_000_000 }
    }
    private fun measure(eye: Float, tilt: Float, shots: List<FloatArray>): Pair<Double, Double> {
        val p = shots.map { TurnPose.from(it, tilt).ray }
        val f = WallFrame(p[0].floor(-eye)!!, p[1].floor(-eye)!!)
        return f.width.toDouble() to f.aim(p[2])!!.second.toDouble()
    }

    @Test fun calibrationAndHoldingStillReduceError() {
        val rnd = Random(3); val old = ArrayList<Double>(); val new = ArrayList<Double>()
        repeat(150) {
            val guess = 1.55
            val who = Person(guess + 0.04 * gauss(rnd), rad(0.8) * gauss(rnd))
            val pts = listOf(Triple(-1.5, 0.0, 2.8), Triple(1.5, 0.0, 2.8), Triple(0.2, 2.7, 2.8))
            val before = measure(guess.toFloat(), 0f, pts.map { (x, h, z) -> who.aim(x, h, z, rad(0.25), rnd) })
            val c = Calibration.solve(who.hold(-0.9, 0.0, 2.5, rnd), who.hold(0.9, 0.0, 2.5, rnd), 1.8f, guess.toFloat())!!
            val after = measure(c.eye, c.tilt, pts.map { (x, h, z) -> who.hold(x, h, z, rnd) })
            fun err(m: Pair<Double, Double>) = (abs(m.first - 3.0) / 3.0 + abs(m.second - 2.7) / 2.7) / 2
            old += err(before); new += err(after)
        }
        println("SAI SO TB: cu %.1f%% moi %.1f%% | 9/10 lan duoi: cu %.1f%% moi %.1f%%".format(old.average() * 100, new.average() * 100,
            old.sorted()[134] * 100, new.sorted()[134] * 100))
        assertTrue(new.average() < old.average() / 2)
    }

    @Test fun calibrationFindsPlainHeight() {
        val who = Person(1.6, 0.0); val r = Random(1)
        val c = Calibration.solve(who.aim(-0.9, 0.0, 2.5, 0.0, r), who.aim(0.9, 0.0, 2.5, 0.0, r), 1.8f, 1.6f)!!
        assertEquals(1.6f, c.eye, 0.005f); assertEquals(0f, c.tilt, 0.001f)
        assertNull("nhập nhầm số", Calibration.solve(who.aim(-0.9, 0.0, 2.5, 0.0, r), who.aim(0.9, 0.0, 2.5, 0.0, r), 6f, 1.6f))
    }

    @Test fun shakyHandIsRejected() {
        val s = Steady(); var res: Steady.Result? = null; var t = 1L; val r = Random(2)
        while (res == null) { res = s.add(rot(rad(2.0) * gauss(r), 0.0), t); t += 20_000_000 }
        assertFalse(res.steady)
    }
}
