package com.slamj.stadig

import android.media.AudioManager
import android.media.ToneGenerator
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.ceil

/** Beeps, and says things when the phone has an English voice. */
class Sound(context: android.content.Context, private val voice: Boolean) {
    private val tone = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 70) }.getOrNull()
    private var ready = false; private var waiting: String? = null
    private var tts: TextToSpeech? = null
    init {
        if (voice) tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS && tts?.setLanguage(Locale.ENGLISH).let { it != null && it >= 0 }) { ready = true; waiting?.let(::say) }
        }
    }
    fun beep(long: Boolean = false) { tone?.startTone(if (long) ToneGenerator.TONE_PROP_BEEP2 else ToneGenerator.TONE_PROP_BEEP, if (long) 400 else 120) }
    fun say(text: String) { if (ready) tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "x") else if (voice) waiting = text }
    fun close() { tone?.release(); tts?.shutdown() }
}

@Composable
fun rememberSound(voice: Boolean): Sound {
    val context = LocalContext.current
    val s = remember { Sound(context, voice) }
    DisposableEffect(Unit) { onDispose { s.close() } }
    return s
}

/** Goes up whenever something happens in a session. */
private var moves by mutableIntStateOf(0)

/** Keeps the screen on, but not when nothing has happened for ten minutes: a forgotten session must not empty the battery. */
@Composable
fun KeepScreenOn() {
    val view = LocalView.current
    LaunchedEffect(moves) { view.keepScreenOn = true; delay(600_000); view.keepScreenOn = false }
    DisposableEffect(Unit) { onDispose { view.keepScreenOn = false } }
}

/** Counts [seconds] down. Also right when the app was in the background for a while. */
@Composable
fun countdown(key: Any, seconds: Int, paused: Boolean = false, tick: (Int) -> Unit = {}, done: () -> Unit): Float {
    var left by remember(key) { mutableFloatStateOf(seconds.toFloat()) }
    val end by rememberUpdatedState(done)
    LaunchedEffect(key, paused) {
        if (paused) return@LaunchedEffect
        var t = SystemClock.elapsedRealtime()
        while (left > 0) {
            delay(50)
            val n = SystemClock.elapsedRealtime(); val before = ceil(left).toInt()
            left = maxOf(0f, left - (n - t) / 1000f); t = n
            val now = ceil(left).toInt()
            if (now != before && now in 1..3) tick(now)
        }
        end()
    }
    return left
}

class Timed(val id: String, val name: String, val how: String, val seconds: Int, val side: Int = 0) {
    val sideName get() = listOf("", "Left side", "Right side")[side]
}
fun sides(id: String, name: String, how: String, seconds: Int, both: Boolean) =
    if (both) listOf(Timed(id, name, how, seconds, 1), Timed(id, name, how, seconds, 2)) else listOf(Timed(id, name, how, seconds))

/**
 * A picture with words under it and the [buttons] always in sight below. The picture takes the room that is left,
 * but with large letters it keeps its size and the words scroll.
 */
@Composable
fun ColumnScope.Stage(id: String, mirror: Boolean = false, key: Any = id, words: @Composable ColumnScope.() -> Unit, buttons: @Composable ColumnScope.() -> Unit) {
    val scroll = key(key) { rememberScrollState() }
    BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
        val room = constraints.maxHeight
        Layout({
            Picture(id, mirror = mirror)
            Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally, words)
        }, Modifier.fillMaxWidth().verticalScroll(scroll)) { (picture, text), c ->
            val t = text.measure(c.copy(minHeight = 0)); val gap = 10.dp.roundToPx()
            val p = picture.measure(Constraints.fixed(c.maxWidth, maxOf(room - t.height - gap, minOf(220.dp.roundToPx(), room * 6 / 10))))
            layout(c.maxWidth, p.height + gap + t.height) { p.place(0, 0); t.place(0, p.height + gap) }
        }
        // Shows that there is more to read.
        if (scroll.canScrollForward) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(36.dp).background(Brush.verticalGradient(listOf(Color.Transparent, MaterialTheme.colorScheme.background))))
    }
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally, buttons)
}

