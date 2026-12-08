package com.tlrecord.app.record

import com.tlrecord.app.data.Profile
import com.tlrecord.app.data.Recording
import com.tlrecord.app.data.RecordingProgress
import com.tlrecord.app.data.RecordingSource
import com.tlrecord.app.data.RecordingState
import com.tlrecord.app.data.Store
import com.tlrecord.app.tiktok.LiveSession
import com.tlrecord.app.tiktok.TikTokClient
import com.tlrecord.app.tiktok.TikTokException
import com.tlrecord.app.tiktok.TikTokParsers
import com.tlrecord.app.tiktok.TikTokClient.Companion.USER_AGENT
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/** Records LIVEs and saves public videos into the library. */
class LiveRecorder(
    private val store: Store,
    private val tiktok: TikTokClient,
    private val streamHttp: OkHttpClient,
    private val links: VideoLinks,
    private val directory: () -> File,
    private val remuxer: Remuxer,
    private val scope: CoroutineScope,
) {
    companion object {
        /** Anything smaller is a failed connection, not a recording. */
        private const val MIN_BYTES = 96L * 1024
        private val stampFormat get() = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
    }

    /**
     * Records [username] until their LIVE ends or the coroutine is cancelled.
     * If the stream drops while they're still on air, a new part is started.
     * Returns the number of parts saved. Throws [TikTokException] if they can't be recorded at all.
     */
    suspend fun record(username: String): Int {
        var parts = 0
        var offlineChecks = 0
        var emptyParts = 0
        while (currentCoroutineContext().isActive) {
            val session = try {
                tiktok.liveSession(username, store.settings.quality)
            } catch (e: TikTokException) {
                if (parts == 0 && offlineChecks == 0) throw e
                null
            }
            if (session == null) {
                // TikTok can take a moment to bring a dropped stream back; check a few times before giving up.
                if (parts == 0 || ++offlineChecks > 3) break
                delay(5_000)
                continue
            }
            offlineChecks = 0
            remember(session)
            val saved = recordPart(session)
            if (saved) {
                parts++
                emptyParts = 0
            } else if (++emptyParts >= 3) {
                break
            }
            if (!currentCoroutineContext().isActive) break
            delay(2_000)
        }
        return parts
    }

    private fun remember(session: LiveSession) {
        store.updateProfile(session.username) { p: Profile ->
            p.copy(
                nickname = session.nickname.ifBlank { p.nickname },
                avatarUrl = session.avatarUrl ?: p.avatarUrl,
                lastLiveAt = System.currentTimeMillis(),
            )
        }
    }

    private suspend fun recordPart(session: LiveSession): Boolean {
        val id = UUID.randomUUID().toString()
        val started = System.currentTimeMillis()
        val flv = File(directory(), "${session.username}_${stampFormat.format(Date(started))}.flv")
        store.addRecording(
            Recording(
                id = id,
                username = session.username,
                title = session.title.orEmpty(),
                coverUrl = session.coverUrl,
                filePath = flv.absolutePath,
                startedAt = started,
                state = RecordingState.RECORDING,
                source = RecordingSource.LIVE,
            ),
        )
        store.setProgress(RecordingProgress(id, session.username, 0, started))
        var error: String? = null
        try {
            val request = tiktok.request(session.stream.flvUrl!!.toHttpUrl())
            Transfer.download(streamHttp, request, flv) { bytes ->
                store.setProgress(RecordingProgress(id, session.username, bytes, started))
            }
        } catch (e: CancellationException) {
            // Stopped by the user: keep what we have.
        } catch (e: Exception) {
            // A dropped connection still leaves a usable file; only report it if nothing was saved.
            if (currentCoroutineContext().isActive) error = e.message ?: e.javaClass.simpleName
        }
        return withContext(NonCancellable) { finish(id, flv, started, error) }
    }

    private fun finish(id: String, file: File, started: Long, error: String?): Boolean {
        store.clearProgress(id)
        val ended = System.currentTimeMillis()
        val size = if (file.exists()) file.length() else 0L
        if (size < MIN_BYTES) {
            file.delete()
            store.removeRecording(id)
            return false
        }
        val convert = store.settings.convertToMp4
        store.updateRecording(id) {
            it.copy(
                state = if (convert) RecordingState.PROCESSING else RecordingState.READY,
                endedAt = ended,
                durationMs = ended - started,
                sizeBytes = size,
                error = null,
            )
        }
        if (convert) convertLater(id, file)
        if (error != null) android.util.Log.i("TLRecord", "Part $id ended early: $error")
        return true
    }

    /** Converts in the background so the next part can start straight away. */
    private fun convertLater(id: String, flv: File) {
        scope.launch {
            val mp4 = File(flv.parentFile, flv.nameWithoutExtension + ".mp4")
            val duration = remuxer.toMp4(flv, mp4)
            if (duration != null && mp4.length() > 0) {
                flv.delete()
                store.updateRecording(id) {
                    it.copy(
                        filePath = mp4.absolutePath,
                        sizeBytes = mp4.length(),
                        durationMs = if (duration > 0) duration else it.durationMs,
                        state = RecordingState.READY,
                    )
                }
            } else {
                mp4.delete()
                store.updateRecording(id) { it.copy(state = RecordingState.READY) }
            }
        }
    }

    /** Saves a public TikTok video (for example a LIVE replay the creator posted) into the library. */
    suspend fun saveLink(text: String): Recording {
        val resolved = links.resolve(text)
        val item = resolved.item
        val id = UUID.randomUUID().toString()
        val started = System.currentTimeMillis()
        val name = item.username.ifBlank { "tiktok" }
        val file = File(directory(), "${name}_${item.id.ifBlank { stampFormat.format(Date(started)) }}.mp4")
        val recording = Recording(
            id = id,
            username = item.username,
            title = item.description.take(140),
            coverUrl = item.coverUrl,
            filePath = file.absolutePath,
            startedAt = started,
            durationMs = item.durationSec * 1000L,
            state = RecordingState.RECORDING,
            source = RecordingSource.LINK,
        )
        store.addRecording(recording)
        store.setProgress(RecordingProgress(id, item.username, 0, started))
        var lastError: Exception? = null
        try {
            for (url in item.downloadUrls) {
                try {
                    val request = Request.Builder()
                        .url(url)
                        .header("User-Agent", USER_AGENT)
                        .header("Referer", resolved.pageUrl)
                        .build()
                    val bytes = Transfer.download(resolved.client, request, file) { b ->
                        store.setProgress(RecordingProgress(id, item.username, b, started))
                    }
                    if (bytes > 0) {
                        store.updateRecording(id) {
                            it.copy(state = RecordingState.READY, endedAt = System.currentTimeMillis(), sizeBytes = file.length())
                        }
                        return store.recording(id) ?: recording
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    lastError = e
                }
            }
            throw TikTokException("TikTok refused the download (${lastError?.message ?: "no data"})")
        } catch (e: Throwable) {
            withContext(NonCancellable) {
                file.delete()
                store.removeRecording(id)
            }
            throw e
        } finally {
            store.clearProgress(id)
        }
    }

    /** True when [text] holds something [saveLink] can try. */
    fun looksLikeLink(text: String): Boolean = TikTokParsers.extractTikTokUrl(text) != null
}
