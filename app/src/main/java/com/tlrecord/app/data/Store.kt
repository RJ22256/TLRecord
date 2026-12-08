package com.tlrecord.app.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Small JSON-file store for the watchlist, library and settings.
 * State lives in a [StateFlow]; every change is written to disk atomically in the background.
 */
class Store(
    private val file: File,
    private val scope: CoroutineScope,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        coerceInputValues = true
    }
    private val writeLock = Mutex()

    private val _state = MutableStateFlow(recover(load()))
    val state: StateFlow<PersistedState> = _state.asStateFlow()

    private val _live = MutableStateFlow<Map<String, LiveStatus>>(emptyMap())
    val live: StateFlow<Map<String, LiveStatus>> = _live.asStateFlow()

    private val _progress = MutableStateFlow<Map<String, RecordingProgress>>(emptyMap())
    val progress: StateFlow<Map<String, RecordingProgress>> = _progress.asStateFlow()

    val settings: AppSettings get() = _state.value.settings

    init {
        // Persist any fixes made by recover().
        save()
    }

    fun update(transform: (PersistedState) -> PersistedState) {
        _state.update(transform)
        save()
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) =
        update { it.copy(settings = transform(it.settings)) }

    fun profile(username: String): Profile? = _state.value.profiles.firstOrNull { it.username == username }

    fun upsertProfile(profile: Profile) = update { s ->
        val exists = s.profiles.any { it.username == profile.username }
        s.copy(
            profiles = if (exists) s.profiles.map { if (it.username == profile.username) profile else it }
            else s.profiles + profile,
        )
    }

    fun updateProfile(username: String, transform: (Profile) -> Profile) = update { s ->
        s.copy(profiles = s.profiles.map { if (it.username == username) transform(it) else it })
    }

    fun removeProfile(username: String) = update { s ->
        s.copy(profiles = s.profiles.filterNot { it.username == username })
    }

    fun recording(id: String): Recording? = _state.value.recordings.firstOrNull { it.id == id }

    fun addRecording(recording: Recording) = update { s -> s.copy(recordings = listOf(recording) + s.recordings) }

    fun updateRecording(id: String, transform: (Recording) -> Recording) = update { s ->
        s.copy(recordings = s.recordings.map { if (it.id == id) transform(it) else it })
    }

    fun removeRecording(id: String) = update { s -> s.copy(recordings = s.recordings.filterNot { it.id == id }) }

    fun setLive(status: LiveStatus) = _live.update { it + (status.username to status) }

    fun clearLive(username: String) = _live.update { it - username }

    fun setProgress(progress: RecordingProgress) = _progress.update { it + (progress.recordingId to progress) }

    fun clearProgress(recordingId: String) = _progress.update { it - recordingId }

    private fun load(): PersistedState = runCatching {
        if (file.exists()) json.decodeFromString(PersistedState.serializer(), file.readText()) else PersistedState()
    }.getOrElse { PersistedState() }

    /** A recording that was in progress when the app was killed is kept if any of it reached disk. */
    private fun recover(state: PersistedState): PersistedState = state.copy(
        recordings = state.recordings.mapNotNull { r ->
            if (r.state != RecordingState.RECORDING && r.state != RecordingState.PROCESSING) return@mapNotNull r
            val f = File(r.filePath)
            if (f.exists() && f.length() > 0) {
                r.copy(state = RecordingState.READY, sizeBytes = f.length(), endedAt = r.endedAt ?: f.lastModified())
            } else {
                r.copy(state = RecordingState.FAILED, error = "Interrupted before any video was saved")
            }
        },
    )

    private fun save() {
        val snapshot = _state.value
        scope.launch(Dispatchers.IO) {
            writeLock.withLock {
                // Only the newest snapshot matters; skip stale writes.
                if (snapshot !== _state.value) return@withLock
                runCatching {
                    file.parentFile?.mkdirs()
                    val tmp = File(file.parentFile, file.name + ".tmp")
                    tmp.writeText(json.encodeToString(PersistedState.serializer(), snapshot))
                    if (!tmp.renameTo(file)) {
                        file.delete()
                        tmp.renameTo(file)
                    }
                }
            }
        }
    }
}
