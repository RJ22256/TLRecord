package com.tlrecord.app.record

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.tlrecord.app.MainActivity
import com.tlrecord.app.R

object Notifications {
    const val CHANNEL_MONITOR = "monitor"
    const val CHANNEL_EVENTS = "events"
    const val ID_FOREGROUND = 1
    private const val BRAND_RED = 0xFFFF4757.toInt()

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_MONITOR, context.getString(R.string.channel_monitor), NotificationManager.IMPORTANCE_LOW)
                .apply { description = context.getString(R.string.channel_monitor_desc); setShowBadge(false) },
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_EVENTS, context.getString(R.string.channel_events), NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = context.getString(R.string.channel_events_desc) },
        )
    }

    private fun openApp(context: Context, username: String? = null, requestCode: Int = 0, showPro: Boolean = false): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .apply {
                if (username != null) putExtra(MainActivity.EXTRA_OPEN_PROFILE, username)
                if (showPro) putExtra(MainActivity.EXTRA_SHOW_PRO, true)
            }
        return PendingIntent.getActivity(
            context, requestCode, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private fun serviceAction(context: Context, action: String, username: String? = null, requestCode: Int): PendingIntent {
        val intent = Intent(context, RecorderService::class.java).setAction(action)
            .apply { if (username != null) putExtra(RecorderService.EXTRA_USERNAME, username) }
        return PendingIntent.getService(
            context, requestCode, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    fun foreground(
        context: Context,
        watching: Int,
        recording: List<String>,
        pollSeconds: Int,
        monitoring: Boolean,
    ): Notification {
        val title = when {
            recording.size == 1 -> "Recording @${recording.first()}"
            recording.size > 1 -> "Recording ${recording.size} LIVEs"
            monitoring -> "Watching $watching ${if (watching == 1) "creator" else "creators"}"
            else -> "Finishing up"
        }
        val text = when {
            recording.size > 1 -> recording.joinToString(" · ") { "@$it" }
            monitoring -> "Checks every ${formatInterval(pollSeconds)} and records when they go LIVE"
            else -> "Saving your recordings"
        }
        return NotificationCompat.Builder(context, CHANNEL_MONITOR)
            .setSmallIcon(R.drawable.ic_stat_rec)
            .setColor(BRAND_RED)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openApp(context))
            .apply {
                if (recording.isNotEmpty()) {
                    addAction(0, "Stop recording", serviceAction(context, RecorderService.ACTION_STOP_ALL_RECORDINGS, requestCode = 10))
                }
                if (monitoring) {
                    addAction(0, "Pause watching", serviceAction(context, RecorderService.ACTION_PAUSE_MONITORING, requestCode = 11))
                }
            }
            .build()
    }

    @SuppressLint("MissingPermission")
    private fun post(context: Context, id: Int, notification: Notification) {
        val allowed = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (allowed) NotificationManagerCompat.from(context).notify(id, notification)
    }

    fun update(context: Context, notification: Notification) = post(context, ID_FOREGROUND, notification)

    fun wentLive(context: Context, username: String, name: String, title: String?, recording: Boolean) {
        val id = 1000 + (username.hashCode() and 0xFFFF)
        val builder = NotificationCompat.Builder(context, CHANNEL_EVENTS)
            .setSmallIcon(R.drawable.ic_stat_rec)
            .setColor(BRAND_RED)
            .setContentTitle(if (recording) "$name is LIVE · recording" else "$name is LIVE")
            .setContentText(title?.takeIf { it.isNotBlank() } ?: "@$username just went LIVE")
            .setAutoCancel(true)
            .setContentIntent(openApp(context, username, id))
        if (!recording) {
            builder.addAction(0, "Record", serviceAction(context, RecorderService.ACTION_RECORD_NOW, username, id))
        }
        post(context, id, builder.build())
    }

    /** A second creator went LIVE while the free plan is already recording someone. */
    fun proLimit(context: Context, username: String, name: String, recordingUser: String) {
        val id = 3000 + (username.hashCode() and 0xFFFF)
        val text = "You're recording @$recordingUser. The free plan records one LIVE at a time; TLRecord Pro records both."
        post(
            context, id,
            NotificationCompat.Builder(context, CHANNEL_EVENTS)
                .setSmallIcon(R.drawable.ic_stat_rec)
                .setColor(BRAND_RED)
                .setContentTitle("$name is LIVE, not recording")
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .setContentIntent(openApp(context, requestCode = id, showPro = true))
                .addAction(0, "Get Pro", openApp(context, requestCode = id + 1, showPro = true))
                .build(),
        )
    }

    fun message(context: Context, title: String, text: String?, username: String? = null) {
        val id = 5000 + ((title + username).hashCode() and 0xFFFF)
        post(
            context, id,
            NotificationCompat.Builder(context, CHANNEL_EVENTS)
                .setSmallIcon(R.drawable.ic_stat_rec)
                .setColor(BRAND_RED)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .setContentIntent(openApp(context, username, id))
                .build(),
        )
    }

    fun formatInterval(seconds: Int): String = when {
        seconds < 60 -> "${seconds}s"
        seconds % 60 == 0 -> "${seconds / 60} min"
        else -> "${seconds / 60}m ${seconds % 60}s"
    }
}
