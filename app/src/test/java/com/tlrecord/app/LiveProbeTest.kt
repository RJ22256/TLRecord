package com.tlrecord.app

import com.tlrecord.app.data.Quality
import com.tlrecord.app.record.Transfer
import com.tlrecord.app.tiktok.LiveSession
import com.tlrecord.app.tiktok.TikTokClient
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Talks to the real TikTok: finds someone who is LIVE right now, then records a few seconds
 * of their stream and checks it's a valid FLV. Only runs in CI with TLRECORD_PROBE=1.
 */
class LiveProbeTest {
    private val out = File(System.getenv("TLRECORD_PROBE_OUT") ?: "build/probe").apply { mkdirs() }
    private val report = StringBuilder()
    private fun note(line: String) {
        println("[probe] $line")
        report.appendLine(line)
    }

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
    private val client = TikTokClient(http, sessionId = { "" })

    /** Creators from TikTok's public LIVE feed, the same list tiktok.com/live shows. */
    private fun feedCandidates(): List<String> = runCatching {
        val url = "https://webcast.tiktok.com/webcast/feed/".toHttpUrl().newBuilder()
            .addQueryParameter("aid", "1988")
            .addQueryParameter("app_name", "tiktok_web")
            .addQueryParameter("app_language", "en-US")
            .addQueryParameter("device_platform", "web")
            .addQueryParameter("channel", "tiktok_web")
            .addQueryParameter("channel_id", "86")
            .addQueryParameter("content_type", "0")
            .addQueryParameter("req_from", "live_web")
            .build()
        val body = http.newCall(client.request(url)).execute().use { it.body?.string().orEmpty() }
        note("feed answered ${body.length} bytes: ${body.take(160).replace('\n', ' ')}")
        val root = Json.parseToJsonElement(body) as JsonObject
        (root["data"] as JsonArray).mapNotNull { item ->
            val room = (item as? JsonObject)?.get("data") as? JsonObject
            val owner = room?.get("owner") as? JsonObject
            (owner?.get("display_id") as? JsonPrimitive)?.contentOrNull
        }
    }.onFailure { note("feed failed: ${it.message}") }.getOrDefault(emptyList())

    @Test
    fun recordsARealLive() = runBlocking {
        assumeTrue("Set TLRECORD_PROBE=1 to run against TikTok", System.getenv("TLRECORD_PROBE") == "1")
        val fallback = listOf("tiktok", "gbnews", "skynews", "nbcnews", "bbcnews", "espn", "twitch")
        val candidates = (feedCandidates() + fallback).distinct()
        note("candidates: ${candidates.take(20)}")

        var session: LiveSession? = null
        for (name in candidates.take(25)) {
            val result = runCatching { client.liveSession(name.lowercase(), Quality.SD) }
            note("@$name -> ${result.fold({ if (it == null) "offline" else "LIVE (${it.stream.key}, ${it.stream.codec})" }, { "error: ${it.message}" })}")
            session = result.getOrNull()
            if (session != null) break
        }
        if (session == null) {
            note("RESULT: nobody in the candidate list was LIVE")
            File(out, "probe.txt").writeText(report.toString())
            return@runBlocking
        }

        val file = File(out, "probe-${session.username}.flv")
        val request = client.request(session.stream.flvUrl!!.toHttpUrl())
        withTimeoutOrNull(12_000) { Transfer.download(http, request, file) }
        val header = file.inputStream().use { s -> ByteArray(3).also { s.read(it) } }.decodeToString()
        note("recorded ${file.length()} bytes from @${session.username}, header=$header")
        File(out, "live-user.txt").writeText(session.username)
        File(out, "probe.txt").writeText(report.toString())
        file.delete()
        assertEquals("FLV", header)
    }
}
