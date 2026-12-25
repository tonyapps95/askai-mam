package com.askai.gridchecker

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Giả lập một người đứng cách tường 2,5 m, đi lại một chút giữa các lần ngắm. */
class WallFlowTest {
    private val floor = -1.4f
    private fun look(from: V3, at: V3) = Ray(from, (at - from).unit())

    private fun measured(): WallFlow {
        val f = WallFlow().apply { step = Step.CORNER_A }
        f.a = f.target(look(V3(0f, 0f, 0f), V3(-2f, floor, -2.5f)), floor); f.step = Step.CORNER_B
        f.b = f.target(look(V3(0.4f, 0.1f, 0.2f), V3(1.6f, floor, -2.5f)), floor); f.step = Step.HEIGHT
        assertTrue(f.mark(look(V3(0.1f, 0f, 0f), V3(0.3f, floor + 2.7f, -2.5f))))
        return f
    }

    @Test fun measuresWall() {
        val f = measured()
        assertEquals(3.6f, f.frame!!.width, 0.005f)
        assertEquals(2.7f, f.height, 0.005f)
        assertEquals(Step.DONE, f.step)
    }

    @Test fun measuresDoorAndSnapsToFloor() {
        val f = measured(); val eye = V3(0f, 0f, 0f)
        f.step = Step.OPEN_A
        assertTrue(f.mark(look(eye, V3(-1f, floor + 0.03f, -2.5f))))
        assertTrue(f.mark(look(eye, V3(-0.1f, floor + 2.1f, -2.5f))))
        val o = f.openings.single()
        assertEquals(1.0, o.x, 0.01); assertEquals(0.0, o.y, 0.0)
        assertEquals(0.9, o.w, 0.01); assertEquals(2.1, o.h, 0.01)
        f.undo(); assertTrue(f.openings.isEmpty()); assertEquals(Step.DONE, f.step)
        f.undo(); assertEquals(Step.HEIGHT, f.step)
        f.undo(); assertEquals(Step.CORNER_B, f.step); assertNull(f.b)
        f.undo(); assertEquals(Step.CORNER_A, f.step); assertNull(f.a)
    }

    @Test fun rejectsBadAims() {
        val f = WallFlow().apply { step = Step.CORNER_A }
        assertNull(f.target(look(V3(0f, 0f, 0f), V3(0f, 1f, -2f)), floor))      // nhìn lên trần
        assertNull(f.target(look(V3(0f, 0f, 0f), V3(0f, -0.05f, -2f)), floor))  // gần song song sàn
        val g = measured().apply { undo() }
        assertFalse(g.mark(look(V3(0f, 0f, 0f), V3(0f, floor, -2.5f))))         // cao 0 m
        assertFalse(g.mark(look(V3(0f, 0f, 0f), V3(0f, 0f, 2f))))               // quay lưng lại tường
    }

    @Test fun projection() {
        // Ống kính 90 độ, nhìn theo -z: ma trận theo cột
        val n = 0.1f; val far = 100f
        val vp = floatArrayOf(1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, (far + n) / (n - far), -1f, 0f, 0f, 2 * far * n / (n - far), 0f)
        val p = Projector(vp, 1000f, 1000f)
        assertArrayEquals(floatArrayOf(500f, 500f), p.point(V3(0f, 0f, -2f))!!, 0.01f)
        assertArrayEquals(floatArrayOf(1000f, 0f), p.point(V3(2f, 2f, -2f))!!, 0.01f)
        assertNull(p.point(V3(0f, 0f, 1f)))
        assertTrue(p.line(V3(0f, 0f, -2f), V3(1f, 0f, 3f))!!.all { it.isFinite() })
        assertNull(p.line(V3(0f, 0f, 1f), V3(1f, 0f, 3f)))
    }
}
