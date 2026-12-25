package com.slamj.stadig

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

/** Shows what is new and asks, before anything is downloaded. */
@Composable
fun UpdateButton(m: Updates) {
    val u = m.now; var ask by remember { mutableStateOf<Release?>(null) }
    u.found?.let { Text("Version ${it.name} is ready", style = type.titleMedium) }
    u.problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    FilledTonalButton({ ask = u.found }, enabled = u.step == UpdateStep.FOUND) {
        Text(when (u.step) { UpdateStep.DOWNLOADING -> "Downloading…"; UpdateStep.INSTALLING -> "Installing…"; else -> "Update" })
    }
    ask?.let { r ->
        AlertDialog({ ask = null }, title = { Text("Update to ${r.name}?") }, text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
                Text(r.notes.ifEmpty { "This version has no description." })
                Text("%.1f MB from GitHub. Android asks once more before it installs. The app closes, and your progress stays.".format(java.util.Locale.ENGLISH, r.size / 1e6), color = muted)
            }
        }, confirmButton = { TextButton({ ask = null; m.install(r) }) { Text("Download and install") } }, dismissButton = { TextButton({ ask = null }) { Text("Not now") } })
    }
}

@Composable
fun UpdateSettings(m: Updates) {
    val u = m.now; val context = LocalContext.current; var ask by remember { mutableStateOf(false) }
    Text("Updates", style = type.titleMedium)
    Text("This is version ${BuildConfig.VERSION_NAME}." + if (u.checked && u.found == null) " It is the newest." else "", color = muted)
    if (ask) UpdateKey(m) { ask = false }
    else if (u.step == UpdateStep.OFF) {
        Text("The app can look for new versions when you open it. It asks before it downloads anything.", color = muted)
        OutlinedButton({ ask = true }) { Text("Turn on") }
    } else {
        if (u.found != null) UpdateButton(m)
        else {
            u.problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            OutlinedButton({ m.check() }, enabled = u.step == UpdateStep.IDLE) { Text(if (u.step == UpdateStep.CHECKING) "Checking…" else "Check now") }
        }
        Row {
            if (u.keyRefused) TextButton({ ask = true }) { Text("New key") }
            TextButton({ m.turnOff() }, enabled = u.step == UpdateStep.IDLE || u.step == UpdateStep.FOUND) { Text("Turn off") }
        }
    }
    TextButton({ openReleases(context) }) { Text("Open releases on GitHub") }
}

@Composable
private fun UpdateKey(m: Updates, close: () -> Unit) {
    val context = LocalContext.current; var key by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf<String?>(null) }; var busy by remember { mutableStateOf(false) }
    Text("The releases are private, so the app needs its own key. It can only read this one repository, and stays encrypted on this phone.\n\n1. Tap Make a key and sign in to GitHub. Most of the form is filled in.\n2. Under Repository access, choose Only select repositories, then workout-app.\n3. Check that Contents is on Read-only, and generate the key.\n4. Copy it and paste it here.")
    FilledTonalButton({ runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/settings/personal-access-tokens/new?name=Stadig%20app%20updates&contents=read&expires_in=366"))) } }) { Text("Make a key") }
    OutlinedTextField(key, { key = it; wrong = null }, Modifier.fillMaxWidth(), label = { Text("GitHub key") }, singleLine = true, isError = wrong != null, supportingText = wrong?.let { { Text(it) } },
        visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button({ busy = true; m.turnOn(key) { busy = false; wrong = it; if (it == null) close() } }, enabled = key.isNotBlank() && !busy) { Text(if (busy) "Checking…" else "Save key") }
        TextButton(close) { Text("Cancel") }
    }
}

/** In the GitHub app, which is signed in and can see the private repository. Without it, in the browser. */
private fun openReleases(context: Context) {
    val page = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/SlamJ/workout-app/releases"))
    try { context.startActivity(Intent(page).setPackage("com.github.android")) } catch (e: ActivityNotFoundException) { runCatching { context.startActivity(page) } }
}
