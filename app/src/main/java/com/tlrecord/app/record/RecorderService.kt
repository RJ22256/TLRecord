package com.tlrecord.app.record

import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.tlrecord.app.container
import com.tlrecord.app.data.LiveStatus
import com.tlrecord.app.data.Profile
import com.tlrecord.app.pro.ProLimits
import com.tlrecord.app.tiktok.TikTokException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

/**
 * Runs while TLRecord is watching creators or recording. It checks each creator on the watchlist,
 * starts a recording when one goes LIVE, and keeps the phone awake just enough to do that.
 */
class RecorderService : LifecycleService() {

    companion object {
        const val ACTION_SYNC = "com.tlrecord.SYNC"
        const val ACTION_RECORD_NOW = "com.tlrecord.RECORD_NOW"
        const val ACTION_STOP_RECORDING = "com.tlrecord.STOP_RECORDING"
        const val ACTION_STOP_ALL_RECORDINGS = "com.tlrecord.STOP_ALL_RECORDINGS"
        const val ACTION_PAUSE_MONITORING = "com.tlrecord.PAUSE_MONITORING"
        const val ACTION_SAVE_LINK = "com.tlrecord.SAVE_LINK"
        const val EXTRA_USERNAME = "username"
        const val EXTRA_TEXT = "text"
        private const val TAG = "TLRecord"

        private fun send(context: Context, intent: Intent) {
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (e: Exception) {
                Log.w(TAG, "Couldn't start the recorder", e)
            }
        }

        /** Starts or stops the service to match the current settings and watchlist. */
        fun sync(context: Context) =
            send(context, Intent(context, RecorderService::class.java).setAction(ACTION_SYNC))

        fun recordNow(context: Context, username: String) = send(
            context,
            Intent(context, RecorderService::class.java).setAction(ACTION_RECORD_NOW).putExtra(EXTRA_USERNAME, username),
        )

        fun stopRecording(context: Context, username: String) = send(
            context,
            Intent(context, RecorderService::class.java).setAction(ACTION_STOP_RECORDING).putExtra(EXTRA_USERNAME, username),
        )

        fun saveLink(context: Context, text: String) = send(
            context,
            Intent(context, RecorderService::class.java).setAction(ACTION_SAVE_LINK).putExtra(EXTRA_TEXT, text),
        )
    }

    private val app get() = applicationContext.container
    private val main = Handler(Looper.getMainLooper())
    private val recordings = ConcurrentHashMap<String, Job>()
    private val downloads = ConcurrentHashMap<String, Job>()
    private val announcedLive = mutableSetOf<String>()
    private val waitingNotified = mutableSetOf<String>()
    private var monitor: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var inForeground = false

