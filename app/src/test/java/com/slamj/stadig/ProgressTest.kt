package com.slamj.stadig

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class ProgressTest {
    private val legs = STRENGTH[0]
    private fun go(p: Place, n: Int, f: Feel = Feel.GOOD, day: Long = 100) = next(legs, p, listOf(n, n), f, day).first

    @Test fun everyStepHasAPicture() {
        val figures = readFigures(File("src/main/assets/figures.txt").readText())
        val ids = STRENGTH.flatMap { l -> l.steps.map { it.id } } - "slow-push-up" + YOGA.steps.flatMap { s -> s.poses.map { it.id } } + (WARM_UP + COOL_DOWN).map { it.id } + TESTS.map { it.figure }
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
        assertEquals(15, afterBreak(legs, p, 120).target)
        assertEquals(12, afterBreak(legs, p, 121).target)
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

    @Test fun strengthComesFirstInAShortWeek() { // day 4 is a Monday
        assertTrue("a day of rest", yogaNext(listOf(s(4, false)), 5, 2))
        assertFalse(yogaNext(listOf(s(4, false)), 6, 3)); assertTrue(yogaNext(listOf(s(4, false)), 6, 4))
        assertTrue(yogaNext(listOf(s(4, false), s(6, false)), 8, 3))
        assertFalse("a new week", yogaNext(listOf(s(4, false), s(6, false)), 11, 2))
    }

    @Test fun oneStrengthDayAWeekIsNoBreak() {
        // Calves and getting up then come every 14 days.
        assertEquals(12, afterBreak(legs, Place("squat", 12, day = 100), 114).target)
    }

    @Test fun anUnfinishedSessionGoesOn() {
        val log = listOf(s(10, false, false, "legs", "push"))
        assertFalse(yogaNext(log, 10))
        assertEquals(listOf("hips", "back", "core", "balance", "calves"), strengthToday(Data(log = log), 10).map { it.ladder.id })
        assertTrue(strengthToday(Data(log = log), 12).any { it.ladder.id == "floor" })
    }

    @Test fun readsFilesOfTheFirstVersion() {
        val old = """{"app":"stadig","started":true,"sets":2,"goal":4,"voice":true,"places":{"legs":{"step":"squat","target":12,"tops":1,"misses":0,"day":99}},"log":[],"checks":[]}"""
        assertEquals(Data(started = true, days = setOf(1, 2, 4, 5), places = mapOf("legs" to Place("squat", 12, 1, 0, 99))), readData(old))
    }

    @Test fun avoidNamesRealExercises() {
        val ids = STRENGTH.flatMap { l -> l.steps.map { it.id } } + YOGA.steps.flatMap { s -> s.poses.map { it.id } } + (WARM_UP + COOL_DOWN).map { it.id }
        assertEquals(emptyList<String>(), Avoid.entries.flatMap { a -> a.ids.filter { it !in ids } })
    }

    @Test fun swapsKeepYourPlace() {
        val d = Data(places = mapOf("legs" to Place("split-squat", 9, day = 100)), avoid = setOf(Avoid.KNEES))
        val p = d.planned(legs, 101)!!
        assertEquals("chair-squat", p.place.step); assertTrue(p.swap); assertEquals("legs/swap", p.key())
        // At the top of the easier one it stays there, and does not climb back to what is switched off.
        assertEquals(Place("chair-squat", 15, day = 101), d.after(p.copy(place = Place("chair-squat", 15, 1)), listOf(15), Feel.EASY, 101).first)
        assertEquals("split-squat", d.copy(avoid = emptySet()).planned(legs, 101)!!.place.step)
        // One pause goes to the step below, and a swap never climbs past the paused one.
        val one = Data(places = mapOf("legs" to Place("split-squat", 9, day = 100)), paused = setOf("split-squat")); val s = one.planned(legs, 101)!!
        assertEquals("squat", s.place.step)
        assertEquals("squat", one.after(s.copy(place = Place("squat", 20, 1)), listOf(20), Feel.EASY, 101).first.step)
        assertNull(Data(paused = setOf("chair-squat")).planned(legs, 101))
        // Not up into a paused step from your own place either.
        assertEquals("chair-squat", Data(paused = setOf("squat")).after(Planned(legs, Place("chair-squat", 15, 1)), listOf(15), Feel.EASY, 101).first.step)
    }

    @Test fun carefulLeavesOutWhatBendsOrTwists() {
        val all = STRENGTH.flatMap { l -> l.steps.map { it.id } } + YOGA.steps.flatMap { s -> s.poses.map { it.id } } + (WARM_UP + COOL_DOWN).map { it.id }
        assertEquals("names real exercises", emptyList<String>(), NOT_CAREFUL.filter { it !in all })
        assertTrue(NOT_CAREFUL.containsAll(Avoid.BENDING.ids.toList()))
        for (band in listOf(false, true)) {
            val d = Data(careful = true, band = band)
            val used = d.strength().flatMap { l -> l.steps.map { it.id } } + d.yoga().steps.flatMap { s -> s.poses.map { it.id } } + (warmUp(d, false) + coolDown(d, false)).map { it.id }
            assertEquals(emptyList<String>(), used.filter { it in NOT_CAREFUL })
            assertTrue(d.strength().all { it.steps.size >= 2 })
        }
        val d = Data(careful = true); assertEquals(YOGA.steps.map { it.id }, d.yoga().steps.map { it.id }); assertEquals(2, d.tests().size)
        d.yoga().steps.forEach { l -> for (h in 20..45 step 5) { val p = yogaPoses(d, l, h, true); assertTrue(p.size >= 3); assertTrue("${l.id} $h", yogaMinutes(p, h) <= SHORT) } }
        // It climbs to its own top and never beyond.
        d.strength().forEach { l ->
            var p = start(l); repeat(400) { p = next(l, p, listOf(p.target, p.target), Feel.EASY, 1L + it).first }
            assertEquals(l.steps.last().id, p.step); assertTrue(p.step !in NOT_CAREFUL)
        }
    }

    @Test fun carefulKeepsItsOwnProgress() {
        val mine = Place("one-leg-sit", 5, day = 100); val d = Data(places = mapOf("legs" to mine, "push" to Place("push-up", 9, day = 100)), careful = true)
        val l = d.strength().first { it.id == "legs" }; val p = d.planned(l, 101)!!
        assertEquals(Place("reverse-lunge", 6), p.place); assertFalse(p.swap); assertEquals("legs/careful", p.key())
        assertEquals(9, d.place(d.strength().first { it.id == "push" }).target)
        val saved = readData(d.copy(places = d.places + (p.key() to Place("squat", 12, day = 101))).toJson())
        assertEquals("squat", saved.place(l).step); assertEquals(mine, saved.copy(careful = false).place(legs))
    }

    @Test fun bandTakesThePlaceOfBack() {
        assertTrue(Data().strength().none { it.band })
        assertEquals(listOf("pull"), Data(band = true).strength().map { it.id }.filter { it == "back" || it == "pull" })
    }

    @Test fun shortSessionsFit() {
        val hard = Data(places = LADDERS.associate { l -> l.id to Place(l.steps.last().id, l.steps.last().hi, day = 100) })
        for (d in listOf(Data(), hard, hard.copy(avoid = Avoid.entries.toSet()))) {
            val s = shortStrength(d, 101); assertTrue(s.size >= 2); assertTrue(strengthMinutes(s, 1, true) <= SHORT)
            YOGA.steps.forEach { l -> for (h in 20..45 step 5) { val p = yogaPoses(d, l, h, true); assertTrue(p.size >= 3); assertTrue("${l.id} $h", yogaMinutes(p, h) <= SHORT); assertEquals(l.poses.last(), p.last()) } }
        }
        // What was done longest ago comes first.
        val log = listOf(s(99, false, true, "legs", "push", "hips"))
        assertTrue(shortStrength(Data(log = log), 101).map { it.ladder.id }.containsAll(listOf("back", "core", "balance", "calves", "floor")))
    }

    @Test fun remindsOnYourDays() {
        val d = Data(started = true, days = setOf(1, 3, 5)) // day 4 is a Monday
        assertEquals(listOf(4L, 6L, 8L), (4L..10L).filter { remind(d, it) })
        assertFalse(remind(d.copy(started = false), 6))
        assertFalse("done today", remind(d.copy(log = listOf(s(6, false))), 6))
        assertTrue("yesterday does not matter", remind(d.copy(log = listOf(s(5, false))), 6))
        assertEquals(6, trainingDay(d.days, 5)); assertEquals(6, trainingDay(d.days, 6)); assertEquals(11, trainingDay(d.days, 9)); assertEquals(11, trainingDay(setOf(1), 5))
        for (n in 1..7) assertEquals(n, daysFor(n).size)
    }

    @Test fun suggestsWhatYouKeepUp() {
        fun weeks(vararg n: Int) = n.flatMapIndexed { w, k -> (0 until k).map { s(4L + 7 * w + it, false) } }
        val after = 4L + 7 * 5 // the first week is not counted
        assertEquals(3, suggestedDays(emptyList(), 4)); assertEquals("too early", 3, suggestedDays(weeks(3, 3, 3, 3), 4L + 7 * 4))
        assertEquals(4, suggestedDays(weeks(1, 3, 3, 3, 3), after)); assertEquals(3, suggestedDays(weeks(3, 3, 2, 3, 2), after))
        assertEquals(2, suggestedDays(weeks(3, 2, 2, 2, 2), after)); assertEquals("a long break", 2, suggestedDays(weeks(4), after))
    }

    @Test fun noticesAMissedDay() {
        val d = Data(days = setOf(1, 3, 5))
        assertFalse(behind(d, 9)); assertFalse("began on Friday", behind(d.copy(log = listOf(s(8, false))), 9))
        val old = s(1, false)
        assertFalse(behind(d.copy(log = listOf(old)), 4)); assertTrue(behind(d.copy(log = listOf(old)), 5))
        assertFalse("caught up", behind(d.copy(log = listOf(old, s(5, false))), 6))
    }

    @Test fun addsUpSteps() {
        val s = StepSum(); s.add(5000); assertEquals(0, s.total); s.add(5120); assertEquals(120, s.total)
        s.add(30); assertEquals("the phone was restarted", 150, s.total)
        assertEquals(170, StepSum(s.total, s.last).apply { add(50) }.total)
    }

    @Test fun weeks() {
        assertEquals(week(4), week(10)); assertNotEquals(week(3), week(4)) // day 4 was a Monday
        val log = listOf(4L, 5L, 11L, 12L).map { s(it, false) }
        assertEquals(2, weeksInARow(log, 2, 19)); assertEquals(2, weeksInARow(log, 2, 12)); assertEquals(0, weeksInARow(log, 2, 26))
    }

    @Test fun savesAndReads() {
        val d = Data(true, 3, setOf(2, 6, 7), false, mapOf("legs" to Place("squat", 12, 1, 0, 99)), listOf(Session(7, 99, false, true, listOf(Entry("legs", "squat", 11, listOf(11, 12), Feel.EASY)))), listOf(Check(99, "leg", 31)), listOf(Walk(99, 30, 3000)), 90, 480, true, setOf(Avoid.KNEELING), setOf("squat"), true)
        assertEquals(d, readData(d.toJson()))
        assertThrows(Exception::class.java) { readData("{}") }
    }
}
