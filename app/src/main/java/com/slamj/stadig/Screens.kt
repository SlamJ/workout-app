@file:OptIn(ExperimentalLayoutApi::class)

package com.slamj.stadig

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

val muted @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
val type @Composable get() = MaterialTheme.typography

fun date(day: Long): String = LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))

@Composable
fun Tile(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val m = modifier.fillMaxWidth()
    val inner: @Composable ColumnScope.() -> Unit = { Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp), content = content) }
    if (onClick == null) Card(m, content = inner) else Card(onClick, m, content = inner)
}

@Composable
fun BigButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) =
    Button(onClick, modifier.fillMaxWidth().heightIn(min = 60.dp), enabled) { Text(text, style = type.titleMedium, textAlign = TextAlign.Center) }

@Composable
fun SubPage(title: String, back: () -> Unit, content: @Composable (PaddingValues) -> Unit) {
    BackHandler(onBack = back)
    Scaffold(topBar = {
        // Not a TopAppBar: that cuts off a long title in large letters.
        Row(Modifier.fillMaxWidth().statusBarsPadding().heightIn(min = 64.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
            Text(title, Modifier.weight(1f).padding(start = 4.dp, end = 12.dp), style = type.titleLarge)
        }
    }, content = content)
}

/** First start: safety, then one easy question per ladder to find where to begin. */
@Composable
fun Welcome(store: Store) {
    val ask = remember { STRENGTH.map { it.id }.filter { it !in listOf("back", "calves", "pull") } }
    var at by remember { mutableIntStateOf(-1) }
    var places by remember { mutableStateOf(emptyMap<String, Place>()) }
    // Null until the question about osteoporosis is answered. [read] is the advice after a yes.
    var careful by remember { mutableStateOf<Boolean?>(null) }; var read by remember { mutableStateOf(false) }
    BackHandler(at >= 0) { if (at > 0) at-- else if (careful == null) at-- else { careful = null; read = false } }
    if (at == 0 && careful == null) { AskCareful { careful = it }; return }
    if (at == 0 && careful == true && !read) { CarefulAdvice { read = true }; return }
    if (at == ask.size) { FirstPlan(store, places, careful == true); return }
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(20.dp), Arrangement.spacedBy(14.dp)) {
        if (at < 0) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(14.dp)) {
                Text("Stadig", style = type.displaySmall, fontWeight = FontWeight.Bold)
                Picture("tree", Modifier.fillMaxWidth().height(240.dp))
                Text("Strength, balance and yoga without equipment, so that you stay able for life.", style = type.titleLarge)
                Text("The app picks each session and remembers what you did. You only say how it felt. When something gets easy, it becomes a little harder.", style = type.bodyLarge)
                Text("Talk to a doctor first if you have a heart condition, chest pain, dizzy spells, kidney disease, osteoporosis, recent surgery, or if you fall often. Stop when something hurts sharply.", style = type.bodyLarge, color = muted)
            }
            BigButton("Find my starting point") { at = 0 }
        } else {
            val l = (if (careful == true) CAREFUL_STRENGTH else STRENGTH).first { it.id == ask[at] }
            fun pick(i: Int) {
                places = places + (l.key to start(l, i))
                at++
            }
            LinearProgressIndicator({ (at + 1f) / (ask.size + 1) }, Modifier.fillMaxWidth())
            Text(l.name, style = type.headlineMedium, fontWeight = FontWeight.Bold)
            Text("Which is the hardest you can do well today? If you are not sure, take the easier one.", style = type.bodyLarge)
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                itemsIndexed(l.steps) { i, step ->
                    Tile(onClick = { pick(i) }) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            Picture(step.id, Modifier.size(132.dp, 110.dp))
                            Column {
                                Text(step.name, style = type.titleMedium)
                                Text(step.amount(step.lo), color = muted)
                                if (i == 0) Text("Easiest, or not sure", color = muted)
                                if (i == l.steps.lastIndex) Text("Hardest", color = muted)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TodayScreen(store: Store, modifier: Modifier, open: (Page) -> Unit, check: () -> Unit) {
    val d = store.data; val today = today()
    val yoga = yogaNext(d.log, today, d.goal)
    val plan = strengthToday(d, today); val short = shortStrength(d, today)
    val none = d.strength().filter { d.planned(it, today) == null }
    val half = d.log.lastOrNull()?.let { !it.finished && it.day == today && !it.yoga } == true && plan.isNotEmpty()
    val did = d.log.any { it.day == today && it.finished }
    val y = afterBreak(d.yoga(), d.place(d.yoga()), today); val level = d.yoga().let { it.steps[it.index(y.step)] }
    val poses = yogaPoses(d, level, y.target, false)
    val missed = !did && behind(d, today)
    // Before the very first session every day is a good day.
    val rest = !did && !half && !missed && d.log.isNotEmpty() && weekday(today) !in d.days
    val next = trainingDay(d.days, today + 1); val nextDay = if (next == today + 1) "tomorrow" else dayName(weekday(next))
    val strength = { open(Page.Strength(plan, if (half) d.log.last().id else System.currentTimeMillis(), false)) }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (did) "Done for today" else if (rest) "Rest day" else "Today", Modifier.weight(1f), style = type.headlineLarge, fontWeight = FontWeight.Bold)
            IconButton({ open(Page.Settings) }) { Icon(Icons.Rounded.Settings, "Settings") }
        }
        val updates = (LocalContext.current.applicationContext as StadigApp).updates
        UpdatePopup(updates)
        if (updates.now.found != null) Tile { UpdateButton(updates) }
        Tile(onClick = { open(Page.Settings) }) {
            val n = thisWeek(d.log, today); val row = weeksInARow(d.log, d.goal, today)
            Text("This week: $n of ${d.goal} sessions", style = type.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(maxOf(d.goal, n)) { Box(Modifier.weight(1f).height(10.dp).clip(CircleShape).background(if (it < n) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)) }
            }
            if (row > 0) Text(if (row == 1) "Goal reached 1 week in a row" else "Goal reached $row weeks in a row", color = muted)
            Text("Your days: ${dayNames(d.days)}", color = muted)
            if (suggestedDays(d.log, today) > d.goal) Text("You are doing well. One more day a week would suit you now. Tap to change your days.", color = MaterialTheme.colorScheme.primary)
        }
        WalkTile(store)
        if (did || rest) Text("Rest is when you get stronger. This is what comes next, $nextDay:", style = type.bodyLarge)
        else if (missed) Text("You missed a day this week. Today is a good day to catch up.", style = type.bodyLarge)
        if (yoga) Tile {
            Text("Yoga", style = type.headlineSmall, fontWeight = FontWeight.Bold)
            Text("Level ${d.yoga().index(y.step) + 1}: ${level.name}, about ${yogaMinutes(poses, y.target)} minutes", style = type.bodyLarge)
            BigButton(if (did || rest) "Do it today anyway" else "Start") { open(Page.Yoga(false)) }
            if (yogaMinutes(poses, y.target) > SHORT) ShortButton { open(Page.Yoga(true)) }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(poses) { Column(Modifier.width(110.dp)) { Picture(it.id, Modifier.size(110.dp, 90.dp), moving = false); Text(it.name, style = type.bodyMedium) } }
            }
        } else Tile {
            Text("Strength and balance", style = type.headlineSmall, fontWeight = FontWeight.Bold)
            Text("${plan.size} ${if (plan.size == 1) "exercise" else "exercises"}, about ${strengthMinutes(plan, d.sets, false)} minutes", style = type.bodyLarge)
            BigButton(if (half) "Continue" else if (did || rest) "Do it today anyway" else "Start", enabled = plan.isNotEmpty(), onClick = strength)
            if (!half && short.isNotEmpty()) ShortButton { open(Page.Strength(short, System.currentTimeMillis(), true)) }
            Around("Warm-up", warmUp(d, false), WARM)
            plan.forEach { p ->
                val s = p.step
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Picture(s.id, Modifier.size(84.dp, 64.dp), moving = false)
                    Column { Text(s.name, style = type.titleMedium); Text("${d.sets} × ${s.amount(p.place.target)}", color = muted); if (p.swap) Text("Instead of ${p.ladder.steps[p.ladder.index(d.place(p.ladder).step)].name}", color = muted, style = type.bodyMedium) }
                }
            }
            Around("Cool-down stretch", coolDown(d, false), STRETCH)
        }
        if (!yoga && none.isNotEmpty()) Text("Left out for now: ${none.joinToString(", ") { it.name }}", color = muted)
        TextButton({ if (yoga) strength() else open(Page.Yoga(false)) }, Modifier.align(Alignment.CenterHorizontally)) {
            Text(if (yoga) "Strength instead" else "Yoga instead")
        }
        val lastCheck = d.checks.maxOfOrNull { it.day }
        if (d.log.isNotEmpty() && (lastCheck == null || today - lastCheck >= 30)) Tile(onClick = check) {
            Text(if (lastCheck == null) "Set your baseline" else "Time for your monthly check", style = type.titleMedium)
            Text("${if (d.careful) "Two" else "Four"} small tests, five minutes. They show whether the training works.", color = muted)
        }
    }
}

