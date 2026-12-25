package com.slamj.stadig

import android.app.*
import android.content.*
import java.time.*

/** At most one quiet notification a day, and only when a session makes sense. It wakes the phone once, for a moment. */
class Reminder : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val d = (c.applicationContext as StadigApp).store.data
        if (i.action == ASK && d.reminder >= 0 && remind(d, today())) {
            val yoga = yogaNext(d.log, today(), d.goal)
            val note = notification(c, "reminder", "Reminder", if (yoga) "Time for some yoga?" else "Time for some strength and balance?")
                .setContentText("Ten minutes count too.").setAutoCancel(true).build()
            c.getSystemService(NotificationManager::class.java).notify(2, note)
        }
        set(c, d)
    }

    companion object {
        private const val ASK = "com.slamj.stadig.REMIND"
        /** Also after a restart of the phone, an update or a new time zone, which all clear or shift alarms. */
        fun set(c: Context, d: Data) {
            val alarms = c.getSystemService(AlarmManager::class.java)
            val ask = PendingIntent.getBroadcast(c, 0, Intent(c, Reminder::class.java).setAction(ASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            if (d.reminder < 0) { alarms.cancel(ask); return }
            val now = ZonedDateTime.now(); val at = LocalTime.of(d.reminder / 60, d.reminder % 60)
            val next = now.with(at).let { if (it > now) it else now.plusDays(1).with(at) }
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.toInstant().toEpochMilli(), ask)
        }
        fun clear(c: Context) = c.getSystemService(NotificationManager::class.java).cancel(2)
    }
}
