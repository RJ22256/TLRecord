package com.tlrecord.app

import com.tlrecord.app.data.Quality
import com.tlrecord.app.tiktok.StreamOption
import com.tlrecord.app.tiktok.TikTokException
import com.tlrecord.app.tiktok.TikTokParsers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class TikTokParsersTest {

    /** Builds TikTok's stream_data value: JSON encoded inside a JSON string, with sdk_params nested once more. */
    private fun streamData(vararg variants: Triple<String, String, String>): String {
        val data = buildJsonObject {
            variants.forEach { (key, url, codec) ->
                put(key, buildJsonObject {
                    put("main", buildJsonObject {
                        put("flv", url)
                        put("hls", "$url.m3u8")
                        put("sdk_params", buildJsonObject { put("VCodec", codec) }.toString())
                    })
                })
            }
        }
        val streamData = buildJsonObject {
            put("common", buildJsonObject {})
            put("data", data)
        }.toString()
        return JsonPrimitive(streamData).toString()
    }

    @Test
    fun normalizesUsernamesAndLinks() {
        assertEquals("some.creator", TikTokParsers.normalizeUsername("@Some.Creator"))
        assertEquals("some_creator", TikTokParsers.normalizeUsername("  some_creator "))
        assertEquals("abc123", TikTokParsers.normalizeUsername("https://www.tiktok.com/@abc123/live?lang=en"))
        assertEquals("abc123", TikTokParsers.normalizeUsername("tiktok.com/@abc123"))
        assertNull(TikTokParsers.normalizeUsername("not a name!"))
        assertNull(TikTokParsers.normalizeUsername("@"))
    }

    @Test
    fun parsesLiveUserRoom() {
        val body = """
            {"data":{"user":{"uniqueId":"Creator","nickname":"The Creator","avatarMedium":"https://p16/a.jpg","roomId":"7431","status":2},
            "liveRoom":{"title":"Late night","coverUrl":"https://p16/c.jpg","status":2,"liveRoomStats":{"userCount":1532},
            "streamData":{"pull_data":{"stream_data":${streamData(Triple("origin", "https://pull/origin.flv", "h264"), Triple("hd", "https://pull/hd.flv", "h264"))}}}}},
            "statusCode":0,"message":""}
        """.trimIndent()
        val room = TikTokParsers.parseUserRoom(body, "creator")
        assertEquals("creator", room.username)
        assertEquals("The Creator", room.nickname)
        assertEquals("7431", room.roomId)
        assertTrue(room.isLive)
        assertEquals(1532, room.viewers)
        assertEquals("Late night", room.title)
        assertEquals(2, room.streams.size)
        assertEquals("https://pull/origin.flv", TikTokParsers.pickStream(room.streams, Quality.ORIGIN)?.flvUrl)
    }

    @Test
    fun parsesOfflineUser() {
        val body = """{"data":{"user":{"uniqueId":"quiet","nickname":"Quiet","roomId":"","status":4},"liveRoom":{"status":4}},"statusCode":0}"""
        val room = TikTokParsers.parseUserRoom(body, "quiet")
        assertNull(room.roomId)
        assertFalse(room.isLive)
    }

    @Test
    fun reportsMissingUser() {
        try {
            TikTokParsers.parseUserRoom("""{"data":{},"statusCode":19881007,"message":"user_not_exist"}""", "ghost")
            fail("expected an exception")
        } catch (e: TikTokException) {
            assertEquals(TikTokException.Kind.NOT_FOUND, e.kind)
        }
    }

    @Test
    fun emptyAnswerIsTreatedAsBlocked() {
        try {
            TikTokParsers.parseUserRoom("", "someone")
            fail("expected an exception")
        } catch (e: TikTokException) {
            assertEquals(TikTokException.Kind.BLOCKED, e.kind)
        }
    }

    @Test
    fun parsesCheckAlive() {
        val body = """{"data":[{"alive":true,"room_id":7431,"room_id_str":"7431"}],"status_code":0}"""
        assertEquals(true, TikTokParsers.parseCheckAlive(body, "7431"))
        assertEquals(false, TikTokParsers.parseCheckAlive("""{"data":[{"alive":false,"room_id_str":"1"}]}""", "1"))
        assertNull(TikTokParsers.parseCheckAlive("""{"status_code":0}""", "1"))
    }

    @Test
    fun parsesRoomInfoWithLegacyUrls() {
        val body = """
            {"data":{"status":2,"title":"Hi","user_count":12,"cover":{"url_list":["https://p16/cover.jpg"]},
            "stream_url":{"flv_pull_url":{"FULL_HD1":"https://pull/fhd.flv","HD1":"https://pull/hd.flv","SD1":"https://pull/sd.flv","SD2":"https://pull/ld.flv"}}},
            "status_code":0}
        """.trimIndent()
        val info = TikTokParsers.parseRoomInfo(body)
        assertEquals(2, info.status)
        assertEquals("https://p16/cover.jpg", info.coverUrl)
        assertEquals("https://pull/hd.flv", TikTokParsers.pickStream(info.streams, Quality.HD)?.flvUrl)
        assertEquals("https://pull/ld.flv", TikTokParsers.pickStream(info.streams, Quality.LD)?.flvUrl)
        assertEquals("https://pull/fhd.flv", TikTokParsers.pickStream(info.streams, Quality.ORIGIN)?.flvUrl)
    }

    @Test
    fun ageRestrictedRoomIsExplained() {
        try {
            TikTokParsers.parseRoomInfo("""{"data":{"message":"login"},"status_code":4003110}""")
            fail("expected an exception")
        } catch (e: TikTokException) {
            assertEquals(TikTokException.Kind.AGE_RESTRICTED, e.kind)
        }
    }

    @Test
    fun prefersH264OverHevc() {
        val options = listOf(
            StreamOption("origin", "https://pull/o.flv", null, "bytevc1"),
            StreamOption("uhd", "https://pull/u.flv", null, "h264"),
            StreamOption("ao", null, "https://pull/ao.m3u8", null),
        )
        assertEquals("uhd", TikTokParsers.pickStream(options, Quality.ORIGIN)?.key)
        // Falls back to HEVC when it's the only choice.
        assertEquals("origin", TikTokParsers.pickStream(options.take(1), Quality.ORIGIN)?.key)
        assertNull(TikTokParsers.pickStream(options.drop(2), Quality.ORIGIN))
    }

    @Test
    fun findsRoomIdInHtml() {
        val html = """<script id="SIGI_STATE">{"LiveRoom":{"liveRoomUserInfo":{"user":{"roomId":"0"}}},"x":{"roomId":"99887766"}}</script>"""
        assertEquals("99887766", TikTokParsers.roomIdFromHtml(html))
        assertNull(TikTokParsers.roomIdFromHtml("<html></html>"))
    }

    @Test
    fun extractsTikTokLinksFromSharedText() {
        assertEquals("https://vm.tiktok.com/ZM123/", TikTokParsers.extractTikTokUrl("Check this out! https://vm.tiktok.com/ZM123/ via TikTok"))
        assertEquals("https://www.tiktok.com/@a/video/1", TikTokParsers.extractTikTokUrl("https://www.tiktok.com/@a/video/1."))
        assertNull(TikTokParsers.extractTikTokUrl("https://example.com/tiktok.com/@a"))
        assertNull(TikTokParsers.extractTikTokUrl("no links here"))
    }

    @Test
    fun parsesVideoPage() {
        val html = """
            <html><body><script id="__UNIVERSAL_DATA_FOR_REHYDRATION__" type="application/json">
            {"__DEFAULT_SCOPE__":{"webapp.video-detail":{"statusCode":0,"itemInfo":{"itemStruct":{"id":"7001","desc":"LIVE replay",
            "author":{"uniqueId":"Creator","nickname":"The Creator"},
            "video":{"duration":3600,"cover":"https://p16/v.jpg","playAddr":"https://v16/play.mp4","downloadAddr":"https://v16/dl.mp4",
            "bitrateInfo":[{"PlayAddr":{"UrlList":["https://v16/b1.mp4","https://v16/play.mp4"]}}]}}}}}}
            </script></body></html>
        """.trimIndent()
        val item = TikTokParsers.parseVideoPage(html)
        assertEquals("7001", item.id)
        assertEquals("creator", item.username)
        assertEquals(3600, item.durationSec)
        assertEquals(listOf("https://v16/play.mp4", "https://v16/dl.mp4", "https://v16/b1.mp4"), item.downloadUrls)
    }

    @Test
    fun privateVideoIsExplained() {
        val html = """<script id="__UNIVERSAL_DATA_FOR_REHYDRATION__" type="application/json">{"__DEFAULT_SCOPE__":{"webapp.video-detail":{"statusCode":10204}}}</script>"""
        try {
            TikTokParsers.parseVideoPage(html)
            fail("expected an exception")
        } catch (e: TikTokException) {
            assertEquals(TikTokException.Kind.PRIVATE, e.kind)
        }
    }
}