    override fun onCreate() {
        super.onCreate()
        app.serviceRunning = true
        Notifications.ensureChannels(this)
        // React to the monitoring switch and watchlist changes while running.
        lifecycleScope.launch {
            app.store.state
                .map { Triple(it.settings.monitoring, it.profiles.size, it.settings.pollSeconds) }
                .distinctUntilChanged()
                .collect {
                    syncMonitor()
                    refresh()
                }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (!goForeground()) {
            stopSelf()
            return START_NOT_STICKY
        }
        val username = intent?.getStringExtra(EXTRA_USERNAME)
        when (intent?.action) {
            ACTION_RECORD_NOW -> username?.let { startRecording(it, manual = true) }
            ACTION_STOP_RECORDING -> username?.let { recordings[it]?.cancel() }
            ACTION_STOP_ALL_RECORDINGS -> recordings.values.forEach { it.cancel() }
            ACTION_PAUSE_MONITORING -> app.store.updateSettings { it.copy(monitoring = false) }
            ACTION_SAVE_LINK -> intent.getStringExtra(EXTRA_TEXT)?.let { saveLink(it) }
        }
        syncMonitor()
        refresh()
        return START_STICKY
    }

    override fun onDestroy() {
        app.serviceRunning = false
        MonitorAlarmReceiver.cancel(this)
        releaseWakeLock()
        if (app.checkLock.isHeld) app.checkLock.release()
        super.onDestroy()
    }

    private fun goForeground(): Boolean {
        val s = app.store.state.value
        val notification = Notifications.foreground(this, s.profiles.size, recordings.keys.toList(), s.settings.pollSeconds, s.settings.monitoring)
        return try {
            val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
            ServiceCompat.startForeground(this, Notifications.ID_FOREGROUND, notification, type)
            inForeground = true
            true
        } catch (e: Exception) {
            Log.w(TAG, "Not allowed to run in the foreground right now", e)
            false
        }
    }

    private fun shouldMonitor(): Boolean {
        val s = app.store.state.value
        return s.settings.monitoring && s.profiles.isNotEmpty()
    }

    private fun syncMonitor() {
        if (shouldMonitor()) {
            if (monitor?.isActive != true) monitor = lifecycleScope.launch { monitorLoop() }
        } else {
            monitor?.cancel()
            monitor = null
            MonitorAlarmReceiver.cancel(this)
        }
    }

    /** Updates the notification and wake lock, and stops the service when there's nothing left to do. */
    private fun refresh() {
        main.post {
            val busy = monitor?.isActive == true || recordings.isNotEmpty() || downloads.isNotEmpty()
            if (!busy) {
                releaseWakeLock()
                if (inForeground) ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                inForeground = false
                stopSelf()
                return@post
            }
            // Keep the CPU awake only while a stream is being saved; checks use short wake-ups.
            if (recordings.isNotEmpty() || downloads.isNotEmpty()) acquireWakeLock() else releaseWakeLock()
            val s = app.store.state.value
            Notifications.update(
                this,
                Notifications.foreground(this, s.profiles.size, recordings.keys.sorted(), s.settings.pollSeconds, monitor?.isActive == true),
            )
        }
    }

    private suspend fun monitorLoop() {
        while (currentCoroutineContext().isActive) {
            val state = app.store.state.value
            app.checkLock.acquire(2 * 60_000L)
            try {
                for (profile in state.profiles) {
                    check(profile)
                    delay(400)
                }
            } finally {
                if (app.checkLock.isHeld) app.checkLock.release()
            }
            refresh()
            val waitMs = state.settings.pollSeconds.coerceIn(20, 3_600) * 1_000L
            // While the screen is on the timer below fires on time; while the phone sleeps,
            // the alarm wakes it (Android may batch these when the phone is idle).
            MonitorAlarmReceiver.schedule(this, waitMs)
            withTimeoutOrNull(waitMs) { app.monitorTicks.receive() }
        }
    }

    private suspend fun check(profile: Profile) {
        if (app.demoMode) return
        val store = app.store
        val previous = store.live.value[profile.username]
        try {
            val room = app.tiktok.lookup(profile.username)
            val live = room.isLive
            store.setLive(LiveStatus(profile.username, live, room.roomId, room.title, room.viewers, room.coverUrl))
            if (room.nickname.isNotBlank() && (room.nickname != profile.nickname || room.avatarUrl != profile.avatarUrl)) {
                store.updateProfile(profile.username) {
                    it.copy(nickname = room.nickname, avatarUrl = room.avatarUrl ?: it.avatarUrl)
                }
            }
            if (live) {
                store.updateProfile(profile.username) { it.copy(lastLiveAt = System.currentTimeMillis()) }
                val willRecord = profile.autoRecord
                if (announcedLive.add(profile.username) && store.settings.notifyOnLive) {
                    Notifications.wentLive(this, profile.username, profile.displayName, room.title, willRecord)
                }
                if (willRecord) startRecording(profile.username, manual = false)
            } else {
                announcedLive.remove(profile.username)
                waitingNotified.remove(profile.username)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val message = (e as? TikTokException)?.message ?: "Couldn't check: ${e.message ?: e.javaClass.simpleName}"
            store.setLive(
                LiveStatus(
                    profile.username,
                    isLive = recordings.containsKey(profile.username) && previous?.isLive == true,
                    roomId = previous?.roomId,
                    error = message,
                ),
            )
        }
    }

    private fun startRecording(username: String, manual: Boolean) {
        if (recordings.containsKey(username)) return
        if (!app.pro.isPro.value && recordings.size >= ProLimits.FREE_SIMULTANEOUS_RECORDINGS) {
            // Free plan: one LIVE at a time. Flag it so the app can explain, and nudge once.
            app.store.live.value[username]?.let { app.store.setLive(it.copy(waitingForPro = true)) }
            if (manual || waitingNotified.add(username)) {
                val name = app.store.profile(username)?.displayName ?: "@$username"
                Notifications.proLimit(this, username, name, recordings.keys.first())
            }
            return
        }
        waitingNotified.remove(username)
        val job = lifecycleScope.launch {
            try {
                val parts = app.recorder.record(username)
                if (parts == 0 && manual) {
                    Notifications.message(this@RecorderService, "@$username isn't LIVE", "TLRecord will record them when they go LIVE if auto-record is on.", username)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Notifications.message(this@RecorderService, "Couldn't record @$username", e.message, username)
            }
        }
        recordings[username] = job
        job.invokeOnCompletion {
            recordings.remove(username)
            refresh()
        }
        refresh()
    }

    private fun saveLink(text: String) {
        if (downloads.containsKey(text)) return
        val job = lifecycleScope.launch {
            try {
                val saved = app.recorder.saveLink(text)
                Notifications.message(this@RecorderService, "Saved to your library", saved.title.ifBlank { "@${saved.username}" })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Notifications.message(this@RecorderService, "Couldn't save that link", e.message)
            }
        }
        downloads[text] = job
        job.invokeOnCompletion {
            downloads.remove(text)
            refresh()
        }
        refresh()
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val power = getSystemService(PowerManager::class.java)
        wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TLRecord:record").apply {
            setReferenceCounted(false)
            acquire(6 * 60 * 60 * 1000L)
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }
}
