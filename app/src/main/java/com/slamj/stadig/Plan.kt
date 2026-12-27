package com.slamj.stadig

import android.Manifest.permission.POST_NOTIFICATIONS
import android.app.NotificationManager
import android.content.Context
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

fun dayName(d: Int): String = DayOfWeek.of(d).getDisplayName(TextStyle.FULL, Locale.ENGLISH)

/** Monday, Wednesday and Friday. */
fun dayNames(days: Set<Int>): String {
    if (days.size == 7) return "every day"
    val names = days.sorted().map(::dayName)
    return if (names.size < 2) names.joinToString() else names.dropLast(1).joinToString() + " and " + names.last()
}

/** Seven buttons, one per day. At least one day stays on. */
@Composable
private fun DayPicker(days: Set<Int>, pick: (Set<Int>) -> Unit) {
    // Seven buttons in a row leave no room for larger letters. The names are written out below.
    val size = with(LocalDensity.current) { minOf(type.titleMedium.fontSize.toPx(), 19.dp.toPx()).toSp() }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
        (1..7).forEach { i ->
            val on = i in days
            Box(Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(14.dp))
                .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                .toggleable(on, role = Role.Checkbox) { val new = if (on) days - i else days + i; if (new.isNotEmpty()) pick(new) }
                .semantics { contentDescription = dayName(i) }, Alignment.Center) {
                Text(dayName(i).take(2), Modifier.clearAndSetSemantics {}, style = type.titleMedium, fontSize = size, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
                    color = if (on) MaterialTheme.colorScheme.onPrimary else muted)
            }
        }
    }
    Text(dayNames(days).replaceFirstChar { it.uppercase() }, style = type.titleMedium)
}

/** What suits you, why, and a button that picks it. */
@Composable
private fun Suggestion(days: Set<Int>, log: List<Session>, pick: (Set<Int>) -> Unit) {
    val n = suggestedDays(log, today())
    val why = when (n) {
        2 -> "Two days that you keep are better than more that you skip, and two strength days are what your muscles need."
        4 -> "You have kept up well for four weeks. Four days is two for strength and two for yoga."
        else -> "Three days is two for strength and one for yoga, with rest in between."
    }
    Text(if (days.size == n) "$n days a week is what suits you now." else "We suggest $n days a week.", style = type.titleMedium, color = MaterialTheme.colorScheme.primary)
    Text(why, color = muted)
    if (days.size == 1) Text("One day is far better than none, but strength grows from two.", color = muted)
    if (days.size == 7) Text("Try to keep one day free. Rest is when you get stronger.", color = muted)
    if (days.size != n) OutlinedButton({ pick(daysFor(n)) }) { Text("Use ${dayNames(daysFor(n))}") }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeButton(minutes: Int, pick: (Int) -> Unit) {
    val whole = DateFormat.is24HourFormat(LocalContext.current); var open by remember { mutableStateOf(false) }
    OutlinedButton({ open = true }) { Text("At " + LocalTime.of(minutes / 60, minutes % 60).format(DateTimeFormatter.ofPattern(if (whole) "HH:mm" else "h:mm a"))) }
    if (open) {
        val t = rememberTimePickerState(minutes / 60, minutes % 60, whole)
        AlertDialog({ open = false }, text = { TimeInput(t) }, title = { Text("Remind me at") },
            confirmButton = { TextButton({ pick(t.hour * 60 + t.minute); open = false }) { Text("OK") } }, dismissButton = { TextButton({ open = false }) { Text("Cancel") } })
    }
}

private const val EVENING = 18 * 60
private fun allowed(c: Context) = c.getSystemService(NotificationManager::class.java).areNotificationsEnabled()

/** The last page of the first start: which days, and whether to remind. */
@Composable
fun FirstPlan(store: Store, places: Map<String, Place>, careful: Boolean) {
    val context = LocalContext.current
    var days by remember { mutableStateOf(daysFor(3)) }; var on by remember { mutableStateOf(true) }; var at by remember { mutableIntStateOf(EVENING) }
    fun begin(remind: Boolean) { store.save(store.data.copy(started = true, places = places, careful = careful, days = days, reminder = if (remind) at else -1)); Reminder.set(context, store.data) }
    val ask = rememberLauncherForActivityResult(RequestPermission()) { begin(it) }
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(20.dp), Arrangement.spacedBy(14.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(14.dp)) {
            Text("Your days", style = type.headlineMedium, fontWeight = FontWeight.Bold)
            Text("On which days do you want to work out? You can change this at any time.", style = type.bodyLarge)
            Tile { DayPicker(days) { days = it }; Suggestion(days, emptyList()) { days = it } }
            Tile {
                Toggle("Remind me", "A message on your workout days, unless you have already done your session.", on) { on = it }
                if (on) TimeButton(at) { at = it }
            }
        }
        BigButton("Begin") { if (on) ask.launch(POST_NOTIFICATIONS) else begin(false) }
    }
}

@Composable
fun PlanSettings(store: Store) {
    val d = store.data; val context = LocalContext.current; var refused by remember { mutableStateOf(d.reminder >= 0 && !allowed(context)) }
    fun save(new: Data) { store.save(new); Reminder.set(context, new) }
    val ask = rememberLauncherForActivityResult(RequestPermission()) { ok -> refused = !ok; if (ok) save(store.data.copy(reminder = EVENING)) }
    Tile {
        Text("Workout days", style = type.titleLarge)
        DayPicker(d.days) { save(d.copy(days = it)) }
        Suggestion(d.days, d.log) { save(d.copy(days = it)) }
    }
    Tile {
        Toggle("Reminder", "A message on your workout days, unless you have already done your session.", d.reminder >= 0) { if (it) ask.launch(POST_NOTIFICATIONS) else { refused = false; save(d.copy(reminder = -1)) } }
        if (d.reminder >= 0) TimeButton(d.reminder) { save(store.data.copy(reminder = it)) }
        if (refused) Text("Android does not allow messages from Stadig. Allow them in the phone's settings, under Apps.", color = MaterialTheme.colorScheme.error)
    }
}
