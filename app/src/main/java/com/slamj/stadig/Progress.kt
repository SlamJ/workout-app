package com.slamj.stadig

import org.json.JSONArray
import org.json.JSONObject

enum class Feel(val label: String) { EASY("Easy"), GOOD("Just right"), HARD("Hard"), HURT("It hurt") }

/** Where you are on a ladder. [tops] counts good sessions at the most a step asks for, [misses] sessions below the target. */
data class Place(val step: String, val target: Int, val tops: Int = 0, val misses: Int = 0, val day: Long = 0)

data class Entry(val ladder: String, val step: String, val target: Int, val done: List<Int>, val feel: Feel)
data class Session(val id: Long, val day: Long, val yoga: Boolean, val finished: Boolean, val entries: List<Entry>)
data class Check(val day: Long, val test: String, val value: Int)

data class Walk(val day: Long, val minutes: Int, val steps: Int)

data class Data(
    val started: Boolean = false, val sets: Int = 2, val days: Set<Int> = daysFor(3), val voice: Boolean = true,
    val places: Map<String, Place> = emptyMap(), val log: List<Session> = emptyList(), val checks: List<Check> = emptyList(),
    val walks: List<Walk> = emptyList(), val walkGoal: Int = 150,
    /** Minutes after midnight, or -1 for no reminder. */
    val reminder: Int = -1,
    val band: Boolean = false, val avoid: Set<Avoid> = emptySet(), val paused: Set<String> = emptySet(),
    /** Osteoporosis: a careful choice of exercises, with progress of its own. */
    val careful: Boolean = false,
) {
    /** Sessions a week: one on each of the [days] you picked, 1 for Monday to 7 for Sunday. */
    val goal get() = days.size
}

/** Days that leave room to rest between two strength days. */
fun daysFor(n: Int): Set<Int> = when (n.coerceIn(1, 7)) { 1 -> setOf(1); 2 -> setOf(1, 4); 3 -> setOf(1, 3, 5); 4 -> setOf(1, 2, 4, 5); 5 -> setOf(1, 2, 3, 5, 6); 6 -> (1..6).toSet(); else -> (1..7).toSet() }

/** 1 for Monday to 7 for Sunday. */
fun weekday(day: Long) = Math.floorMod(day + 3, 7L).toInt() + 1

/** The first training day from this day on. */
fun trainingDay(days: Set<Int>, from: Long) = (from..from + 6).first { weekday(it) in days }

/**
 * How many days a week suit you: three to begin with, which is two strength days and one for yoga.
 * After four full weeks it looks at what you really did. The week you began in was not a full one.
 */
fun suggestedDays(log: List<Session>, today: Long): Int {
    val first = log.firstOrNull() ?: return 3
    val weeks = (1..4).map { week(today) - it }
    if (weeks.last() <= week(first.day)) return 3
    val did = log.filter { week(it.day) in weeks }.distinctBy { it.day }.size
    return if (did >= 12) 4 else if (did <= 8) 2 else 3
}

/** Whether a training day earlier this week passed without a session to make up for it. */
fun behind(d: Data, today: Long): Boolean {
    val first = d.log.firstOrNull()?.day ?: return false
    val due = (maxOf(first, today - weekday(today) + 1) until today).count { weekday(it) in d.days }
    return due > thisWeek(d.log, today)
}

fun start(l: Ladder, step: Int = 0) = Place(l.steps[step].id, l.steps[step].lo)
fun Data.place(l: Ladder): Place {
    places[l.key]?.let { return it }
    // The careful version begins where you were, or at the nearest easier exercise it has.
    val p = places[l.id] ?: return start(l)
    if (l.steps.any { it.id == p.step }) return p
    val all = LADDERS.first { it.id == l.id }
    return start(l, l.steps.indexOfLast { all.index(it.id) < all.index(p.step) }.coerceAtLeast(0))
}

/** With a band, pulling takes the place of the upper back exercises without one. */
fun Data.strength() = (if (careful) CAREFUL_STRENGTH else STRENGTH).filter { if (band) it.id != "back" else !it.band }

fun Data.yoga() = if (careful) CAREFUL_YOGA else YOGA
/** The careful version has no tests that bend you down or get you to the floor without support. */
fun Data.tests() = if (careful) TESTS.filter { it.id == "chair" || it.id == "leg" } else TESTS

