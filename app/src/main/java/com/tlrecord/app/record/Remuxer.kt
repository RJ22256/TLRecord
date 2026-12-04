package com.tlrecord.app.record

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume

/**
 * Turns a recorded FLV into an MP4 that galleries and other apps can play.
 * H.264/AAC streams are copied without re-encoding, so this is quick and lossless.
 */
@OptIn(UnstableApi::class)
class Remuxer(private val context: Context) {

    /**
     * Returns the duration in ms on success, or null if the file couldn't be converted.
     * Tries TLRecord's own FLV remuxer first and falls back to Media3 Transformer.
     */
    suspend fun toMp4(input: File, output: File): Long? {
        if (input.extension.equals("flv", ignoreCase = true)) {
            withContext(Dispatchers.IO) { FlvToMp4.convert(input, output) }?.let { return it }
        }
        return transform(input, output)
    }

    private suspend fun transform(input: File, output: File): Long? = withContext(Dispatchers.Main) {
        output.delete()
        suspendCancellableCoroutine { cont ->
            val transformer = Transformer.Builder(context)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        val duration = exportResult.durationMs.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L
                        if (cont.isActive) cont.resume(duration)
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException,
                    ) {
                        Log.w("TLRecord", "MP4 conversion failed for ${input.name}: ${exportException.errorCodeName}", exportException)
                        if (cont.isActive) cont.resume(null)
                    }
                })
                .build()
            try {
                transformer.start(MediaItem.fromUri(Uri.fromFile(input)), output.absolutePath)
            } catch (e: Exception) {
                Log.w("TLRecord", "MP4 conversion couldn't start for ${input.name}", e)
                if (cont.isActive) cont.resume(null)
                return@suspendCancellableCoroutine
            }
            val main = Handler(Looper.getMainLooper())
            cont.invokeOnCancellation { main.post { transformer.cancel() } }
        }
    }
}
