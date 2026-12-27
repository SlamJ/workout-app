package com.slamj.stadig

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlin.math.*

// Draws the pictures in assets/figures.txt. tools/figures.html draws them the same way, so change both.

class P(val x: Float, val y: Float) {
    fun plus(d: P, s: Float) = P(x + d.x * s, y + d.y * s)
}

class Frame(val view: String, val v: Map<String, FloatArray>) {
    fun n(k: String, d: Float) = v[k]?.get(0) ?: d
    fun p(k: String) = v[k]?.let { P(it[0], it[1]) }
}

fun readFigures(text: String): Map<String, List<Frame>> {
    val all = LinkedHashMap<String, MutableList<Frame>>()
    text.lineSequence().filter { it.isNotBlank() && it[0] != '#' }.forEach { line ->
        val words = line.trim().split(Regex(" +")); val list = all.getOrPut(words[0]) { mutableListOf() }
        var view = list.lastOrNull()?.view ?: "side"
        val v = HashMap(list.lastOrNull()?.v ?: emptyMap())
        words.drop(1).forEach { w ->
            val (k, x) = w.split("=")
            if (k == "view") view = x else v[k] = x.split(",").map { it.toFloat() }.toFloatArray()
        }
        list += Frame(view, v)
    }
    return all.mapValues { (_, l) -> l.map { f -> complete(f, l.flatMap { it.v.keys }.toSet()) } }
}

/** Gives every frame the same values, so that one can melt into the next. */
private fun complete(f: Frame, keys: Set<String>) = Frame(f.view, keys.associateWith { k ->
    f.v[k] ?: when (k) {
        "h2", "f2" -> f.v.getValue(k[0] + "1").let { floatArrayOf(it[0] + 2, it[1] + .6f) }
        "t2" -> f.v["t1"] ?: floatArrayOf(0f)
        "head" -> f.v.getValue("back")
        else -> floatArrayOf(if (k[0] in "kesu") 1f else 0f)
    }
})

fun mix(a: Frame, b: Frame, t: Float) = if (t <= 0) a else if (t >= 1) b else Frame(a.view, a.v.mapValues { (k, x) -> val y = b.v.getValue(k); FloatArray(x.size) { x[it] + (y[it] - x[it]) * t } })

interface Pen {
    fun circle(c: P, r: Float, color: Color)
    fun shape(points: List<P>, color: Color)
}

private val skin = Color(0xFFD9976F); private val skin2 = Color(0xFFB97A55)
private val top = Color(0xFFE2725B); private val top2 = Color(0xFFBC5743)
private val legs = Color(0xFF2F4858); private val legs2 = Color(0xFF1F323E)
private val hair = Color(0xFF4A2F27)
private val prop = Color(0xFFCDBFA8); private val propDark = Color(0xFFB5A68D); private val wallColor = Color(0xFFECE4D6)
private val bandColor = Color(0xFF7A5C9E)
val matColor = Color(0xFFA9C5B4)

private fun rad(a: Float) = a * PI.toFloat() / 180
private fun dir(a: Float) = P(sin(rad(a)), cos(rad(a)))

/** Finds the knee or elbow between [r] and the target [t]. Nearly straight limbs become straight. */
private fun bend(r: P, t: P, a: Float, b: Float, side: Float): Pair<P, P> {
    val dx = t.x - r.x; val dy = t.y - r.y; val full = max(hypot(dx, dy), .01f); val ux = dx / full; val uy = dy / full
    val d = full.coerceIn(abs(a - b) + .1f, a + b - .01f)
    val x = (a * a - b * b + d * d) / (2 * d)
    val h = sqrt(max(0f, a * a - x * x)) * side * ((.975f - d / (a + b)) / .1f).coerceIn(0f, 1f)
    return P(r.x + ux * x - uy * h, r.y + uy * x + ux * h) to P(r.x + ux * d, r.y + uy * d)
}

private fun Pen.cap(a: P, b: P, r: Float, q: Float, color: Color) {
    circle(a, r, color); circle(b, q, color)
    val d = hypot(b.x - a.x, b.y - a.y); if (d <= abs(r - q)) return
    val t = atan2(b.y - a.y, b.x - a.x); val o = acos((r - q) / d)
    fun on(c: P, w: Float, e: Float) = P(c.x + w * cos(e), c.y + w * sin(e))
    shape(listOf(on(a, r, t + o), on(b, q, t + o), on(b, q, t - o), on(a, r, t - o)), color)
}