fun Data.allowed(id: String) = !(careful && id in NOT_CAREFUL) && id !in paused && avoid.none { id in it.ids }

/** What you do on a ladder today. [swap] is an easier exercise that stands in and has its own progress, so yours waits for you. */
data class Planned(val ladder: Ladder, val place: Place, val swap: Boolean = false) { val step get() = ladder.steps[ladder.index(place.step)] }

private const val SWAP = "/swap"
fun Planned.key() = ladder.key + if (swap) SWAP else ""

/** Null when nothing on the ladder is allowed right now. */
fun Data.planned(l: Ladder, today: Long): Planned? {
    val p = afterBreak(l, place(l), today)
    return if (allowed(p.step)) Planned(l, p) else easier(l, p.step, today)
}

/** The nearest easier exercise that is allowed. */
fun Data.easier(l: Ladder, than: String, today: Long): Planned? {
    val i = (l.index(than) - 1 downTo 0).firstOrNull { allowed(l.steps[it].id) } ?: return null
    val old = places[l.key + SWAP]?.let { afterBreak(l, it, today) }
    if (old != null && l.index(old.step) <= i && allowed(old.step)) return Planned(l, old, true)
    return l.steps[i].let { Planned(l, Place(it.id, round(it, (it.lo + it.hi) / 2)), true) }
}

/** Like [next], but never up to an exercise that is paused, or past the one a swap stands in for. */
fun Data.after(p: Planned, done: List<Int>, feel: Feel, today: Long): Pair<Place, String> {
    val l = p.ladder; val r = next(l, p.place, done, feel, today); val to = l.index(r.first.step)
    val up = to > l.index(p.place.step)
    if (!up || allowed(l.steps[to].id) && (!p.swap || to < l.index(place(l).step))) return r
    return Place(p.step.id, p.step.hi, 0, 0, today) to "Same again next time: ${p.step.amount(p.step.hi)}. ${l.steps[to].name} waits for you."
}

/** After a break you start a bit lower: from three weeks 20% less, from six weeks one step easier.
 * Not sooner: strength lasts about that long, and with one strength day a week calves and getting up come only every 14 days. */
fun afterBreak(l: Ladder, p: Place, today: Long): Place {
    if (p.day == 0L || today - p.day < 21) return p
    val i = l.index(p.step)
    if (today - p.day >= 42 && i > 0) return start(l, i - 1).copy(day = p.day)
    val s = l.steps[i]
    return p.copy(target = round(s, p.target * 8 / 10).coerceAtLeast(minOf(p.target, s.lo)), tops = 0, misses = 0)
}

private fun round(s: Step, n: Int) = maxOf(n / s.unit * s.unit, s.unit)

/** The heart of the app: what you do next time, from what you did today, and a sentence that says so. */
fun next(l: Ladder, p: Place, done: List<Int>, feel: Feel, today: Long): Pair<Place, String> {
    val i = l.index(p.step); val s = l.steps[i]
    val least = done.minOrNull() ?: 0
    fun stay(target: Int, tops: Int = 0, misses: Int = 0) = Place(s.id, target, tops, misses, today)
    fun move(to: Int, target: Int = l.steps[to].lo) = Place(l.steps[to].id, target, 0, 0, today)
    val up = l.steps.getOrNull(i + 1)

    if (feel == Feel.HURT) {
        val care = " If it hurts again, leave it out and ask a doctor or physio."
        return if (i > 0) move(i - 1) to "Next time the easier ${l.steps[i - 1].name}.$care"
        else round(s, minOf(least, p.target) / 2).let { stay(it) to "Next time only ${s.amount(it)}.$care" }
    }
    if (least < p.target) {
        if (p.misses == 0) return stay(p.target, misses = 1) to "Same again next time: ${s.amount(p.target)}."
        if (p.target <= s.lo && i > 0) return l.steps[i - 1].let { move(i - 1, round(it, (it.lo + it.hi) / 2)) to "Back to ${it.name} for a while to build strength." }
        val t = round(s, minOf(maxOf(least, p.target / 2), p.target - s.unit))
        return stay(t) to "A bit less next time: ${s.amount(t)}."
    }
    if (least >= s.hi) {
        if (up == null) return stay(s.hi) to "You are at the top of this ladder. Keep it."
        if (feel == Feel.HARD) return stay(s.hi, tops = p.tops) to "Same again until it feels good, then ${up.name}."
        if (feel == Feel.EASY || p.tops >= 1) return move(i + 1) to "New step! Next time: ${up.name}, ${up.amount(up.lo)}."
        return stay(s.hi, tops = 1) to "Once more like this and you move on to ${up.name}."
    }
    val more = when (feel) { Feel.EASY -> 2; Feel.GOOD -> 1; else -> 0 } * s.unit
    val t = minOf(s.hi, maxOf(least, p.target) + more)
    return stay(t) to if (t > p.target) "Next time: ${s.amount(t)}." else "Same again next time: ${s.amount(t)}."
}

