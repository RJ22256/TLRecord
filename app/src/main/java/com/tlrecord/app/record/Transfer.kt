package com.tlrecord.app.record

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

object Transfer {
    private const val REPORT_EVERY = 256L * 1024

    /**
     * Streams [request] into [target] until the server closes the connection or the coroutine is cancelled.
     * For a LIVE that means "until the broadcast ends". Returns the number of bytes written.
     */
    suspend fun download(
        client: OkHttpClient,
        request: Request,
        target: File,
        append: Boolean = false,
        onBytes: (Long) -> Unit = {},
    ): Long = withContext(Dispatchers.IO) {
        val call = client.newCall(request)
        val cancelHandle = coroutineContext[Job]?.invokeOnCompletion { call.cancel() }
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                val body = response.body ?: throw IOException("Empty response")
                target.parentFile?.mkdirs()
                var total = 0L
                var lastReport = 0L
                FileOutputStream(target, append).use { out ->
                    val input = body.byteStream()
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        out.write(buffer, 0, read)
                        total += read
                        if (total - lastReport >= REPORT_EVERY) {
                            lastReport = total
                            onBytes(total)
                        }
                    }
                    out.flush()
                }
                onBytes(total)
                total
            }
        } finally {
            cancelHandle?.dispose()
        }
    }
}