/** Plays timed pictures one after the other. [stop] gets the seconds held when you end a hold early. */
@Composable
fun Player(items: List<Timed>, sound: Sound, stop: ((Int) -> Unit)? = null, skip: String = "", skipAll: (() -> Unit)? = null, done: () -> Unit) {
    var at by remember { mutableIntStateOf(0) }
    var ready by remember { mutableStateOf(true) }
    var paused by remember { mutableStateOf(false) }
    val x = items[at]
    fun go(n: Int) { if (n > items.lastIndex) done() else { at = n.coerceAtLeast(0); ready = true; paused = false } }
    LaunchedEffect(at, paused) { moves++ }
    LaunchedEffect(at) { val same = at > 0 && items[at - 1].id == x.id; sound.say(if (same && x.side == 2) "Right side" else x.name + if (x.side > 0) ". ${x.sideName}" else "") }
    val left = countdown(at to ready, if (ready) 6 else x.seconds, paused, { sound.beep() }) { sound.beep(true); if (ready) ready = false else go(at + 1) }

    Column(Modifier.fillMaxSize(), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
        LinearProgressIndicator({ (at + if (ready) 0f else 1 - left / x.seconds) / items.size }, Modifier.fillMaxWidth())
        Stage(x.id, x.side == 2, at, {
            Text(x.name, style = type.headlineMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            if (x.side > 0) Text(x.sideName, style = type.titleLarge, color = MaterialTheme.colorScheme.tertiary)
            Text(x.how, style = type.bodyLarge, textAlign = TextAlign.Center)
        }) {
            val say = if (ready) "Get ready" else if (figure(x.id).let { it.frames.size > 1 && !it.end }) "Keep moving" else "Hold and breathe"
            val big = LocalDensity.current.fontScale > 1.4f
            if (!big) Text(say, color = muted)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${ceil(left).toInt()}", fontSize = if (big) 40.sp else 64.sp, fontWeight = FontWeight.Bold, color = if (ready) muted else MaterialTheme.colorScheme.primary)
                if (big) Text(say, Modifier.padding(start = 14.dp), color = muted)
            }
            if (stop != null) BigButton("Stop here", enabled = !ready) { stop((x.seconds - left).toInt()) }
            else Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                FilledTonalIconButton({ go(at - 1) }, Modifier.size(64.dp), at > 0) { Icon(Icons.Rounded.SkipPrevious, "Previous") }
                FilledIconButton({ paused = !paused }, Modifier.size(64.dp)) { Icon(if (paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, if (paused) "Go on" else "Pause") }
                FilledTonalIconButton({ go(at + 1) }, Modifier.size(64.dp)) { Icon(Icons.Rounded.SkipNext, "Next") }
            }
            if (skipAll != null) TextButton(skipAll) { Text(skip) }
        }
    }
}

@Composable
fun Frame(title: String, leave: () -> Unit, warning: String = "Exercises you finished are saved.", content: @Composable () -> Unit) {
    var ask by remember { mutableStateOf(false) }
    BackHandler { ask = true }
    KeepScreenOn()
    if (ask) AlertDialog({ ask = false }, title = { Text("Stop now?") }, text = { Text(warning) },
        confirmButton = { TextButton(leave) { Text("Stop") } }, dismissButton = { TextButton({ ask = false }) { Text("Go on") } })
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = type.titleMedium, color = muted)
            IconButton({ ask = true }) { Icon(Icons.Rounded.Close, "Stop") }
        }
        content()
    }
}

