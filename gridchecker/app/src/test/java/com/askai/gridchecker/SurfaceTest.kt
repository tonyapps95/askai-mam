package com.askai.gridchecker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SurfaceTest {
    private fun wall(vararg p: Pair<Float, Float>) = Surface("Tường", true, V3(0f, 0f, -3f), V3(1f, 0f, 0f), UP, p.toList())
    private val c = CellSize(0.5, 0.5)

    @Test fun cellsFillScannedAreaAndStayPut() {
        val small = wall(0f to 0f, 1f to 0f, 1f to 1f, 0f to 1f).cells(c)
        assertEquals(4, small.size)
        // Quét lan sang trái: ô cũ giữ nguyên chỗ, chỉ thêm ô mới
        val grown = wall(-1f to 0f, 1f to 0f, 1f to 1f, -1f to 1f).cells(c)
        assertEquals(8, grown.size); assertTrue(grown.containsAll(small))
    }

    @Test fun aim() {
        for (s in listOf(wall(0f to 0f, 1f to 0f, 1f to 1f, 0f to 1f), wall(0f to 1f, 1f to 1f, 1f to 0f, 0f to 0f))) {
            assertNotNull(s.aimed(Ray(V3(0.5f, 0.5f, 0f), V3(0f, 0f, -1f))))
            assertNull(s.aimed(Ray(V3(2f, 0.5f, 0f), V3(0f, 0f, -1f))))
        }
    }

    @Test fun tinyPiecesAreGrouped() {
        val g = CellSize(0.1, 0.1).fit(8.0, 3.0)
        assertTrue(8.0 / g.w * 3.0 / g.h <= CellSize.MAX_CELLS)
        assertEquals(CellSize(0.7, 0.77), CellSize(0.7, 0.77).fit(3.6, 2.7))
    }
}
