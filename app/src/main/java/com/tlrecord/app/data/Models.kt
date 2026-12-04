package com.tlrecord.app.data

import kotlinx.serialization.Serializable

/** A creator on the watchlist. [username] is TikTok's uniqueId, lowercase, without the @. */
@Serializable
data class Profile(
    val username: String,
    val nickname: String = "",
    val avatarUrl: String? = null,
    val autoRecord: Boolean = true,
    val addedAt: Long = System.currentTimeMillis(),
    val lastLiveAt: Long? = null,
) {
    val displayName: String get() = nickname.ifBlank { "@$username" }
}

@Serializable
enum class RecordingState { RECORDING, PROCESSING, READY, FAILED }

@Serializable
enum class RecordingSource { LIVE, LINK, IMPORT }

@Serializable
data class Recording(
    val id: String,
    val username: String,
    val title: String = "",
    val coverUrl: String? = null,
    val filePath: String,
    val startedAt: Long,
    val endedAt: Long? = null,
    val durationMs: Long = 0,
    val sizeBytes: Long = 0,
    val state: RecordingState,
    val source: RecordingSource = RecordingSource.LIVE,
    val error: String? = null,
)

@Serializable
enum class Quality(val label: String, val detail: String) {
    ORIGIN("Original", "Source quality"),
    FULL_HD("1080p", "Full HD"),
    HD("720p", "HD"),
    SD("540p", "Saves data"),
    LD("360p", "Smallest files"),
}

@Serializable
enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

@Serializable
data class AppSettings(
    val monitoring: Boolean = true,
    val pollSeconds: Int = 60,
    val quality: Quality = Quality.ORIGIN,
    val convertToMp4: Boolean = true,
    val notifyOnLive: Boolean = true,
    /** Optional TikTok sessionid cookie, only needed for age-restricted LIVEs. Never leaves the device except to tiktok.com. */
    val sessionId: String = "",
    val theme: ThemeMode = ThemeMode.SYSTEM,
    /** Remembered so Pro keeps working offline; confirmed with the store when the user restores. */
    val proUnlocked: Boolean = false,
)

@Serializable
data class PersistedState(
    val profiles: List<Profile> = emptyList(),
    val recordings: List<Recording> = emptyList(),
    val settings: AppSettings = AppSettings(),
)

/** What the monitor last saw for a creator. Kept in memory only. */
data class LiveStatus(
    val username: String,
    val isLive: Boolean,
    val roomId: String? = null,
    val title: String? = null,
    val viewers: Int? = null,
    val coverUrl: String? = null,
    val checkedAt: Long = System.currentTimeMillis(),
    val error: String? = null,
    /** LIVE, but not recorded because the free plan is already recording someone else. */
    val waitingForPro: Boolean = false,
)

/** Byte counter for a recording in progress. Kept in memory only. */
data class RecordingProgress(
    val recordingId: String,
    val username: String,
    val bytes: Long,
    val startedAt: Long,
)