@Composable
fun FeelButtons(pick: (Feel) -> Unit) = Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    val about = mapOf(Feel.EASY to "I could have done much more", Feel.GOOD to "Two or three more would have worked", Feel.HARD to "That was all I had", Feel.HURT to "Pain, not just tired muscles")
    Feel.entries.forEach { f ->
        FilledTonalButton({ pick(f) }, Modifier.fillMaxWidth().heightIn(min = 68.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) { Text(f.label, style = type.titleMedium); Text(about.getValue(f), style = type.bodyMedium, textAlign = TextAlign.Center) }
        }
    }
}

@Composable
fun Finished(title: String, lines: List<String>, close: () -> Unit) = Column(Modifier.fillMaxSize(), Arrangement.spacedBy(12.dp)) {
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
        Text(title, style = type.headlineLarge, fontWeight = FontWeight.Bold)
        Picture("arm-sweep", Modifier.fillMaxWidth().height(220.dp))
        lines.forEach { Text(it, style = type.bodyLarge) }
    }
    BigButton("Done", onClick = close)
}

private enum class Part { WARM_UP, WORK, FEEL, REST, COOL_DOWN, END }

@Composable
fun StrengthScreen(store: Store, page: Page.Strength, close: () -> Unit) {
    val sound = rememberSound(store.data.voice)
    val sets = remember { if (page.short) 1 else store.data.sets }
    // The plan is made once. Saving a result must not change what is still to come.
    var plan by remember { mutableStateOf(page.plan) }
    val warm = remember { warmUp(store.data, page.short) }
    var part by remember { mutableStateOf(if (warm.isEmpty()) Part.WORK else Part.WARM_UP) }
    var at by remember { mutableIntStateOf(0) }
    var done by remember { mutableStateOf(emptyList<Int>()) }
    var said by remember { mutableStateOf(emptyList<String>()) }
    var skipped by remember { mutableIntStateOf(0) }
    val cool = remember { coolDown(store.data, page.short) }
    var notThis by remember { mutableStateOf(false) }
    val now = plan[at]; val l = now.ladder; val p = now.place; val s = now.step
    LaunchedEffect(part, at, done) { moves++ }

    fun nextExercise() { done = emptyList(); if (at == plan.lastIndex) part = if (said.isEmpty() || cool.isEmpty()) Part.END else Part.COOL_DOWN else { at++; part = Part.REST } }
    fun set(n: Int) { done = done + n; part = if (done.size == sets) Part.FEEL else Part.REST }

    if (part == Part.END) {
        BackHandler(onBack = close)
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp)) {
            Finished(if (said.isEmpty()) "Nothing done today" else "Well done", said.ifEmpty { listOf("That is fine. It waits for you.") }, close)
        }
        return
    }
    if (notThis) {
        val other = remember(at) { store.data.easier(l, s.id, today()) }
        fun leave() { notThis = false; skipped++; nextExercise() }
        fun swap() { notThis = false; done = emptyList(); plan = plan.toMutableList().also { it[at] = other!! } }
        AlertDialog({ notThis = false }, title = { Text("Not ${s.name}?") }, text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (other != null) FilledTonalButton({ swap() }, Modifier.fillMaxWidth()) { Text("${other.step.name} today") }
                FilledTonalButton({ leave() }, Modifier.fillMaxWidth()) { Text("Leave it out today") }
                FilledTonalButton({ store.save(store.data.copy(paused = store.data.paused + s.id)); if (other != null) swap() else leave() }, Modifier.fillMaxWidth()) { Text("Pause it until I say so") }
                Text("Your progress on it stays. You find paused exercises under Progress. In the settings you can switch off all kneeling, weight on your hands or deep knee bends.", color = muted, style = type.bodyMedium)
            }
        }, confirmButton = { TextButton({ notThis = false }) { Text("Back") } })
    }
    Frame(if (part == Part.WARM_UP) "Warm-up" else if (part == Part.COOL_DOWN) "Cool-down" else "Exercise ${at + 1} of ${plan.size}: ${l.name}", close) {
        when (part) {
            Part.WARM_UP -> Player(remember { warm.map { Timed(it.id, it.name, it.how, WARM) } }, sound, skip = "Skip the warm-up", skipAll = { part = Part.WORK }) { part = Part.WORK }
            Part.COOL_DOWN -> Player(remember { cool.flatMap { sides(it.id, it.name, it.how, STRETCH, it.sides) } }, sound, skip = "Skip the stretches", skipAll = { part = Part.END }) { part = Part.END }
            Part.WORK -> key(s.id, done.size) { Work(s, p.target, done.size + 1, sets, store.data.careful, sound, { notThis = true }) { set(it) } }
            Part.FEEL -> {
                Spacer(Modifier.height(8.dp))
                Text("How did ${s.name} feel?", style = type.headlineMedium, fontWeight = FontWeight.Bold)
                Text("You did ${done.joinToString(" and ")}, the aim was ${s.amount(p.target)}.", style = type.bodyLarge, color = muted)
                Spacer(Modifier.height(8.dp))
                FeelButtons { f ->
                    // Skipped exercises keep the session open, so you can still do them today.
                    val text = store.record(page.session, false, now, done, f, finished = at == plan.lastIndex && skipped == 0)
                    said = said + "${s.name}. $text"; nextExercise()
                }
            }
            else -> {
                val left = countdown(at to done.size, rest(page.short), tick = { sound.beep() }) { sound.beep(true); part = Part.WORK }
                Column(Modifier.fillMaxSize(), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                    if (done.isEmpty() && said.isNotEmpty()) Tile { Text(said.last(), style = type.titleMedium) }
                    Text("Rest", style = type.headlineMedium, fontWeight = FontWeight.Bold)
                    Text("${ceil(left).toInt()}", fontSize = 72.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Stage(s.id, words = { Text("Next: ${s.name}, ${s.amount(p.target)}", style = type.titleMedium, textAlign = TextAlign.Center) }) {
                        BigButton("I'm ready") { part = Part.WORK }
                    }
                }
            }
        }
    }
}