/** The warm-up or the stretches in the list of a session. */
@Composable
private fun Around(name: String, moves: List<Pose>, seconds: Int) {
    if (moves.isEmpty()) return
    val minutes = (moves.sumOf { (seconds + 6) * if (it.sides) 2 else 1 } + 30) / 60
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Picture(moves.last().id, Modifier.size(84.dp, 64.dp), moving = false)
        Column { Text(name, style = type.titleMedium); Text("${moves.size} moves, about $minutes minutes", color = muted) }
    }
}

@Composable
private fun ShortButton(onClick: () -> Unit) = OutlinedButton(onClick, Modifier.fillMaxWidth()) { Text("Only $SHORT minutes today") }

@Composable
fun Steps(l: Ladder, p: Place) = Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
    val i = l.index(p.step); val s = l.steps[i]
    l.steps.forEachIndexed { n, _ ->
        val part = if (n < i) 1f else if (n > i) 0f else ((p.target - s.lo).toFloat() / (s.hi - s.lo)).coerceIn(.08f, 1f)
        Box(Modifier.weight(1f).height(10.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(part).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
        }
    }
}

@Composable
fun ProgressScreen(store: Store, modifier: Modifier, open: (Ladder) -> Unit) {
    val d = store.data
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Progress", style = type.headlineLarge, fontWeight = FontWeight.Bold)
            Text(if (d.log.isEmpty()) "Each bar is a ladder from easy to hard." else "${d.log.size} sessions since ${date(d.log.first().day)}", style = type.bodyLarge, color = muted)
        }
        item { WalkHistory(d) }
        items(d.strength() + d.yoga()) { l ->
            val p = d.place(l); val i = l.index(p.step); val s = l.steps[i]; val up = l.steps.getOrNull(i + 1)
            Tile(onClick = { open(l) }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Picture(if (l.id == "yoga") s.poses[s.poses.size / 2].id else s.id, Modifier.size(96.dp, 80.dp), moving = false)
                    Column(Modifier.weight(1f)) {
                        Text(l.name, style = type.labelLarge, color = muted)
                        Text(s.name, style = type.titleMedium)
                        Text("Now ${s.amount(p.target)}" + if (up != null) ", at ${s.hi} comes ${up.name}" else "", style = type.bodyMedium, color = muted)
                        if (!d.allowed(s.id)) Text("Paused" + (d.planned(l, today())?.let { ", ${it.step.name} stands in" } ?: ""), style = type.bodyMedium, color = MaterialTheme.colorScheme.tertiary)
                    }
                }
                Steps(l, p)
            }
        }
    }
}

