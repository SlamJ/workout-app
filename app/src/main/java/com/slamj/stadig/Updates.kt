package com.slamj.stadig

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.SystemClock
import androidx.compose.runtime.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONException
import java.io.File
import java.io.IOException

/** FOUND: there is a new version, and nothing of it is on the phone until you say so. */
enum class UpdateStep { OFF, IDLE, CHECKING, FOUND, DOWNLOADING, INSTALLING }
/** [found] is the new version. [checked]: GitHub has answered since the app started. */
data class Update(val step: UpdateStep = UpdateStep.OFF, val found: Release? = null, val problem: String? = null, val keyRefused: Boolean = false, val checked: Boolean = false)

/** Looks for new versions on GitHub. Only when you agree does it fetch one and hand it to Android, which asks once more. Without a key it never goes to GitHub. */
class Updates(private val app: StadigApp, private val scope: CoroutineScope) {
    var now by mutableStateOf(Update()); private set
    private val kept = app.getSharedPreferences("updates", Context.MODE_PRIVATE)
    /** Encrypted. */
    private var key: String?
        get() = kept.getString("key", null)
        set(v) = kept.edit().putString("key", v).apply()
    private val gate = Mutex()
    private val apk = File(app.cacheDir, "update.apk")
    private val github = GitHub(BuildConfig.UPDATE_API) { key?.let(Secret::open) }
    private var lookedAt: Long? = null
    private var session = -1
    // Changed by the activity, on the main thread.
    private var visible = false

    /** Nothing is kept from the last time: a download is small. */
    private val ready = scope.launch(Dispatchers.IO) { apk.delete(); if (key != null) now = Update(UpdateStep.IDLE) }

    fun shown() { visible = true; scope.launch { look(false) } }
    fun hidden() { visible = false }
    fun check() = scope.launch { look(true) }

    /** [asked]: you pressed the button. Otherwise it looks at most every few hours, and says nothing when there is no connection. */
    private suspend fun look(asked: Boolean) = withContext(Dispatchers.IO) {
        ready.join()
        gate.withLock {
            val before = now
            if (before.step != UpdateStep.IDLE && before.step != UpdateStep.FOUND) return@withLock
            if (!asked && lookedAt.let { it != null && SystemClock.elapsedRealtime() - it < EVERY }) return@withLock
            if (before.step == UpdateStep.IDLE) now = before.copy(step = UpdateStep.CHECKING)
            now = try {
                val r = github.newest(); lookedAt = SystemClock.elapsedRealtime()
                if (r == null || r.number <= BuildConfig.VERSION_CODE) Update(UpdateStep.IDLE, checked = true) else Update(UpdateStep.FOUND, r, checked = true)
            } catch (e: Exception) {
                if (e !is IOException && e !is JSONException) { now = before; throw e }
                val refused = GitHub.refused(e)
                before.copy(problem = if (e is WebError && (asked || refused)) e.message else if (asked) "Can't reach GitHub. Try again later." else null, keyRefused = refused)
            }
        }
    }

    /** Tries the key before it keeps it. */
    fun turnOn(text: String, said: (String?) -> Unit) = scope.launch {
        val key = text.trim()
        if (!GitHub.isKey(key)) { said("This doesn't look like a GitHub key. It starts with github_pat_."); return@launch }
        val wrong = withContext(Dispatchers.IO) { try { GitHub(BuildConfig.UPDATE_API) { key }.newest(); null } catch (e: Exception) { if (GitHub.refused(e)) e.message else if (e is IOException || e is JSONException) null else throw e } }
        if (wrong != null) { said(wrong); return@launch }
        gate.withLock { withContext(Dispatchers.IO) { this@Updates.key = Secret.lock(key) }; now = Update(UpdateStep.IDLE) }
        said(null); look(true)
    }
    fun turnOff() = scope.launch { gate.withLock { withContext(Dispatchers.IO) { key = null; apk.delete() }; now = Update() } }

    /** You agreed to this version. Fetches it, checks it and hands it to Android. */
    fun install(r: Release) = scope.launch { gate.withLock { withContext(Dispatchers.IO) {
        val before = now.copy(problem = null)
        if (before.step != UpdateStep.FOUND || before.found !== r) return@withContext
        try {
            now = before.copy(step = UpdateStep.DOWNLOADING)
            github.fetch(r, apk)
            if (versionOf(apk) != r.number) { apk.delete(); throw WebError("The new version isn't what GitHub says it is. It was not installed.") }
        } catch (e: IOException) { now = before.copy(problem = if (e is WebError) e.message else "The download didn't work. Try again later.", keyRefused = GitHub.refused(e)); return@withContext }
        now = before.copy(step = UpdateStep.INSTALLING)
        val installer = app.packageManager.packageInstaller
        try {
            session = -1
            installer.mySessions.forEach { runCatching { installer.abandonSession(it.sessionId) } }
            session = installer.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(app.packageName); setSize(apk.length())
                // Never without a question from Android itself.
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED)
            })
            installer.openSession(session).use { s ->
                s.openWrite("app", 0, apk.length()).use { out -> apk.inputStream().use { it.copyTo(out) }; s.fsync(out) }
                s.commit(PendingIntent.getBroadcast(app, session, Intent(app, InstallResult::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE).intentSender)
            }
        } catch (e: Exception) {
            if (e !is IOException && e !is RuntimeException || e is CancellationException) throw e
            runCatching { installer.abandonSession(session) }; now = before.copy(problem = "Android couldn't start the update.")
        }
    } } }

    /** What Android says about the update. */
    internal fun result(i: Intent) {
        if (i.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1) != session) return
        when (i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_SUCCESS -> {}
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                now = now.copy(step = UpdateStep.FOUND)
                val ask = i.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                // Cleared, or Android shows again where you left the question the last time.
                if (visible && ask != null) app.startActivity(ask.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)) else runCatching { app.packageManager.packageInstaller.abandonSession(session) }
            }
            PackageInstaller.STATUS_FAILURE_CONFLICT, PackageInstaller.STATUS_FAILURE_INCOMPATIBLE, PackageInstaller.STATUS_FAILURE_INVALID -> { apk.delete(); now = Update(UpdateStep.IDLE, problem = "Android didn't accept the new version.") }
            PackageInstaller.STATUS_FAILURE_STORAGE -> now = now.copy(step = UpdateStep.FOUND, problem = "There is not enough space on this phone.")
            else -> now = now.copy(step = UpdateStep.FOUND)
        }
    }

    /** The version inside an APK of this app, or 0. Android checks the signature when it installs. */
    private fun versionOf(f: File) = if (!f.exists()) 0 else app.packageManager.getPackageArchiveInfo(f.path, 0)?.takeIf { it.packageName == app.packageName }?.longVersionCode?.toInt() ?: 0

    private companion object { const val EVERY = 6 * 3600_000L }
}

class InstallResult : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = (context.applicationContext as StadigApp).updates.result(intent)
}
