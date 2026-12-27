package com.slamj.stadig

import android.app.*
import android.content.*
import java.time.*

/** One notification on each training day, at the time you picked. It wakes the phone only then, for a moment. */
class Reminder : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val d = (c.applicationContext as StadigApp).store.data
        if (i.action == ASK && d.reminder >= 0 && remind(d, today())) {
            val yoga = yogaNext(d.log, today(), d.goal)
            val note = notification(c, "workout", "Workout reminder", if (yoga) "Time for some yoga?" else "Time for some strength and balance?", NotificationManager.IMPORTANCE_DEFAULT)
                .setContentText("Ten minutes count too.").setAutoCancel(true).build()
            c.getSystemService(NotificationManager::class.java).notify(2, note)
        }
        set(c, d)
    }

    companion object {
        private const val ASK = "com.slamj.stadig.REMIND"
        /** Also after a restart of the phone, an update or a new time zone, which all clear or shift alarms. */
        fun set(c: Context, d: Data) {
            // The channel of older versions made no sound, and Android does not let an app change that.
            c.getSystemService(NotificationManager::class.java).deleteNotificationChannel("reminder")
            val alarms = c.getSystemService(AlarmManager::class.java)
            val ask = PendingIntent.getBroadcast(c, 0, Intent(c, Reminder::class.java).setAction(ASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            if (d.reminder < 0) { alarms.cancel(ask); return }
            val now = ZonedDateTime.now(); val at = LocalTime.of(d.reminder / 60, d.reminder % 60)
            val from = now.toLocalDate().toEpochDay() + if (now.with(at) > now) 0 else 1
            val next = LocalDate.ofEpochDay(trainingDay(d.days, from)).atTime(at).atZone(now.zone)
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.toInstant().toEpochMilli(), ask)
        }
        fun clear(c: Context) = c.getSystemService(NotificationManager::class.java).cancel(2)
    }
}
