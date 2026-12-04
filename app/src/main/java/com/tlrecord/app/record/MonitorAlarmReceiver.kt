package com.tlrecord.app.record

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import com.tlrecord.app.container

/**
 * Wakes the phone for the next check while it's asleep. Android may space these out when the
 * phone is idle, which is the trade for not keeping the CPU awake between checks.
 */
class MonitorAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val c = context.container
        // Keep the CPU up until the watch loop has run its check; it releases the lock itself.
        c.checkLock.acquire(60_000)
        if (c.serviceRunning && c.monitorTicks.trySend(Unit).isSuccess) return
        RecorderService.sync(context)
    }

    companion object {
        private fun pending(context: Context): PendingIntent = PendingIntent.getBroadcast(
            context, 0, Intent(context, MonitorAlarmReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        fun schedule(context: Context, delayMs: Long) {
            val alarms = context.getSystemService(AlarmManager::class.java) ?: return
            runCatching {
                alarms.setAndAllowWhileIdle(
                    AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    SystemClock.elapsedRealtime() + delayMs,
                    pending(context),
                )
            }
        }

        fun cancel(context: Context) {
            context.getSystemService(AlarmManager::class.java)?.cancel(pending(context))
        }
    }
}
