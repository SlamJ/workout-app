package com.slamj.stadig

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

@Composable
fun Toggle(title: String, about: String, on: Boolean, set: (Boolean) -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) { Text(title, style = type.titleMedium); Text(about, color = muted) }
    Switch(on, set)
}

@Composable
fun MoreSettings(store: Store) {
    val d = store.data
    Tile {
        Text("Walking minutes a week", style = type.titleMedium)
        Choice(listOf(60, 90, 120, 150, 200), d.walkGoal, { "$it" }) { store.save(d.copy(walkGoal = it)) }
        Text("150 brisk minutes is what health agencies advise. Less is still far better than nothing.", color = muted)
    }
    Tile {
        Toggle("I have osteoporosis", "Only exercises that keep your back long, and none where you easily fall. Has its own progress. Yours waits when you switch.", d.careful) { store.save(d.copy(careful = it)) }
        if (d.careful) CARE.forEach { Text("• $it") }
    }
    Tile {
        Text("Leave out for now", style = type.titleMedium)
        Text("For a sore knee, wrist or back. You get an easier exercise instead, or a pose less, and your progress waits.", color = muted)
        Avoid.entries.filter { !d.careful || it != Avoid.BENDING }.forEach { a ->
            Row(verticalAlignment = Alignment.CenterVertically) { Text(a.label, Modifier.weight(1f)); Switch(a in d.avoid, { store.save(d.copy(avoid = if (it) d.avoid + a else d.avoid - a)) }) }
        }
    }
    Tile { Toggle("I have a resistance band", "Adds five pulling exercises for your upper back, in place of those without a band.", d.band) { store.save(d.copy(band = it)) } }
}
