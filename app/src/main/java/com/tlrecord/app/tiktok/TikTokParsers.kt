package com.tlrecord.app.tiktok

import com.tlrecord.app.data.Quality
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

/** One playable variant of a LIVE stream. */
data class StreamOption(
    val key: String,
    val flvUrl: String?,
    val hlsUrl: String?,
    val codec: String?,
) {
    val isHevc: Boolean
        get() = codec?.lowercase()?.let { "265" in it || "hevc" in it || "bytevc1" in it } == true
}

data class UserRoom(
    val username: String,
    val nickname: String,
    val avatarUrl: String?,
    val roomId: String?,
    /** 2 means LIVE right now. */
    val status: Int?,
    val title: String?,
    val coverUrl: String?,
    val viewers: Int?,
    val streams: List<StreamOption>,
) {
    val isLive: Boolean get() = status == 2
}

data class RoomInfo(
    val status: Int?,
    val title: String?,
    val coverUrl: String?,
    val viewers: Int?,
    val streams: List<StreamOption>,
)

data class VideoItem(
    val id: String,
    val username: String,
    val nickname: String,
    val description: String,
    val coverUrl: String?,
    val durationSec: Int,
    val downloadUrls: List<String>,
)

/** Pure parsing of TikTok's web responses, kept free of Android so it can be unit tested. */
object TikTokParsers {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val usernamePattern = Regex("^[A-Za-z0-9._]{2,24}$")
    private val usernameInUrl = Regex("""tiktok\.com/@([A-Za-z0-9._]+)""", RegexOption.IGNORE_CASE)

    /** Accepts "name", "@name" or any tiktok.com/@name link; returns the lowercase uniqueId or null. */
    fun normalizeUsername(input: String): String? {
        val trimmed = input.trim()
        val raw = usernameInUrl.find(trimmed)?.groupValues?.get(1) ?: trimmed.removePrefix("@")
        return raw.takeIf { usernamePattern.matches(it) }?.lowercase()
    }

    fun parseUserRoom(body: String, requested: String): UserRoom {
        val root = parseObject(body) ?: throw TikTokException("TikTok sent an empty answer", TikTokException.Kind.BLOCKED)
        val statusCode = root.int("statusCode") ?: root.int("status_code") ?: 0
        val data = root.obj("data")
        val user = data?.obj("user") ?: throw missingUser(root, statusCode, requested)
        val room = data?.obj("liveRoom")
        val roomId = user.str("roomId")?.takeIf { it.isNotBlank() && it != "0" }
        val streamData = room?.obj("streamData")?.obj("pull_data")?.str("stream_data")
        return UserRoom(
            username = user.str("uniqueId")?.lowercase() ?: requested,
            nickname = user.str("nickname").orEmpty(),
            avatarUrl = user.str("avatarMedium") ?: user.str("avatarThumb") ?: user.str("avatarLarger"),
            roomId = roomId,
            status = room?.int("status") ?: user.int("status"),
            title = room?.str("title")?.takeIf { it.isNotBlank() },
            coverUrl = room?.str("coverUrl")?.takeIf { it.isNotBlank() },
            viewers = room?.obj("liveRoomStats")?.int("userCount"),
            streams = streamData?.let { parseStreamData(it) }.orEmpty(),
        )
    }

    private fun missingUser(root: JsonObject, statusCode: Int, requested: String): TikTokException {
        val message = root.str("message").orEmpty()
        val lower = message.lowercase()
        return when {
            statusCode == 19881007 || ("not" in lower && "exist" in lower) ->
                TikTokException("@$requested doesn't exist", TikTokException.Kind.NOT_FOUND)
            statusCode == 0 ->
                TikTokException("TikTok didn't answer for @$requested. Try again in a minute.", TikTokException.Kind.BLOCKED)
            else ->
                TikTokException(message.ifBlank { "TikTok didn't return @$requested (code $statusCode)" })
        }
    }

