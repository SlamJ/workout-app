package com.slamj.stadig

import android.Manifest.permission.ACTIVITY_RECOGNITION
import android.Manifest.permission.POST_NOTIFICATIONS
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun WalkTile(store: Store) {
    val app = LocalContext.current.applicationContext as StadigApp; val w = app.walker; val d = store.data
    var edit by remember { mutableStateOf<Pair<Int, Int>?>(null) }; val scope = rememberCoroutineScope()
    // The walk starts whatever you answer: without the permission it only has no steps.
    val ask = rememberLauncherForActivityResult(RequestMultiplePermissions()) { w.begin() }
    Tile {
        val n = walked(d, week(today()))
        if (w.start != 0L) {
            var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
            val owner = LocalLifecycleOwner.current
            // Ticks only while you look at it.
            LaunchedEffect(w.start) { owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { var i = 0; while (true) { now = System.currentTimeMillis(); if (i++ % 5 == 0) w.service?.flush(); delay(1000) } } }
            val s = maxOf(0, (now - w.start) / 1000)
            Text("Walking", style = type.titleMedium)
            Text(if (s < 3600) "%d:%02d".format(s / 60, s % 60) else "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60), fontSize = 44.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            if (w.steps >= 0) Text("${w.steps} steps", style = type.titleMedium)
            Text("You can put the phone away. Walk fast enough that you can talk but not sing.", color = muted)
            BigButton("Finish walk") { scope.launch { edit = w.result() } }
        } else {
            Text("Walking: $n of ${d.walkGoal} minutes this week", style = type.titleMedium)
            LinearProgressIndicator({ (n.toFloat() / d.walkGoal).coerceIn(0f, 1f) }, Modifier.fillMaxWidth(), drawStopIndicator = {})
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton({ ask.launch(if (w.canCount) arrayOf(ACTIVITY_RECOGNITION, POST_NOTIFICATIONS) else arrayOf(POST_NOTIFICATIONS)) }) { Icon(Icons.AutoMirrored.Rounded.DirectionsWalk, null); Spacer(Modifier.width(6.dp)); Text("Start a walk") }
                TextButton({ edit = 20 to -1 }) { Text("Add one") }
            }
        }
    }
    edit?.let { (m, steps) ->
        var minutes by remember(edit) { mutableIntStateOf(m) }
        val running = w.start != 0L
        AlertDialog({ edit = null }, title = { Text(if (running) "Your walk" else "Add a walk of today") }, text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalIconButton({ minutes = maxOf(0, minutes - 5) }, enabled = minutes > 0) { Icon(Icons.Rounded.Remove, "Five less") }
                    Text("$minutes min", Modifier.width(140.dp), style = type.headlineMedium, textAlign = TextAlign.Center)
                    FilledTonalIconButton({ minutes += 5 }) { Icon(Icons.Rounded.Add, "Five more") }
                }
                if (steps >= 0) Text("$steps steps")
                if (running && m > 180) Text("Did you forget to stop? Set the minutes you really walked.")
            }
        }, confirmButton = { TextButton({ if (running) w.end(); store.save(store.data.copy(walks = store.data.walks + Walk(today(), minutes, steps))); edit = null }, enabled = minutes > 0) { Text("Save") } },
            dismissButton = { if (running) TextButton({ w.end(); edit = null }) { Text("Throw away") } else TextButton({ edit = null }) { Text("Cancel") } })
    }
}

/** Minutes per week, for the progress page. */
@Composable
fun WalkHistory(d: Data) = Tile {
    Text("Walking", style = type.labelLarge, color = muted)
    val now = week(today()); val steps = d.walks.filter { week(it.day) == now && it.steps > 0 }.sumOf { it.steps }
    Text("${walked(d, now)} of ${d.walkGoal} minutes this week" + if (steps > 0) ", $steps steps" else "", style = type.titleMedium)
    if (d.walks.any { week(it.day) < now }) Text("The weeks before: " + (1..4).joinToString(", ") { "${walked(d, now - it)}" } + " minutes", color = muted, style = type.bodyMedium)
}