private fun Pen.box(x: Float, y: Float, w: Float, h: Float, c: Color) = shape(listOf(P(x, y), P(x + w, y), P(x + w, y + h), P(x, y + h)), c)

fun Pen.props(f: Frame, right: Float) {
    if (f.n("wallback", 0f) > 0) box(5f, 0f, 90f, 113f, wallColor)
    f.p("chair")?.let { (x, s) ->
        box(x, 0f, 2f, 21f, propDark); box(x + 20, 0f, 2f, 21f, propDark); box(x - 1, 19f, 24f, 3f, prop)
        box(if (s < 0) x - 1 else x + 20.5f, 19f, 2.5f, 28f, prop)
    }
    f.v["wall"]?.let { box(it[0], 0f, 5f, 108f, prop) }
    f.p("counter")?.let { (x, h) -> box(x - 2, 0f, right - x + 2, h - 3, prop); box(x - 6, h - 3, right - x + 6, 3f, propDark) }
}
private operator fun P.component1() = x
private operator fun P.component2() = y

fun Pen.person(p: Frame) {
    val side = p.view == "side"; val back = p.n("back", 0f); val u = dir(back); val left = P(-u.y, u.x)
    val hip = p.p("hip")!!; val neck = hip.plus(u, 27f)
    val mid = hip.plus(u, 27 * .55f).plus(left, p.n("curve", 0f))
    val hw = if (side) 0f else 4.6f; val sw = if (side) 0f else 8.2f
    val hips = listOf(hip.plus(left, hw), hip.plus(left, -hw))
    val shoulders = neck.plus(u, -1f).let { listOf(it.plus(left, sw), it.plus(left, -sw)) }
    val far = P(2f, .6f)

    fun leg(i: Int, color: Color, foot: Color, edge: Color?) {
        val own = p.p("f$i"); val o = if (own == null) 1f else 0f; val root = hips[i - 1].plus(far, o)
        val sign = (if (side || i == 2) 1f else -1f) * p.n("k$i", 1f)
        val (knee, ankle) = bend(root, (own ?: p.p("f1")!!).plus(far, o), 23 * p.n("u$i", 1f), 22 * p.n("s$i", 1f), sign)
        val ta = p.n("t$i", if (own == null) p.n("t1", 0f) else 0f)
        val flat = abs(ta) < 20
        val toe = if (side) P(ankle.x + cos(rad(ta)) * 7, ankle.y - sin(rad(ta)) * 7 - if (flat || ta > 150) 1.4f else 0f) else {
            val dx = ankle.x - knee.x; val dy = ankle.y - knee.y; val q = max(hypot(dx, dy), .01f)
            val lying = p.view == "top" || abs(back) > 60 && p.p("f1")!!.x < 23 && hip.y < 25
            P(ankle.x + dx / q * 2 + if (lying) dx / q * 2 else if (i == 1) -3.4f else 3.4f, ankle.y + dy / q * 1.2f)
        }
        val calf = P(knee.x * .62f + ankle.x * .38f, knee.y * .62f + ankle.y * .38f)
        fun draw(e: Float, c: Color, f: Color) {
            cap(ankle, toe, 2.2f + e, 1.5f + e, f); if (side && flat) circle(P(ankle.x - 1.2f, ankle.y - .8f), 2 + e, f)
            cap(root, knee, 5.4f + e, 3.5f + e, c); cap(knee, calf, 3.5f + e, 3.3f + e, c); cap(calf, ankle, 3.3f + e, 2 + e, c)
        }
        if (edge != null) draw(.55f, edge, edge)
        draw(0f, color, foot)
    }

    val hands = arrayOfNulls<P>(2)
    fun arm(i: Int, color: Color, sleeve: Color, edge: Color?) {
        val own = p.p("h$i"); val o = if (own == null) 1f else 0f; val root = shoulders[i - 1].plus(far, o)
        val sign = (if (side || i == 1) -1f else 1f) * p.n("e$i", 1f)
        val (elbow, wrist) = bend(root, (own ?: p.p("h1")!!).plus(far, o), 15f * p.n("u${i + 2}", 1f), 15f * p.n("u${i + 2}", 1f), sign)
        val dx = wrist.x - elbow.x; val dy = wrist.y - elbow.y; val q = max(hypot(dx, dy), .01f)
        val hand = P(wrist.x + dx / q * 2.4f, wrist.y + dy / q * 2.4f)
        hands[i - 1] = wrist
        val m = P(root.x * .45f + elbow.x * .55f, root.y * .45f + elbow.y * .55f)
        fun draw(e: Float, c: Color, s: Color) {
            cap(root, elbow, 3.1f + e, 2.4f + e, c); cap(elbow, wrist, 2.4f + e, 1.6f + e, c)
            cap(wrist, hand, 1.8f + e, 1.5f + e, c); cap(root, m, 3.5f + e, 3.1f + e, s)
        }
        if (edge != null) draw(.55f, edge, edge)
        draw(0f, color, sleeve)
    }

    fun torso() {
        fun at(t: Float) = P((1 - t) * (1 - t) * hip.x + 2 * t * (1 - t) * mid.x + t * t * neck.x, (1 - t) * (1 - t) * hip.y + 2 * t * (1 - t) * mid.y + t * t * neck.y)
        val pi = PI.toFloat()
        if (side) {
            fun r(t: Float) = 5.7f - 1.2f * sin(min(1f, t * 2.2f) * pi) + if (t > .45f) 1.1f * sin((t - .45f) / .55f * pi * .8f) else 0f
            for (i in 0 until 14) cap(at(i / 14f), at((i + 1) / 14f), r(i / 14f), r((i + 1) / 14f), if (i < 2) legs else top)
        } else {
            listOf(0f to 8f, .35f to 7.4f, .7f to 9f, .95f to 10.4f).zipWithNext { (a, x), (b, y) ->
                val s = at(a); val e = at(b).plus(u, .4f)
                shape(listOf(s.plus(left, x), e.plus(left, y), e.plus(left, -y), s.plus(left, -x)), top)
            }
            cap(at(.95f).plus(left, 6.6f), at(.95f).plus(left, -6.6f), 3.6f, 3.6f, top)
            cap(hip.plus(left, 4f), hip.plus(left, -4f), 4.4f, 4.4f, legs)
        }
    }

    fun head() {
        val d = dir(p.n("head", back)); val f = P(d.y, -d.x); val c = neck.plus(d, 11f)
        fun at(x: Float, y: Float) = c.plus(f, x).plus(d, y)
        fun eye(x: Float, y: Float) = if (p.n("closed", 0f) > 0) cap(at(x - 1, y), at(x + 1, y), .35f, .35f, hair) else circle(at(x, y), .7f, hair)
        cap(neck.plus(d, -1f), neck.plus(d, 6f), 2.7f, 2.4f, skin)
        if (side) {
            circle(at(-1.2f, .9f), 6.3f, hair); circle(at(-6.6f, 2.5f), 2.6f, hair)
            circle(at(1.1f, -.7f), 5.3f, skin); circle(at(6.2f, -.9f), 1f, skin); circle(at(-1.3f, -1f), 1.3f, skin2)
            eye(3.9f, .4f)
        } else {
            circle(at(0f, .8f), 6.4f, hair)
            if (p.n("away", 0f) > 0) { circle(at(0f, 6f), 2.6f, hair); return }
            val s = p.n("face", 0f)
            circle(at(0f, 7f), 2.6f, hair); circle(at(s * 1.5f, -.8f), 5.3f, skin); circle(at(s * 4.6f, -1.2f), .9f, skin2)
            eye(-1.9f + s * 2, 0f); eye(1.9f + s * 2, 0f)
        }
    }

    // Behind the near arm, in front of the rest.
    fun band() { val h = hands[1]; if (p.n("band", 0f) == 2f && h != null) cap(p.p("h1")!!, h, .9f, .9f, bandColor) }
    if (side) { arm(2, skin2, top2, null); leg(2, legs2, skin2, null); head(); torso(); leg(1, legs, skin, legs2); if (p.n("band", 0f) == 1f) cap(p.p("h1")!!, p.p("f1")!!, .9f, .9f, bandColor); arm(1, skin, top, top2) }
    else { leg(1, legs, skin, legs2); leg(2, legs, skin, legs2); head(); torso(); arm(1, skin, top, top2); arm(2, skin, top, top2); band() }
}

