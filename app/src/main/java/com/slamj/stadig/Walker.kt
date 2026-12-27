package com.slamj.stadig

import android.Manifest.permission.ACTIVITY_RECOGNITION
import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.content.pm.ServiceInfo
import android.hardware.*
import androidx.compose.runtime.*
import kotlinx.coroutines.*

/**
 * One walk at a time. The time needs no battery: only the moment you began is kept.
 * The steps come from the phone's own step counter, which hands them over in batches every few minutes.
 * There is no GPS, and nothing keeps the phone awake.
 */
class Walker(private val app: StadigApp) {
    private val kept = app.getSharedPreferences("walk", Context.MODE_PRIVATE)
    /** When the walk began, or 0 when there is none. */
    var start by mutableLongStateOf(kept.getLong("start", 0)); private set
    private val sum = StepSum(kept.getInt("steps", 0), kept.getLong("last", -1))
    /** -1 when the steps are not counted. */
    var steps by mutableIntStateOf(if (sum.last >= 0) sum.total else -1); private set
    internal var service: WalkService? = null

    val canCount get() = app.getSystemService(SensorManager::class.java).getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null

    fun begin() { sum.total = 0; sum.last = -1; steps = -1; start = System.currentTimeMillis(); keep(); shown() }

    /** Starts counting, also again after the phone was restarted during a walk. */
    fun shown() {
        if (start == 0L || System.currentTimeMillis() - start > LONGEST) return
        service?.flush()
        if (service == null && app.checkSelfPermission(ACTIVITY_RECOGNITION) == PERMISSION_GRANTED)
            runCatching { app.startForegroundService(Intent(app, WalkService::class.java)) }
    }

    internal fun count(n: Long) { if (start == 0L) return; sum.add(n); steps = sum.total; keep() }
    private fun keep() = kept.edit().putLong("start", start).putInt("steps", sum.total).putLong("last", sum.last).apply()

    /** Minutes and steps. Gives the phone a moment to hand over the last steps. The walk goes on until [end]. */
    suspend fun result(): Pair<Int, Int> {
        val minutes = ((System.currentTimeMillis() - start) / 60_000f).let(Math::round)
        if (service != null) { service?.flush(); delay(700) }
        return minutes to steps
    }
    fun end() { start = 0; keep(); app.stopService(Intent(app, WalkService::class.java)) }

    companion object { const val LONGEST = 4 * 3600_000L }
}

/** Keeps the step counter on during a walk, and shows the time on the lock screen. */
class WalkService : Service(), SensorEventListener {
    private val walker get() = (application as StadigApp).walker
    private val sensors by lazy { getSystemService(SensorManager::class.java) }
    override fun onBind(i: Intent?) = null

    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        // Android itself counts up the time in the notification, so the app sleeps.
        val note = notification(this, "walk", "Walk", "Walking").setWhen(walker.start).setShowWhen(true).setUsesChronometer(true).setOngoing(true).setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE).setCategory(Notification.CATEGORY_WORKOUT).build()
        try { startForeground(1, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH) } catch (e: Exception) { stopSelf(); return START_NOT_STICKY }
        if (walker.start == 0L) { stopSelf(); return START_NOT_STICKY }
        if (walker.service == null) {
            walker.service = this
            sensors.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)?.let { sensors.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL, 5 * 60_000_000) }
        }
        return START_STICKY
    }

    fun flush() { sensors.flush(this) }
    override fun onSensorChanged(e: SensorEvent) {
        walker.count(e.values[0].toLong())
        // A forgotten walk does not go on for ever.
        if (System.currentTimeMillis() - walker.start > Walker.LONGEST) stopSelf()
    }
    override fun onAccuracyChanged(s: Sensor?, a: Int) {}
    override fun onDestroy() { sensors.unregisterListener(this); walker.service = null }
}

/** A notification that opens the app. It is quiet unless [importance] says otherwise. */
fun notification(c: Context, channel: String, name: String, title: String, importance: Int = NotificationManager.IMPORTANCE_LOW): Notification.Builder {
    c.getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(channel, name, importance))
    val open = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
    return Notification.Builder(c, channel).setSmallIcon(R.drawable.ic_foreground).setContentTitle(title).setContentIntent(open).setColor(0xFF2F5D50.toInt())
}
