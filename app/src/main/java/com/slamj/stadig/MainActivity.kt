package com.slamj.stadig

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import android.util.AtomicFile
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File
import java.time.LocalDate

/** Everything the app knows, in one file on the phone. */
class Store(context: Context) {
    private val file = AtomicFile(File(context.filesDir, "stadig.json"))
    var data by mutableStateOf(if (file.baseFile.exists()) readData(String(file.readFully())) else Data())
        private set

    fun save(d: Data) {
        data = d
        val out = file.startWrite()
        try { out.write(d.toJson().toByteArray()); file.finishWrite(out) } catch (e: Exception) { file.failWrite(out); throw e }
    }

    /** Saves after every exercise, so nothing is lost when you stop halfway. Returns what happens next time. */
    fun record(session: Long, yoga: Boolean, p: Planned, done: List<Int>, feel: Feel, finished: Boolean, keep: Boolean = false): String {
        val today = today()
        val (place, text) = if (keep) p.place.copy(day = today) to "Short and done. Next time goes on where you were." else data.after(p, done, feel, today)
        val old = data.log.lastOrNull { it.id == session } ?: Session(session, today, yoga, false, emptyList())
        val new = old.copy(finished = finished, entries = old.entries + Entry(p.ladder.id, p.place.step, p.place.target, done, feel))
        save(data.copy(places = data.places + (p.key() to place), log = data.log.filter { it.id != session } + new))
        return text
    }
}

fun today() = LocalDate.now().toEpochDay()

sealed interface Page {
    data object Home : Page
    data class Strength(val plan: List<Planned>, val session: Long, val short: Boolean) : Page
    data class Yoga(val short: Boolean) : Page
    data class Detail(val ladder: Ladder) : Page
    data class Try(val test: Test) : Page
    data object Settings : Page
}

class StadigApp : Application() {
    lateinit var updates: Updates; lateinit var store: Store; lateinit var walker: Walker
    override fun onCreate() { super.onCreate(); store = Store(this); walker = Walker(this); Reminder.set(this, store.data); updates = Updates(this, CoroutineScope(SupervisorJob() + Dispatchers.Main)) }
}

class MainActivity : ComponentActivity() {
    private fun bars() { enableEdgeToEdge(); window.isNavigationBarContrastEnforced = false }

    /** Dark mode may switch in the middle of a session. The session goes on, only the colours change. */
    override fun onConfigurationChanged(newConfig: Configuration) { super.onConfigurationChanged(newConfig); bars() }

    private val updates get() = (application as StadigApp).updates
    override fun onStart() { super.onStart(); updates.shown(); (application as StadigApp).walker.shown(); Reminder.clear(this) }
    override fun onStop() { super.onStop(); updates.hidden() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        bars()
        val store = (application as StadigApp).store
        setContent { Theme { Surface(color = MaterialTheme.colorScheme.background) { App(store) } } }
    }
}

@Composable
fun Theme(content: @Composable () -> Unit) {
    val colors = if (isSystemInDarkTheme()) darkColorScheme(
        primary = Color(0xFF9CCDB9), onPrimary = Color(0xFF0B3529), primaryContainer = Color(0xFF24493D), onPrimaryContainer = Color(0xFFD3EBE0),
        secondaryContainer = Color(0xFF33443D), onSecondaryContainer = Color(0xFFDCE8E1),
        tertiary = Color(0xFFF2A48F), background = Color(0xFF161B19), onBackground = Color(0xFFE9E7E0), surface = Color(0xFF161B19), onSurface = Color(0xFFE9E7E0),
        surfaceVariant = Color(0xFF404C46), onSurfaceVariant = Color(0xFFBCC4BF), surfaceContainer = Color(0xFF1E2522), surfaceContainerHighest = Color(0xFF242C29), surfaceContainerHigh = Color(0xFF242C29),
    ) else lightColorScheme(
        primary = Color(0xFF2F5D50), onPrimary = Color.White, primaryContainer = Color(0xFFD5E6DC), onPrimaryContainer = Color(0xFF173A30),
        secondaryContainer = Color(0xFFDDE8DF), onSecondaryContainer = Color(0xFF1F3B32),
        tertiary = Color(0xFFB4492F), background = Color(0xFFF3EEE4), onBackground = Color(0xFF23302B), surface = Color(0xFFF3EEE4), onSurface = Color(0xFF23302B),
        surfaceVariant = Color(0xFFE3DCCE), onSurfaceVariant = Color(0xFF55605A), surfaceContainer = Color(0xFFEAE4D7), surfaceContainerHighest = Color(0xFFFFFDF8), surfaceContainerHigh = Color(0xFFFBF8F2),
    )
    MaterialTheme(colors, content = content)
}

@Composable
fun App(store: Store) {
    var page by remember { mutableStateOf<Page>(Page.Home) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val home = { page = Page.Home }
    if (!store.data.started) { Welcome(store); return }
    when (val p = page) {
        is Page.Strength -> StrengthScreen(store, p, home)
        is Page.Yoga -> YogaScreen(store, p.short, home)
        is Page.Detail -> DetailScreen(store, p.ladder, home)
        is Page.Try -> TryScreen(store, p.test, home)
        Page.Settings -> SettingsScreen(store, home)
        Page.Home -> Scaffold(bottomBar = {
            NavigationBar {
                listOf("Today" to Icons.Rounded.WbSunny, "Progress" to Icons.Rounded.Stairs, "Check" to Icons.Rounded.FactCheck).forEachIndexed { i, (name, icon) ->
                    NavigationBarItem(tab == i, { tab = i }, { Icon(icon, null) }, label = { Text(name) })
                }
            }
        }) { pad ->
            val m = Modifier.padding(pad)
            when (tab) {
                0 -> TodayScreen(store, m, { page = it }, { tab = 2 })
                1 -> ProgressScreen(store, m) { page = Page.Detail(it) }
                else -> CheckScreen(store, m) { page = Page.Try(it) }
            }
        }
    }
}
