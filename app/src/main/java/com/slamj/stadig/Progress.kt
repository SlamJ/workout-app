package com.slamj.stadig

import org.json.JSONArray
import org.json.JSONObject

enum class Feel(val label: String) { EASY("Easy"), GOOD("Just right"), HARD("Hard"), HURT("It hurt") }

/** Where you are on a ladder. [tops] counts good sessions at the most a step asks for, [misses] sessions below the target. */
data class Place(val step: String, val target: Int, val tops: Int = 0, val misses: Int = 0, val day: Long = 0)

data class Entry(val ladder: String, val step: String, val target: Int, val done: List<Int>, val feel: Feel)
data class Session(val id: Long, val day: Long, val yoga: Boolean, val finished: Boolean, val entries: List<Entry>)
data class Check(val day: Long, val test: String, val value: Int)

data class Data(
    val started: Boolean = false, val sets: Int = 2, val goal: Int = 4, val voice: Boolean = true,
    val places: Map<String, Place> = emptyMap(), val log: List<Session> = emptyList(), val checks: List<Check> = emptyList(),
)

fun start(l: Ladder, step: Int = 0) = Place(l.steps[step].id, l.steps[step].lo)
fun Data.place(l: Ladder) = places[l.id] ?: start(l)

/** After a break you start a bit lower: from two weeks 20% less, from six weeks one step easier. */
fun afterBreak(l: Ladder, p: Place, today: Long): Place {
    if (p.day == 0L || today - p.day < 14) return p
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

/** Strength and yoga take turns, and there is always a day between two strength days. */
fun yogaNext(log: List<Session>, today: Long): Boolean {
    val last = log.lastOrNull() ?: return false
    val half = !last.finished && last.day == today
    if (half) return last.yoga
    val strength = log.lastOrNull { !it.yoga } ?: return false
    return !last.yoga || today - strength.day < 2
}

/** Calves and getting up take turns. What you already did in an unfinished session today is left out. */
fun strengthToday(log: List<Session>, today: Long): List<Ladder> {
    val open = log.lastOrNull { !it.yoga }?.takeIf { !it.finished && it.day == today }
    val before = log.count { !it.yoga } - if (open != null) 1 else 0
    val out = if (before % 2 == 0) "floor" else "calves"
    val did = open?.entries?.map { it.ladder }.orEmpty()
    return STRENGTH.filter { it.id != out && it.id !in did }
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

fun strengthMinutes(d: Data, ladders: List<Ladder>, today: Long): Int {
    val work = ladders.sumOf { l ->
        val p = afterBreak(l, d.place(l), today); val s = l.steps[l.index(p.step)]
        d.sets * (p.target * (if (s.seconds) 1 else 4) * (if (s.sides) 2 else 1) + REST + 10)
    }
    return (work + WARM_UP.size * 35 + 59) / 60
}

fun yogaMinutes(s: Step, hold: Int) = (s.poses.sumOf { (hold * it.times + 6) * if (it.sides) 2 else 1 } + 59) / 60

const val REST = 60

fun Data.toJson(): String = JSONObject().apply {
    put("app", "stadig"); put("started", started); put("sets", sets); put("goal", goal); put("voice", voice)
    put("places", JSONObject().also { o -> places.forEach { (k, p) -> o.put(k, JSONObject().put("step", p.step).put("target", p.target).put("tops", p.tops).put("misses", p.misses).put("day", p.day)) } })
    put("log", JSONArray(log.map { s ->
        JSONObject().put("id", s.id).put("day", s.day).put("yoga", s.yoga).put("finished", s.finished).put("entries", JSONArray(s.entries.map { e ->
            JSONObject().put("ladder", e.ladder).put("step", e.step).put("target", e.target).put("done", JSONArray(e.done)).put("feel", e.feel.name)
        }))
    }))
    put("checks", JSONArray(checks.map { JSONObject().put("day", it.day).put("test", it.test).put("value", it.value) }))
}.toString()

private fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }

/** Throws when the text is not a copy made by this app. */
fun readData(text: String): Data {
    val o = JSONObject(text)
    require(o.getString("app") == "stadig")
    val places = o.getJSONObject("places")
    return Data(
        o.getBoolean("started"), o.getInt("sets").coerceIn(1, 4), o.getInt("goal").coerceIn(1, 7), o.getBoolean("voice"),
        LADDERS.filter { places.has(it.id) }.associate { l ->
            val p = places.getJSONObject(l.id); val step = p.getString("step")
            l.id to if (l.steps.none { it.id == step }) start(l) else Place(step, p.getInt("target").coerceAtLeast(1), p.getInt("tops"), p.getInt("misses"), p.getLong("day"))
        },
        o.getJSONArray("log").objects().map { s ->
            Session(s.getLong("id"), s.getLong("day"), s.getBoolean("yoga"), s.getBoolean("finished"), s.getJSONArray("entries").objects().map { e ->
                val done = e.getJSONArray("done")
                Entry(e.getString("ladder"), e.getString("step"), e.getInt("target"), (0 until done.length()).map { done.getInt(it) }, Feel.valueOf(e.getString("feel")))
            })
        },
        o.getJSONArray("checks").objects().map { Check(it.getLong("day"), it.getString("test"), it.getInt("value")) },
    )
}
