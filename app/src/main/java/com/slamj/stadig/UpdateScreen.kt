package com.slamj.stadig

import androidx.compose.material3.*
import androidx.compose.runtime.Composable

private const val WHAT = "Stadig closes for a moment to update. Then open it again. Your progress stays."

/** Once each time the app starts. After Later, the button on the Today page stays. */
@Composable
fun UpdatePopup(m: Updates) {
    val r = m.now.found ?: return
    if (m.now.step == UpdateStep.FOUND && !m.asked) AlertDialog({ m.asked = true }, title = { Text("A new version is ready") }, text = { Text(WHAT, style = type.bodyLarge) },
        confirmButton = { Button({ m.asked = true; m.install(r) }) { Text("Update") } }, dismissButton = { TextButton({ m.asked = true }) { Text("Later") } })
}

/** One tap does it all. */
@Composable
fun UpdateButton(m: Updates) {
    val u = m.now; val r = u.found ?: return
    Text("A new version is ready", style = type.titleMedium)
    Text(WHAT, color = muted)
    u.problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    BigButton(when (u.step) { UpdateStep.DOWNLOADING, UpdateStep.INSTALLING -> "Updating…"; else -> "Update" }, enabled = u.step == UpdateStep.FOUND) { m.install(r) }
}

@Composable
fun UpdateSettings(m: Updates) {
    val u = m.now
    Toggle("Look for updates", "Tells you when there is a new version. You only tap Update.", m.auto) { m.automatic(it) }
    Text("This is version ${BuildConfig.VERSION_NAME}." + if (u.checked && u.found == null) " It is the newest." else "", color = muted)
    if (u.found != null) UpdateButton(m)
    else {
        u.problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        OutlinedButton({ m.check() }, enabled = u.step == UpdateStep.IDLE) { Text(if (u.step == UpdateStep.CHECKING) "Checking…" else "Check now") }
    }
}