@Composable
fun DetailScreen(store: Store, l: Ladder, back: () -> Unit) {
    val d = store.data; val p = d.place(l); val now = l.index(p.step)
    var show by remember { mutableIntStateOf(now) }
    SubPage(l.name, back) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { Text(l.why, style = type.bodyLarge) }
            itemsIndexed(l.steps) { i, s ->
                Tile(onClick = { show = if (show == i) -1 else i }) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(34.dp).clip(CircleShape).background(if (i <= now) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant), Alignment.Center) {
                            if (i < now) Icon(Icons.Rounded.Check, "Done", tint = MaterialTheme.colorScheme.onPrimary)
                            else Text("${i + 1}", color = if (i == now) MaterialTheme.colorScheme.onPrimary else muted)
                        }
                        Column {
                            Text(s.name, style = type.titleMedium, fontWeight = if (i == now) FontWeight.Bold else null)
                            if (!d.allowed(s.id)) Text(if (s.id in d.paused) "Paused" else "Switched off in the settings", color = MaterialTheme.colorScheme.tertiary)
                            Text(if (i == now) "You are here: ${s.amount(p.target)}" else "From ${s.lo} to ${s.amount(s.hi)}", color = muted)
                        }
                    }
                    if (show == i) {
                        if (s.poses.isEmpty()) Picture(s.id, Modifier.fillMaxWidth().height(220.dp))
                        Text(s.how, style = type.bodyLarge)
                        s.poses.distinct().forEach { pose ->
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Picture(pose.id, Modifier.size(120.dp, 100.dp))
                                Column { Text(pose.name, style = type.titleSmall); Text(pose.how, style = type.bodyMedium) }
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (i != now) OutlinedButton({ store.save(d.copy(places = d.places + (l.key to start(l, i)), paused = d.paused - s.id)) }) { Text("Train this one") }
                            if (s.id in d.paused) OutlinedButton({ store.save(d.copy(paused = d.paused - s.id)) }) { Text("Use it again") }
                            else if (l.id != "yoga") TextButton({ store.save(d.copy(paused = d.paused + s.id)) }) { Text("Pause this one") }
                        }
                    }
                }
            }
            val past = d.log.flatMap { s -> s.entries.filter { it.ladder == l.id }.map { s.day to it } }.takeLast(30).reversed()
            if (past.isNotEmpty()) item { Text("What you did", style = type.titleLarge) }
            items(past) { (day, e) ->
                // Also what the careful version leaves out.
                val s = (LADDERS.first { it.id == l.id }).let { it.steps[it.index(e.step)] }
                Row(Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) { Text(s.name); Text(date(day), color = muted, style = type.bodyMedium) }
                    Column(horizontalAlignment = Alignment.End) { Text(e.done.joinToString(", ") + if (s.seconds) " s" else " times"); Text(e.feel.label, color = muted, style = type.bodyMedium) }
                }
            }
        }
    }
}

