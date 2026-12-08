package com.tlrecord.app.record

import com.tlrecord.app.tiktok.MemoryCookieJar
import com.tlrecord.app.tiktok.TikTokClient.Companion.USER_AGENT
import com.tlrecord.app.tiktok.TikTokException
import com.tlrecord.app.tiktok.TikTokParsers
import com.tlrecord.app.tiktok.VideoItem
import com.tlrecord.app.tiktok.await
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/** Opens a public TikTok link the way a browser would and finds its video. */
class VideoLinks(private val http: OkHttpClient) {

    class Resolved(val item: VideoItem, val client: OkHttpClient, val pageUrl: String)

    suspend fun resolve(text: String): Resolved {
        val url = TikTokParsers.extractTikTokUrl(text)
            ?: throw TikTokException("Paste a tiktok.com link", TikTokException.Kind.NOT_FOUND)
        // TikTok only serves the video file to the same "browser" that loaded the page, so keep its cookies.
        val client = http.newBuilder().cookieJar(MemoryCookieJar()).followRedirects(true).build()
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml")
            .header("Accept-Language", "en-US,en;q=0.9")
            .build()
        val response = try {
            client.newCall(request).await()
        } catch (e: IOException) {
            throw TikTokException("Can't reach TikTok. Check your connection.", TikTokException.Kind.NETWORK)
        }
        val (html, finalUrl) = response.use { r ->
            withContext(Dispatchers.IO) { r.body?.string().orEmpty() } to r.request.url.toString()
        }
        return Resolved(TikTokParsers.parseVideoPage(html), client, finalUrl)
    }
}