/**
 * Strength and yoga take turns, and there is always a day between two strength days.
 * With fewer than four sessions a week, strength comes first until it had its two days.
 */
fun yogaNext(log: List<Session>, today: Long, goal: Int = 4): Boolean {
    val last = log.lastOrNull() ?: return false
    val half = !last.finished && last.day == today
    if (half) return last.yoga
    val strength = log.lastOrNull { !it.yoga } ?: return false
    if (today - strength.day < 2) return true
    if (goal < 4 && log.count { !it.yoga && week(it.day) == week(today) } < 2) return false
    return !last.yoga
}

/** Calves and getting up take turns. What you already did in an unfinished session today is left out. */
fun strengthToday(d: Data, today: Long): List<Planned> {
    val log = d.log
    val open = log.lastOrNull { !it.yoga }?.takeIf { !it.finished && it.day == today }
    val before = log.count { !it.yoga } - if (open != null) 1 else 0
    val out = if (before % 2 == 0) "floor" else "calves"
    val did = open?.entries?.map { it.ladder }.orEmpty()
    return d.strength().filter { it.id != out && it.id !in did }.mapNotNull { d.planned(it, today) }
}

const val SHORT = 10

/** What fits in ten minutes, one round each, beginning with what you did longest ago. */
fun shortStrength(d: Data, today: Long): List<Planned> {
    val all = d.strength()
    val last = all.associate { l -> l.id to (d.log.lastOrNull { s -> s.entries.any { it.ladder == l.id } }?.day ?: 0L) }
    val picked = mutableListOf<Planned>()
    all.sortedBy { last[it.id] }.mapNotNull { d.planned(it, today) }.forEach { if (strengthMinutes(picked + it, 1, true) <= SHORT) picked += it }
    return picked.sortedBy { all.indexOf(it.ladder) }
}

fun warmUp(d: Data, short: Boolean) = WARM_UP.filter { d.allowed(it.id) }.take(if (short) 2 else WARM_UP.size)
fun coolDown(d: Data, short: Boolean) = if (short) emptyList() else COOL_DOWN.filter { d.allowed(it.id) }
const val WARM = 30
const val STRETCH = 30
fun rest(short: Boolean) = if (short) 30 else REST

/** The poses of a level that are allowed. The short version keeps the beginning and the end and thins out the rest. */
fun yogaPoses(d: Data, s: Step, hold: Int, short: Boolean): List<Pose> {
    val l = s.poses.filter { d.allowed(it.id) }.toMutableList(); var i = 1
    while (short && l.size > 3 && yogaMinutes(l, hold) > SHORT) { if (i >= l.size - 2) i = 1; l.removeAt(i++) }
    return l
}

/** On the days you picked, unless you have already trained. */
fun remind(d: Data, today: Long) = d.started && weekday(today) in d.days && d.log.none { it.day == today }

fun walked(d: Data, week: Long) = d.walks.filter { week(it.day) == week }.sumOf { it.minutes }

/** The phone only says how many steps there were since it was switched on. This adds up those of one walk. */
class StepSum(var total: Int = 0, var last: Long = -1) {
    fun add(count: Long) { if (last >= 0) total += (if (count >= last) count - last else count).toInt(); last = count }
}

/** Epoch day 0 was a Thursday. */
fun week(day: Long) = Math.floorDiv(day + 3, 7L)

fun thisWeek(log: List<Session>, today: Long) = log.count { week(it.day) == week(today) }

/** Weeks in a row that reached the goal. This week counts once it is reached, and does not break the row before that. */
fun weeksInARow(log: List<Session>, goal: Int, today: Long): Int {
    val per = log.groupingBy { week(it.day) }.eachCount()
    var w = week(today); var n = 0
    if ((per[w] ?: 0) >= goal) n++
    while ((per[--w] ?: 0) >= goal) n++
    return n
}