@Composable
fun CheckScreen(store: Store, modifier: Modifier, open: (Test) -> Unit) {
    val d = store.data
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Monthly check", style = type.headlineLarge, fontWeight = FontWeight.Bold)
            Text("Is it working? ${if (d.careful) "Two" else "Four"} small tests of what keeps people independent. Do them warm and rested, once a month.", style = type.bodyLarge, color = muted)
        }
        items(d.tests()) { t ->
            val past = d.checks.filter { it.test == t.id }
            Tile(onClick = { open(t) }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Picture(t.figure, Modifier.size(96.dp, 80.dp), moving = false)
                    Column(Modifier.weight(1f)) {
                        Text(t.name, style = type.titleMedium)
                        val last = past.lastOrNull(); val first = past.firstOrNull()
                        if (last == null) Text("Not done yet", color = muted)
                        else {
                            Text(t.show(last.value), style = type.titleLarge, color = MaterialTheme.colorScheme.primary)
                            Text(date(last.day) + if (first !== last) ", began at ${t.show(first!!.value)}" else "", color = muted, style = type.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(store: Store, back: () -> Unit) {
    val d = store.data; val context = LocalContext.current
    var note by remember { mutableStateOf("") }
    var restored by remember { mutableStateOf<Data?>(null) }
    val save = rememberLauncherForActivityResult(CreateDocument("application/json")) { uri ->
        if (uri != null) note = try {
            context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(store.data.toJson().toByteArray()) }; "Copy saved."
        } catch (e: Exception) { "Could not save the copy." }
    }
    val load = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) try {
            restored = readData(context.contentResolver.openInputStream(uri)!!.use { String(it.readBytes()) })
        } catch (e: Exception) { note = "This file is not a copy from Stadig." }
    }
    restored?.let { r ->
        AlertDialog({ restored = null }, title = { Text("Replace your progress?") },
            text = { Text("The copy has ${r.log.size} sessions. It replaces the ${d.log.size} sessions on this phone.") },
            confirmButton = { TextButton({ store.save(r); Reminder.set(context, r); restored = null; note = "Copy restored." }) { Text("Replace") } },
            dismissButton = { TextButton({ restored = null }) { Text("Cancel") } })
    }
    SubPage("Settings", back) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(14.dp)) {
            PlanSettings(store)
            Tile {
                Text("Rounds of each strength exercise", style = type.titleMedium)
                Choice((1..3).toList(), d.sets, { "$it" }) { store.save(d.copy(sets = it)) }
                Text("One when time is short, two as a habit, three when you want more.", color = muted)
            }
            MoreSettings(store)
            Tile {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text("Voice", style = type.titleMedium); Text("Says the next pose, so you need not look at the phone.", color = muted) }
                    Switch(d.voice, { store.save(d.copy(voice = it)) })
                }
            }
            Tile {
                Text("Your progress", style = type.titleMedium)
                Text("It is kept on this phone. Android's own backup includes it if you have that turned on. Save a copy to be sure, or to move to another phone.", color = muted)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ save.launch("stadig-${LocalDate.now()}.json") }) { Text("Save a copy") }
                    OutlinedButton({ load.launch(arrayOf("*/*")) }) { Text("Restore") }
                }
                if (note.isNotEmpty()) Text(note)
            }
            Tile { UpdateSettings((context.applicationContext as StadigApp).updates) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> Choice(all: List<T>, now: T, name: (T) -> String, pick: (T) -> Unit) = SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
    all.forEachIndexed { i, x -> SegmentedButton(x == now, { pick(x) }, SegmentedButtonDefaults.itemShape(i, all.size)) { Text(name(x)) } }
}
