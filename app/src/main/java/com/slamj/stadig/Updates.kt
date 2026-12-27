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
import java.security.KeyStore

enum class UpdateStep { IDLE, CHECKING, FOUND, DOWNLOADING, INSTALLING }
/** [found] is the new version. [checked]: GitHub has answered since the app started. */
data class Update(val step: UpdateStep = UpdateStep.IDLE, val found: Release? = null, val problem: String? = null, val checked: Boolean = false)

/** Looks for new versions on GitHub. Only when you press Update does it fetch one and hand it to Android. Switched off, it goes to GitHub only when you press Check now. */
class Updates(private val app: StadigApp, private val scope: CoroutineScope) {
    var now by mutableStateOf(Update()); private set
    private val kept = app.getSharedPreferences("updates", Context.MODE_PRIVATE)
    /** Whether the app looks for new versions when you open it. */
    var auto by mutableStateOf(kept.getBoolean("auto", true)); private set
    /** The popup was answered. */
    var asked by mutableStateOf(false)
    private val gate = Mutex()
    private val apk = File(app.cacheDir, "update.apk")
    private val github = GitHub(BuildConfig.UPDATE_API)
    private var lookedAt: Long? = null
    private var session = -1
    // Changed by the activity, on the main thread.
    private var visible = false

    /** Nothing is kept from the last time: a download is small. */
    private val ready = scope.launch(Dispatchers.IO) {
        apk.delete()
        // Older versions kept a key for GitHub.
        if (kept.contains("key")) { kept.edit().remove("key").apply(); runCatching { KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry("stadig") } }
    }

    fun shown() { visible = true; if (auto) scope.launch { look(false) } }
    fun hidden() { visible = false }
    fun automatic(on: Boolean) { auto = on; kept.edit().putBoolean("auto", on).apply(); if (on) scope.launch { look(false) } }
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
                before.copy(step = if (before.found != null) UpdateStep.FOUND else UpdateStep.IDLE, problem = if (!asked) null else if (e is WebError) e.message else "Can't look for updates right now. Is the phone online?")
            }
        }
    }

    /** Fetches this version, checks it and hands it to Android. */
    fun install(r: Release) = scope.launch { gate.withLock { withContext(Dispatchers.IO) {
        val before = now.copy(problem = null)
        if (before.step != UpdateStep.FOUND || before.found !== r) return@withContext
        try {
            now = before.copy(step = UpdateStep.DOWNLOADING)
            github.fetch(r, apk)
            if (versionOf(apk) != r.number) { apk.delete(); throw WebError("The new version isn't right. It was not installed.") }
        } catch (e: IOException) { now = before.copy(problem = if (e is WebError) e.message else "The download didn't work. Try again later."); return@withContext }
        now = before.copy(step = UpdateStep.INSTALLING)
        val installer = app.packageManager.packageInstaller
        try {
            session = -1
            installer.mySessions.forEach { runCatching { installer.abandonSession(it.sessionId) } }
            session = installer.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(app.packageName); setSize(apk.length())
                // You have pressed Update, so one more question is not needed. Android can still decide to ask.
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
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

    private companion object { const val EVERY = 6 * 3600_000L; }
}

class InstallResult : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = (context.applicationContext as StadigApp).updates.result(intent)
}
