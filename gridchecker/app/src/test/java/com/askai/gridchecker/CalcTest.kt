package com.askai.gridchecker

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class CalcTest {
    private fun tile(w: Double, h: Double, spare: Int = 0) = Material(Kind.TILE, w, h, spare)

    @Test fun exactFit() = assertEquals(9, Calc.tiles(Wall("", 2.1, 2.31), 0.70, 0.77))

    @Test fun offcutsAreReused() {
        // 1 cột nguyên (3) + 3 mảnh rộng 0,3 (2 mảnh/miếng → 2) + mảnh trên + góc
        assertEquals(3 + 2 + 1 + 1, Calc.tiles(Wall("", 1.0, 2.4), 0.70, 0.77))
    }

    @Test fun areaAloneWouldBeTooFew() {
        val w = Wall("", 1.0, 2.4)
        assertTrue(Calc.tiles(w, 0.7, 0.77) > w.net / (0.7 * 0.77))
    }

    @Test fun doorRemovesOnlyWholeCells() {
        val door = Opening(1.0, 0.0, 1.0, 2.0)
        assertEquals(12 - 2, Calc.tiles(Wall("", 4.0, 3.0, listOf(door)), 1.0, 1.0))
        assertEquals(12, Calc.tiles(Wall("", 4.0, 3.0, listOf(door.copy(x = 1.5))), 1.0, 1.0))
    }

    @Test fun spareAndCost() {
        val r = Calc.result(listOf(Wall("", 4.0, 2.5)), Material(Kind.TILE, 50.0, 50.0, 10, 15000))
        assertEquals(40, r.base); assertEquals(44, r.buy); assertEquals(660000L, r.cost)
    }

    @Test fun rolls() {
        // 4 m / 0,53 = 8 dải, mỗi dải 2,8 m, cuộn 10 m cắt được 3 dải → 3 cuộn
        assertEquals(3 to false, Calc.rolls(listOf(Wall("", 4.0, 2.7)), 0.53, 10.0))
        // Tường cao hơn cuộn thì nối
        assertTrue(Calc.rolls(listOf(Wall("", 0.5, 12.0)), 0.53, 10.0).second)
    }

    @Test fun rollDoorLeavesOnlyTopStrip() {
        val w = Wall("", 1.0, 2.9, listOf(Opening(0.0, 0.0, 1.0, 2.0)))
        // 2 dải ngắn 1,0 m thay vì 2 dải 3 m
        assertEquals(1 to false, Calc.rolls(listOf(w), 0.5, 2.0))
    }

    @Test fun overlappingOpeningsCountOnce() {
        val w = Wall("", 4.0, 3.0, listOf(Opening(0.0, 0.0, 1.0, 2.0), Opening(0.5, 0.0, 1.0, 2.0), Opening(3.5, 0.0, 2.0, 1.0)))
        assertEquals(12.0 - 3.0 - 0.5, w.net, 1e-9)
    }

    /** Số miếng luôn đủ diện tích và không bao giờ vượt cách đếm ô thô. */
    @Test fun neverShort() {
        val rnd = Random(7)
        repeat(3000) {
            val w = Wall("", rnd.nextDouble(0.3, 8.0), rnd.nextDouble(0.3, 4.0))
            val pw = rnd.nextDouble(0.1, 1.2); val ph = rnd.nextDouble(0.1, 1.2)
            val n = Calc.tiles(w, pw, ph)
            val g = Calc.grid(w, pw, ph)
            assertTrue(n * pw * ph >= w.gross - 0.02)
            assertTrue(n <= g.cols * g.rows)
        }
    }

    @Test fun jsonAndNumbers() {
        val w = Wall("Phòng khách", 3.5, 2.7, listOf(Opening(1.0, 0.0, 0.9, 2.1)))
        assertEquals(w, Wall.fromJson(JSONObject(w.toJson().toString())))
        assertEquals(2.5, Fmt.parse("2,5")!!, 0.0)
        assertEquals(2.5, Fmt.parse("2.5")!!, 0.0)
        assertEquals(null, Fmt.parse(""))
        assertEquals("1,00 m · 1,09 yd", Fmt.both(1.0))
        assertEquals("70", Fmt.input(70.0)); assertEquals("0,53", Fmt.input(0.53))
        assertFalse(Fmt.money(15000).contains(","))
    }
}