@Composable
private fun Work(s: Step, target: Int, set: Int, sets: Int, careful: Boolean, sound: Sound, skip: () -> Unit, done: (Int) -> Unit) {
    var running by remember { mutableStateOf(false) }
    var n by remember { mutableIntStateOf(target) }
    if (running) {
        Player(remember { sides(s.id, s.name, s.how, target, s.sides) }, sound, stop = done) { done(target) }
        return
    }
    LaunchedEffect(Unit) { sound.say("${s.name}. ${s.amount(target)}") }
    Column(Modifier.fillMaxSize(), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
        Stage(s.id, words = {
            Text(s.name, style = type.headlineMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text(s.amount(target), style = type.headlineSmall, color = MaterialTheme.colorScheme.primary)
            Text("Round $set of $sets", color = muted)
            Text(s.how, style = type.bodyLarge, textAlign = TextAlign.Center)
            if (careful) Text("Keep your back long, and a wall or counter within reach.", style = type.titleMedium, color = MaterialTheme.colorScheme.tertiary, textAlign = TextAlign.Center)
        }) {
            if (s.seconds) BigButton("Start") { running = true }
            else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalIconButton({ n-- }, Modifier.size(56.dp), n > 0) { Icon(Icons.Rounded.Remove, "One less") }
                    Text("$n", Modifier.width(110.dp), fontSize = 48.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    FilledTonalIconButton({ n++ }, Modifier.size(56.dp)) { Icon(Icons.Rounded.Add, "One more") }
                }
                BigButton(if (s.sides) "I did $n each side" else "I did $n") { done(n) }
            }
            TextButton(skip) { Text("Not this one") }
        }
    }
}