/** left, bottom, right and top of a picture, over all its frames. */
class Bounds : Pen {
    var l = Float.MAX_VALUE; var b = Float.MAX_VALUE; var r = -Float.MAX_VALUE; var t = -Float.MAX_VALUE
    private fun add(x: Float, y: Float, e: Float) { l = min(l, x - e); r = max(r, x + e); b = min(b, y - e); t = max(t, y + e) }
    override fun circle(c: P, r: Float, color: Color) = add(c.x, c.y, r)
    override fun shape(points: List<P>, color: Color) = points.forEach { add(it.x, it.y, 0f) }
}

class Figure(val frames: List<Frame>) {
    val box = Bounds().also { b -> frames.forEach { b.props(it, 112f); b.person(it) } }
    val pingpong = frames[0].n("pingpong", 0f) > 0
    val end = frames[0].n("end", 0f) > 0

    /** The one picture that shows it best: the first full position after the start. */
    val still = frames.drop(1).firstOrNull { it.n("flow", 0f) == 0f } ?: frames[0]

    /** The picture at [ms] of a film that goes round for ever. */
    fun at(ms: Long): Frame {
        if (frames.size == 1) return frames[0]
        val order = if (pingpong) frames.indices + (frames.size - 2 downTo 1) else frames.indices.toList()
        fun flows(i: Int) = frames[i].n("flow", 0f)
        fun stay(i: Int) = if (flows(i) > 0) 0 else if (end && i == frames.lastIndex) 5000 else 700
        var t = ms % order.sumOf { stay(it) + 900 }
        for ((n, i) in order.withIndex()) {
            if (t < stay(i)) return frames[i]
            t -= stay(i)
            if (t < 900) {
                // Starts and ends softly, except where the movement flows on.
                val to = order[(n + 1) % order.size]; val x = t / 900f
                return mix(frames[i], frames[to], x * x * (3 - 2 * x) + flows(i) * x * (1 - x) * (1 - x) - flows(to) * x * x * (1 - x))
            }
            t -= 900
        }
        return frames[0]
    }
}

