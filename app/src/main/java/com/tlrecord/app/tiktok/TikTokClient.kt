package com.tlrecord.app.tiktok

import com.tlrecord.app.data.Quality
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/** A LIVE that is on air right now, with the stream TLRecord should save. */
data class LiveSession(
    val username: String,
    val nickname: String,
    val avatarUrl: String?,
    val roomId: String,
    val title: String?,
    val coverUrl: String?,
    val viewers: Int?,
    val stream: StreamOption,
)

/**
 * Talks to TikTok's public web endpoints, the same ones tiktok.com uses to show a LIVE.
 * Nothing here signs in or bypasses anything: age-restricted LIVEs need the user's own session cookie.
 */
class TikTokClient(
    private val http: OkHttpClient,
    private val sessionId: () -> String,
    private val baseWeb: String = "https://www.tiktok.com",
    private val baseWebcast: String = "https://webcast.tiktok.com",
) {
    companion object {
        const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    }

    fun request(url: HttpUrl): Request = Request.Builder()
        .url(url)
        .header("User-Agent", USER_AGENT)
        .header("Referer", "https://www.tiktok.com/")
        .header("Accept-Language", "en-US,en;q=0.9")
        .apply {
            val sid = sessionId().trim()
            if (sid.isNotEmpty()) header("Cookie", "sessionid=$sid; sessionid_ss=$sid; tt-target-idc=useast2a")
        }
        .build()

    private suspend fun get(url: HttpUrl): String {
        val response = try {
            http.newCall(request(url)).await()
        } catch (e: IOException) {
            throw TikTokException("Can't reach TikTok. Check your connection.", TikTokException.Kind.NETWORK)
        }
        return response.use { r ->
            if (r.code == 403 || r.code == 429) {
                throw TikTokException("TikTok is limiting requests right now (HTTP ${r.code})", TikTokException.Kind.BLOCKED)
            }
            withContext(Dispatchers.IO) { r.body?.string().orEmpty() }
        }
    }

    /** Profile details plus LIVE state. Throws [TikTokException] with a readable message. */
    suspend fun lookup(username: String): UserRoom {
        val url = "$baseWeb/api-live/user/room/".toHttpUrl().newBuilder()
            .addQueryParameter("aid", "1988")
            .addQueryParameter("app_name", "tiktok_web")
            .addQueryParameter("device_platform", "web_pc")
            .addQueryParameter("sourceType", "54")
            .addQueryParameter("uniqueId", username)
            .build()
        return try {
            TikTokParsers.parseUserRoom(get(url), username)
        } catch (e: TikTokException) {
            if (e.kind != TikTokException.Kind.BLOCKED) throw e
            // The JSON endpoint sometimes answers empty; the LIVE page carries the room id too.
            val roomId = roomIdFromLivePage(username) ?: throw e
            val alive = checkAlive(roomId) ?: false
            UserRoom(username, "", null, roomId, if (alive) 2 else 4, null, null, null, emptyList())
        }
    }

    private suspend fun roomIdFromLivePage(username: String): String? = runCatching {
        TikTokParsers.roomIdFromHtml(get("$baseWeb/@$username/live".toHttpUrl()))
    }.getOrNull()

    suspend fun checkAlive(roomId: String): Boolean? {
        val url = "$baseWebcast/webcast/room/check_alive/".toHttpUrl().newBuilder()
            .addQueryParameter("aid", "1988")
            .addQueryParameter("region", "CH")
            .addQueryParameter("room_ids", roomId)
            .addQueryParameter("user_is_login", "true")
            .build()
        return TikTokParsers.parseCheckAlive(get(url), roomId)
    }

    suspend fun roomInfo(roomId: String): RoomInfo {
        val url = "$baseWebcast/webcast/room/info/".toHttpUrl().newBuilder()
            .addQueryParameter("aid", "1988")
            .addQueryParameter("room_id", roomId)
            .build()
        return TikTokParsers.parseRoomInfo(get(url))
    }

    /** Returns the session if [username] is LIVE now, or null if they're offline. */
    suspend fun liveSession(username: String, quality: Quality): LiveSession? {
        val user = lookup(username)
        val roomId = user.roomId ?: return null
        val live = user.isLive || checkAlive(roomId) == true
        if (!live) return null
        var stream = TikTokParsers.pickStream(user.streams, quality)
        var title = user.title
        var cover = user.coverUrl
        var viewers = user.viewers
        if (stream == null) {
            val info = roomInfo(roomId)
            stream = TikTokParsers.pickStream(info.streams, quality)
            title = title ?: info.title
            cover = cover ?: info.coverUrl
            viewers = viewers ?: info.viewers
        }
        stream ?: throw TikTokException("@$username is LIVE but TikTok didn't share a stream address")
        return LiveSession(user.username, user.nickname, user.avatarUrl, roomId, title, cover, viewers, stream)
    }
}
