package com.slamj.stadig

import android.Manifest.permission.POST_NOTIFICATIONS
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@Composable
private fun Toggle(title: String, about: String, on: Boolean, set: (Boolean) -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) { Text(title, style = type.titleMedium); Text(about, color = muted) }
    Switch(on, set)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoreSettings(store: Store) {
    val d = store.data; val context = LocalContext.current
    var pick by remember { mutableStateOf(false) }; var refused by remember { mutableStateOf(false) }
    fun remindAt(m: Int) { store.save(store.data.copy(reminder = m)); Reminder.set(context, store.data) }
    val ask = rememberLauncherForActivityResult(RequestPermission()) { ok -> refused = !ok; if (ok) { remindAt(18 * 60); pick = true } }
    Tile {
        Toggle("Reminder", "One quiet message, only on days when a session is due.", d.reminder >= 0) { if (it) ask.launch(POST_NOTIFICATIONS) else remindAt(-1) }
        if (d.reminder >= 0) OutlinedButton({ pick = true }) {
            Text("At " + LocalTime.of(d.reminder / 60, d.reminder % 60).format(DateTimeFormatter.ofPattern(if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a")))
        }
        if (refused) Text("Android does not allow messages from Stadig. Allow them in the phone's settings, under Apps.", color = MaterialTheme.colorScheme.error)
    }
    if (pick) {
        val t = rememberTimePickerState(d.reminder.coerceAtLeast(0) / 60, d.reminder.coerceAtLeast(0) % 60, DateFormat.is24HourFormat(context))
        AlertDialog({ pick = false }, text = { TimeInput(t) }, title = { Text("Remind me at") },
            confirmButton = { TextButton({ remindAt(t.hour * 60 + t.minute); pick = false }) { Text("OK") } }, dismissButton = { TextButton({ pick = false }) { Text("Cancel") } })
    }
    Tile {
        Text("Walking minutes a week", style = type.titleMedium)
        Choice(listOf(60, 90, 120, 150, 200), d.walkGoal, { "$it" }) { store.save(d.copy(walkGoal = it)) }
        Text("150 brisk minutes is what health agencies advise. Less is still far better than nothing.", color = muted)
    }
    Tile {
        Text("Leave out for now", style = type.titleMedium)
        Text("For a sore knee or wrist, or weak bones (osteoporosis: rounding my back). You get an easier exercise instead, or a pose less, and your progress waits.", color = muted)
        Avoid.entries.forEach { a ->
            Row(verticalAlignment = Alignment.CenterVertically) { Text(a.label, Modifier.weight(1f)); Switch(a in d.avoid, { store.save(d.copy(avoid = if (it) d.avoid + a else d.avoid - a)) }) }
        }
    }
    Tile { Toggle("I have a resistance band", "Adds five pulling exercises for your upper back, in place of those without a band.", d.band) { store.save(d.copy(band = it)) } }
}