@Composable
fun YogaScreen(store: Store, short: Boolean, close: () -> Unit) {
    val sound = rememberSound(store.data.voice)
    val yoga = remember { store.data.yoga() }
    val p = remember { afterBreak(yoga, store.data.place(yoga), today()) }
    val s = yoga.steps[yoga.index(p.step)]
    val session = remember { System.currentTimeMillis() }
    val poses = remember { yogaPoses(store.data, s, p.target, short) }
    var over by remember { mutableStateOf(false) }
    var said by remember { mutableStateOf<String?>(null) }
    said?.let {
        BackHandler(onBack = close)
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp)) { Finished("Well done", listOf(it), close) }
        return
    }
    Frame("Yoga: ${s.name}", close, "Yoga counts only when you reach the end. You can skip poses.") {
        if (over) {
            Spacer(Modifier.height(8.dp))
            Text("How was the session?", style = type.headlineMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            FeelButtons { said = store.record(session, true, Planned(yoga, p), listOf(p.target), it, finished = true, keep = short && it != Feel.HURT) }
        } else Player(remember { poses.flatMap { sides(it.id, it.name, it.how, p.target * it.times, it.sides) } }, sound) { over = true }
    }
}

@Composable
fun TryScreen(store: Store, t: Test, close: () -> Unit) {
    val sound = rememberSound(store.data.voice)
    var part by remember { mutableIntStateOf(0) } // 0 explain, 1 get ready, 2 go, 3 result
    var value by remember { mutableIntStateOf(0) }
    val past = store.data.checks.filter { it.test == t.id }
    fun save(v: Int) {
        // A second try on the same day replaces the first.
        store.save(store.data.copy(checks = store.data.checks.filter { it.test != t.id || it.day != today() } + Check(today(), t.id, v))); close()
    }
    if (part in 1..2) KeepScreenOn()
    SubPage(t.name, close) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
            Picture(t.figure, Modifier.fillMaxWidth().height(230.dp))
            when (part) {
                0 -> {
                    Text(t.how, style = type.bodyLarge); Text(t.good, style = type.bodyLarge, color = muted)
                    if (t.kind == Test.Kind.CHOICE) t.options.forEachIndexed { i, o -> FilledTonalButton({ save(i) }, Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text(o, style = type.titleMedium) } }
                    else BigButton("Start") { part = 1 }
                    if (past.isNotEmpty()) Text("Earlier", style = type.titleMedium)
                    past.takeLast(12).reversed().forEach { Row(Modifier.fillMaxWidth()) { Text(date(it.day), Modifier.weight(1f), color = muted); Text(t.show(it.value)) } }
                }
                1 -> {
                    val left = countdown("ready", 5, tick = { sound.beep() }) { sound.beep(true); part = 2 }
                    Text("Get ready", style = type.titleLarge); Text("${ceil(left).toInt()}", fontSize = 80.sp, fontWeight = FontWeight.Bold)
                }
                2 -> {
                    val total = if (t.kind == Test.Kind.COUNT) 30 else 60
                    val left = countdown("go", total, tick = { sound.beep() }) { sound.beep(true); value = if (t.kind == Test.Kind.COUNT) 10 else total; part = 3 }
                    Text("${if (t.kind == Test.Kind.COUNT) ceil(left).toInt() else (total - left).toInt()}", fontSize = 96.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    if (t.kind == Test.Kind.COUNT) Text("Count your stands out loud.", style = type.titleMedium)
                    else BigButton("Foot down") { value = (total - left).toInt(); part = 3 }
                }
                else -> {
                    Text(if (t.kind == Test.Kind.COUNT) "How many times did you stand up?" else "Your time in seconds", style = type.titleMedium)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FilledTonalIconButton({ value-- }, Modifier.size(56.dp), value > 0) { Icon(Icons.Rounded.Remove, "One less") }
                        Text("$value", Modifier.width(120.dp), fontSize = 56.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        FilledTonalIconButton({ value++ }, Modifier.size(56.dp)) { Icon(Icons.Rounded.Add, "One more") }
                    }
                    BigButton("Save") { save(value) }
                    TextButton({ part = 0 }) { Text("Try again") }
                }
            }
        }
    }
}