fun strengthMinutes(plan: List<Planned>, sets: Int, short: Boolean): Int {
    val work = plan.sumOf { val s = it.step; sets * (it.place.target * (if (s.seconds) 1 else 4) * (if (s.sides) 2 else 1) + rest(short) + 10) }
    return (work + if (short) 2 * (WARM + 6) else WARM_UP.size * (WARM + 6) + COOL_DOWN.sumOf { (STRETCH + 6) * if (it.sides) 2 else 1 }).let { (it + 59) / 60 }
}

fun yogaMinutes(poses: List<Pose>, hold: Int) = (poses.sumOf { (hold * it.times + 6) * if (it.sides) 2 else 1 } + 59) / 60

const val REST = 60

fun Data.toJson(): String = JSONObject().apply {
    put("app", "stadig"); put("started", started); put("sets", sets); put("goal", goal); put("days", JSONArray(days.sorted())); put("voice", voice)
    put("walkGoal", walkGoal); put("reminder", reminder); put("band", band); put("careful", careful); put("avoid", JSONArray(avoid.map { it.name })); put("paused", JSONArray(paused.toList()))
    put("walks", JSONArray(walks.map { JSONObject().put("day", it.day).put("minutes", it.minutes).put("steps", it.steps) }))
    put("places", JSONObject().also { o -> places.forEach { (k, p) -> o.put(k, JSONObject().put("step", p.step).put("target", p.target).put("tops", p.tops).put("misses", p.misses).put("day", p.day)) } })
    put("log", JSONArray(log.map { s ->
        JSONObject().put("id", s.id).put("day", s.day).put("yoga", s.yoga).put("finished", s.finished).put("entries", JSONArray(s.entries.map { e ->
            JSONObject().put("ladder", e.ladder).put("step", e.step).put("target", e.target).put("done", JSONArray(e.done)).put("feel", e.feel.name)
        }))
    }))
    put("checks", JSONArray(checks.map { JSONObject().put("day", it.day).put("test", it.test).put("value", it.value) }))
}.toString()

private fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }

private fun JSONArray?.words() = if (this == null) emptyList() else (0 until length()).map { getString(it) }

private fun JSONArray?.numbers() = if (this == null) emptyList() else (0 until length()).map { getInt(it) }

/** Throws when the text is not a copy made by this app. The opt values are newer than the first version, whose files do not have them. */
fun readData(text: String): Data {
    val o = JSONObject(text)
    require(o.getString("app") == "stadig")
    val places = o.getJSONObject("places")
    return Data(
        o.getBoolean("started"), o.getInt("sets").coerceIn(1, 4), o.optJSONArray("days").numbers().filter { it in 1..7 }.toSet().ifEmpty { daysFor(o.getInt("goal")) }, o.getBoolean("voice"),
        (LADDERS + CAREFUL_STRENGTH + CAREFUL_YOGA).flatMap { l -> listOf(l.key to l, l.key + SWAP to l) }.filter { places.has(it.first) }.associate { (key, l) ->
            val p = places.getJSONObject(key); val step = p.getString("step")
            key to if (l.steps.none { it.id == step }) start(l) else Place(step, p.getInt("target").coerceAtLeast(1), p.getInt("tops"), p.getInt("misses"), p.getLong("day"))
        },
        o.getJSONArray("log").objects().map { s ->
            Session(s.getLong("id"), s.getLong("day"), s.getBoolean("yoga"), s.getBoolean("finished"), s.getJSONArray("entries").objects().map { e ->
                val done = e.getJSONArray("done")
                Entry(e.getString("ladder"), e.getString("step"), e.getInt("target"), (0 until done.length()).map { done.getInt(it) }, Feel.valueOf(e.getString("feel")))
            })
        },
        o.getJSONArray("checks").objects().map { Check(it.getLong("day"), it.getString("test"), it.getInt("value")) },
        o.optJSONArray("walks")?.objects().orEmpty().map { Walk(it.getLong("day"), it.getInt("minutes"), it.getInt("steps")) },
        o.optInt("walkGoal", 150), o.optInt("reminder", -1).coerceIn(-1, 1439), o.optBoolean("band"),
        o.optJSONArray("avoid").words().mapNotNull { w -> Avoid.entries.find { it.name == w } }.toSet(), o.optJSONArray("paused").words().toSet(), o.optBoolean("careful"),
    )
}
