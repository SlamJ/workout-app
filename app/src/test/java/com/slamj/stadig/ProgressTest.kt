package com.slamj.stadig

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class ProgressTest {
    private val legs = STRENGTH[0]
    private fun go(p: Place, n: Int, f: Feel = Feel.GOOD, day: Long = 100) = next(legs, p, listOf(n, n), f, day).first

    @Test fun everyStepHasAPicture() {
        val figures = readFigures(File("src/main/assets/figures.txt").readText())
        val ids = STRENGTH.flatMap { l -> l.steps.map { it.id } } - "slow-push-up" + YOGA.steps.flatMap { s -> s.poses.map { it.id } } + WARM_UP.map { it.id } + TESTS.map { it.figure }
        assertEquals(emptyList<String>(), ids.filter { it !in figures })
        assertEquals("unused pictures", emptyList<String>(), figures.keys.filter { it !in ids })
        // Nobody sinks into the floor, in any picture or on the way between two.
        val low = figures.filter { it.value[0].view != "top" }.mapNotNull { (id, frames) ->
            val f = Figure(frames)
            (0L..8000L step 100).map { ms -> ms to Bounds().also { it.person(f.at(ms)) }.b }.minBy { it.second }.takeIf { it.second < -3.3f }?.let { "$id at ${it.first}: ${it.second}" }
        }
        assertEquals(emptyList<String>(), low)
    }

    @Test fun stepIdsAreUnique() = LADDERS.flatMap { l -> l.steps.map { it.id } }.let { assertEquals(it.size, it.toSet().size) }

    @Test fun climbsTheWholeLadder() {
        LADDERS.forEach { l ->
            var p = start(l); var n = 0
            while (p.step != l.steps.last().id && n < 400) { p = next(l, p, listOf(p.target, p.target), Feel.GOOD, 1L + n).first; n++ }
            assertEquals(l.steps.last().id, p.step)
        }
    }

    @Test fun addsByFeel() {
        val p = Place("squat", 10)
        assertEquals(12, go(p, 10, Feel.EASY).target)
        assertEquals(11, go(p, 10).target)
        assertEquals(10, go(p, 10, Feel.HARD).target)
        assertEquals(15, go(p, 14).target)
    }

    @Test fun moveUpNeedsTwoGoodSessions() {
        val once = go(Place("squat", 20), 20)
        assertEquals("squat", once.step)
        assertEquals("split-squat", go(once, 20).step)
        assertEquals("squat", go(once, 20, Feel.HARD).step)
    }

    @Test fun missesStepBackGently() {
        val once = go(Place("squat", 8), 5)
        assertEquals(Place("squat", 8, 0, 1, 100), once)
        assertEquals("chair-squat", go(once, 5).step)
        val first = go(go(Place("chair-squat", 8), 3), 3)
        assertEquals("chair-squat", first.step); assertEquals(4, first.target)
        assertTrue(go(go(Place("chair-squat", 1), 0), 0).target >= 1)
    }

    @Test fun painGoesDown() {
        assertEquals("chair-squat", go(Place("squat", 12), 12, Feel.HURT).step)
        assertEquals(4, go(Place("chair-squat", 8), 8, Feel.HURT).target)
    }

    @Test fun breaksLowerTheTarget() {
        val p = Place("squat", 15, day = 100)
        assertEquals(15, afterBreak(legs, p, 113).target)
        assertEquals(12, afterBreak(legs, p, 114).target)
        assertEquals("chair-squat", afterBreak(legs, p, 142).step)
        assertEquals(4, afterBreak(legs, Place("chair-squat", 4, day = 100), 150).target)
    }

    private fun s(day: Long, yoga: Boolean, finished: Boolean = true, vararg did: String) = Session(day, day, yoga, finished, did.map { Entry(it, "x", 1, listOf(1), Feel.GOOD) })

    @Test fun strengthAndYogaTakeTurns() {
        assertFalse(yogaNext(emptyList(), 10))
        assertTrue(yogaNext(listOf(s(9, false)), 10))
        assertTrue(yogaNext(listOf(s(9, false)), 20))
        assertTrue(yogaNext(listOf(s(9, false), s(9, true)), 10))
        assertFalse(yogaNext(listOf(s(9, false), s(10, true)), 11))
        assertFalse(yogaNext(listOf(s(10, true)), 10))
    }

    @Test fun anUnfinishedSessionGoesOn() {
        val log = listOf(s(10, false, false, "legs", "push"))
        assertFalse(yogaNext(log, 10))
        assertEquals(listOf("hips", "back", "core", "balance", "calves"), strengthToday(log, 10).map { it.id })
        assertTrue(strengthToday(log, 12).any { it.id == "floor" })
    }

    @Test fun weeks() {
        assertEquals(week(4), week(10)); assertNotEquals(week(3), week(4)) // day 4 was a Monday
        val log = listOf(4L, 5L, 11L, 12L).map { s(it, false) }
        assertEquals(2, weeksInARow(log, 2, 19)); assertEquals(2, weeksInARow(log, 2, 12)); assertEquals(0, weeksInARow(log, 2, 26))
    }

    @Test fun savesAndReads() {
        val d = Data(true, 3, 5, false, mapOf("legs" to Place("squat", 12, 1, 0, 99)), listOf(Session(7, 99, false, true, listOf(Entry("legs", "squat", 11, listOf(11, 12), Feel.EASY)))), listOf(Check(99, "leg", 31)))
        assertEquals(d, readData(d.toJson()))
        assertThrows(Exception::class.java) { readData("{}") }
    }
}
