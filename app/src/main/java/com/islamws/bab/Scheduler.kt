package com.islamws.bab

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

/**
 * The alarm behind a scheduled download. One alarm is enough: it is set for the
 * earliest time in the list, and when it goes the receiver takes everything that
 * is due and sets the next one.
 */
object Scheduler {

    private const val REQUEST = 4102

    fun reschedule(context: Context) {
        try {
            val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val pending = intentFor(context)
            val at = Schedules.nextAt(context)
            manager.cancel(pending)
            if (at <= 0L) return
            val whenAt = at.coerceAtLeast(System.currentTimeMillis() + 1000L)
            if (canBeExact(manager)) {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenAt, pending)
            } else {
                // Without the exact permission Android still wakes for it, within
                // a few minutes: a download starting late is better than none.
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenAt, pending)
            }
        } catch (e: Throwable) {
            CrashLog.record(context, "setting a download alarm", e)
        }
    }

    private fun canBeExact(manager: AlarmManager): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            manager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    private fun intentFor(context: Context): PendingIntent {
        val intent = Intent(context, ScheduleReceiver::class.java)
        return PendingIntent.getBroadcast(
            context,
            REQUEST,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