    /** Returns null when the answer doesn't mention the room at all. */
    fun parseCheckAlive(body: String, roomId: String): Boolean? {
        val root = parseObject(body) ?: return null
        val entries = root["data"] as? JsonArray ?: return null
        val match = entries.mapNotNull { it as? JsonObject }.firstOrNull {
            it.str("room_id_str") == roomId || it.str("room_id") == roomId
        } ?: entries.firstOrNull() as? JsonObject
        return match?.bool("alive")
    }

    fun parseRoomInfo(body: String): RoomInfo {
        val root = parseObject(body) ?: throw TikTokException("TikTok sent an empty answer", TikTokException.Kind.BLOCKED)
        val statusCode = root.int("status_code") ?: 0
        if (statusCode == 4003110) {
            throw TikTokException("This LIVE is age-restricted. Add your TikTok session in Settings to record it.", TikTokException.Kind.AGE_RESTRICTED)
        }
        val data = root.obj("data") ?: throw TikTokException("TikTok didn't return the LIVE room (code $statusCode)")
        val streamUrl = data.obj("stream_url")
        val fromSdk = streamUrl?.obj("live_core_sdk_data")?.obj("pull_data")?.str("stream_data")
            ?.let { parseStreamData(it) }.orEmpty()
        val legacyKeys = mapOf("FULL_HD1" to "uhd", "HD1" to "hd", "SD1" to "sd", "SD2" to "ld")
        val fromLegacy = streamUrl?.obj("flv_pull_url")?.entries?.mapNotNull { (k, v) ->
            val url = (v as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
            StreamOption(legacyKeys[k] ?: k.lowercase(), url, null, null)
        }.orEmpty()
        return RoomInfo(
            status = data.int("status"),
            title = data.str("title")?.takeIf { it.isNotBlank() },
            coverUrl = (data.obj("cover")?.get("url_list") as? JsonArray)?.firstString(),
            viewers = data.int("user_count"),
            streams = fromSdk.ifEmpty { fromLegacy },
        )
    }

    /** Parses the nested `stream_data` JSON string TikTok embeds in its LIVE responses. */
    fun parseStreamData(streamData: String): List<StreamOption> {
        val root = parseObject(streamData) ?: return emptyList()
        val data = root.obj("data") ?: return emptyList()
        return data.entries.mapNotNull { (key, value) ->
            if (key == "ao") return@mapNotNull null // audio only
            val main = (value as? JsonObject)?.obj("main") ?: return@mapNotNull null
            val params = main.str("sdk_params")?.let { parseObject(it) }
            StreamOption(
                key = key,
                flvUrl = main.str("flv")?.takeIf { it.isNotBlank() },
                hlsUrl = main.str("hls")?.takeIf { it.isNotBlank() },
                codec = params?.str("VCodec"),
            )
        }
    }

    private fun preference(quality: Quality): List<String> = when (quality) {
        Quality.ORIGIN -> listOf("origin", "uhd", "hd", "sd", "ld")
        Quality.FULL_HD -> listOf("uhd", "origin", "hd", "sd", "ld")
        Quality.HD -> listOf("hd", "sd", "uhd", "origin", "ld")
        Quality.SD -> listOf("sd", "ld", "hd", "uhd", "origin")
        Quality.LD -> listOf("ld", "sd", "hd", "uhd", "origin")
    }

    /** Picks the best FLV stream for [quality], preferring H.264 so recordings can become MP4s. */
    fun pickStream(options: List<StreamOption>, quality: Quality): StreamOption? {
        val withFlv = options.filter { !it.flvUrl.isNullOrBlank() }
        if (withFlv.isEmpty()) return null
        val order = preference(quality)
        val ranked = withFlv.sortedBy { o -> order.indexOf(o.key).let { if (it < 0) order.size else it } }
        return ranked.firstOrNull { !it.isHevc } ?: ranked.first()
    }

    private val urlInText = Regex("""https?://[^\s"'<>]+""", RegexOption.IGNORE_CASE)

    /** Pulls the first TikTok link out of shared text such as "Watch this! https://vm.tiktok.com/abc/". */
    fun extractTikTokUrl(text: String): String? = urlInText.findAll(text)
        .map { it.value.trimEnd('.', ',', ')', '!') }
        .firstOrNull { link ->
            val host = link.substringAfter("://").substringBefore('/').substringBefore('?').lowercase()
            host == "tiktok.com" || host.endsWith(".tiktok.com")
        }

    private val roomIdInHtml = Regex(""""roomId"\s*:\s*"(\d+)"""")

    fun roomIdFromHtml(html: String): String? =
        roomIdInHtml.findAll(html).map { it.groupValues[1] }.firstOrNull { it != "0" }

    private val rehydration = Regex(
        """<script[^>]*id="__UNIVERSAL_DATA_FOR_REHYDRATION__"[^>]*>(.*?)</script>""",
        RegexOption.DOT_MATCHES_ALL,
    )
    private val sigiState = Regex(
        """<script[^>]*id="SIGI_STATE"[^>]*>(.*?)</script>""",
        RegexOption.DOT_MATCHES_ALL,
    )

    /** Finds a public video (including LIVE replays a creator posted) in a TikTok page. */
    fun parseVideoPage(html: String): VideoItem {
        rehydration.find(html)?.groupValues?.get(1)?.let { parseObject(it) }?.let { root ->
            val detail = root.obj("__DEFAULT_SCOPE__")?.obj("webapp.video-detail")
            val code = detail?.int("statusCode") ?: 0
            if (code == 10204 || code == 10222) {
                throw TikTokException("That video is private or was removed", TikTokException.Kind.PRIVATE)
            }
            detail?.obj("itemInfo")?.obj("itemStruct")?.let { return videoFromItem(it) }
        }
        sigiState.find(html)?.groupValues?.get(1)?.let { parseObject(it) }?.let { root ->
            val item = root.obj("ItemModule")?.values?.firstOrNull() as? JsonObject
            if (item != null) return videoFromItem(item)
        }
        throw TikTokException(
            "No downloadable video at that link. Public videos and LIVE replays the creator posted work; private ones don't.",
            TikTokException.Kind.NOT_FOUND,
        )
    }

    private fun videoFromItem(item: JsonObject): VideoItem {
        val video = item.obj("video") ?: throw TikTokException("That post has no video")
        val urls = buildList {
            video.str("playAddr")?.let { add(it) }
            video.str("downloadAddr")?.let { add(it) }
            (video["bitrateInfo"] as? JsonArray)?.forEach { info ->
                ((info as? JsonObject)?.obj("PlayAddr")?.get("UrlList") as? JsonArray)?.forEach { u ->
                    (u as? JsonPrimitive)?.contentOrNull?.let { add(it) }
                }
            }
        }.filter { it.startsWith("http") }.distinct()
        if (urls.isEmpty()) throw TikTokException("TikTok didn't share a video address for that post")
        val author = item.obj("author")
        return VideoItem(
            id = item.str("id").orEmpty(),
            username = (author?.str("uniqueId") ?: item.str("author")).orEmpty().lowercase(),
            nickname = author?.str("nickname").orEmpty(),
            description = item.str("desc").orEmpty(),
            coverUrl = video.str("cover") ?: video.str("originCover"),
            durationSec = video.int("duration") ?: 0,
            downloadUrls = urls,
        )
    }

    // --- tiny JSON helpers ---

    private fun parseObject(text: String): JsonObject? =
        runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull()

    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.int(key: String): Int? =
        (this[key] as? JsonPrimitive)?.let { it.intOrNull ?: it.longOrNull?.toInt() ?: it.contentOrNull?.toIntOrNull() }

    private fun JsonObject.bool(key: String): Boolean? = (this[key] as? JsonPrimitive)?.booleanOrNull

    private fun JsonArray.firstString(): String? = firstNotNullOfOrNull { (it as? JsonPrimitive)?.contentOrNull }
}