private var cache: Map<String, Figure>? = null

@Composable
fun figure(id: String): Figure {
    val context = LocalContext.current
    val all = cache ?: readFigures(context.assets.open("figures.txt").bufferedReader().use { it.readText() }).mapValues { Figure(it.value) }.also { cache = it }
    return all.getValue(if (id == "slow-push-up") "push-up" else id)
}

/** A picture on its card. [mirror] shows the other side of the body. */
@Composable
fun Picture(id: String, modifier: Modifier = Modifier, moving: Boolean = true, mirror: Boolean = false) {
    val fig = figure(id)
    var ms by remember(id) { mutableLongStateOf(0L) }
    if (moving && fig.frames.size > 1) LaunchedEffect(id) { val t0 = withFrameMillis { it }; while (true) withFrameMillis { ms = it - t0 } }
    Box(modifier.clip(RoundedCornerShape(16.dp)).background(Color(0xFFFBF8F2)).padding(8.dp)) {
        Canvas(Modifier.fillMaxSize()) {
            val frame = if (moving) fig.at(ms) else fig.still
            val b = fig.box; val lying = frame.view == "top"
            val k = min(size.width / (b.r - b.l + 6), size.height / (max(b.t - b.b, 45f) + 5))
            val ox = size.width / 2 - (b.l + b.r) / 2 * k
            val oy = if (lying) size.height / 2 + (b.t + b.b) / 2 * k else (size.height + (max(b.t, 45f) - 2) * k) / 2
            val path = Path()
            val pen = object : Pen {
                override fun circle(c: P, r: Float, color: Color) = drawCircle(color, r * k, Offset(ox + c.x * k, oy - c.y * k))
                override fun shape(points: List<P>, color: Color) {
                    path.rewind()
                    points.forEachIndexed { i, p -> if (i == 0) path.moveTo(ox + p.x * k, oy - p.y * k) else path.lineTo(ox + p.x * k, oy - p.y * k) }
                    path.close(); drawPath(path, color)
                }
            }
            scale(if (mirror) -1f else 1f, 1f) {
                if (lying) pen.box(b.l - 1, b.b + 2, b.r - b.l + 2, b.t - b.b - 4, matColor)
                else pen.box(b.l - 3, -2f, b.r - b.l + 6, 2f, matColor)
                pen.props(frame, b.r)
                pen.person(frame)
            }
        }
    }
}
