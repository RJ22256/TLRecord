package com.tlrecord.app.record

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.tlrecord.app.data.Recording
import com.tlrecord.app.data.RecordingSource
import com.tlrecord.app.data.RecordingState
import com.tlrecord.app.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/** File-level actions on recordings: import, rescan, delete, share, save to gallery. */
class Library(
    private val context: Context,
    private val store: Store,
    private val directory: () -> File,
) {
    private val videoExtensions = setOf("mp4", "flv", "mkv", "mov", "webm", "ts", "m4v")
    private val legacyName = Regex("""^(?:TK_)?@?([A-Za-z0-9._]{2,24})_\d{4}""")

    fun file(recording: Recording) = File(recording.filePath)

    fun contentUri(recording: Recording): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.files", file(recording))

    fun mimeType(recording: Recording): String = when (file(recording).extension.lowercase()) {
        "flv" -> "video/x-flv"
        "mkv" -> "video/x-matroska"
        "webm" -> "video/webm"
        "ts" -> "video/mp2t"
        else -> "video/mp4"
    }

    fun shareIntent(recording: Recording): Intent = Intent.createChooser(
        Intent(Intent.ACTION_SEND)
            .setType(mimeType(recording))
            .putExtra(Intent.EXTRA_STREAM, contentUri(recording))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
        null,
    )

    fun openWithIntent(recording: Recording): Intent = Intent.createChooser(
        Intent(Intent.ACTION_VIEW)
            .setDataAndType(contentUri(recording), mimeType(recording))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
        null,
    )

    fun delete(recording: Recording) {
        file(recording).delete()
        store.removeRecording(recording.id)
    }

    /** Copies a recording to the phone's Movies/TLRecord folder so it shows up in the gallery. */
    suspend fun saveToGallery(recording: Recording): Uri = withContext(Dispatchers.IO) {
        val source = file(recording)
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, source.name)
            put(MediaStore.Video.Media.MIME_TYPE, mimeType(recording))
            put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/TLRecord")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)
            ?: error("The gallery refused the file")
        try {
            resolver.openOutputStream(uri)?.use { out -> source.inputStream().use { it.copyTo(out) } }
                ?: error("Couldn't write to the gallery")
            resolver.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
            uri
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
    }

    /** Copies videos the user picked (for example from another recorder) into the library. */
    suspend fun import(uris: List<Uri>): Int = withContext(Dispatchers.IO) {
        var count = 0
        for (uri in uris) {
            runCatching {
                val name = displayName(uri) ?: "import_${System.currentTimeMillis()}.mp4"
                val target = uniqueFile(name)
                context.contentResolver.openInputStream(uri)?.use { input ->
                    target.outputStream().use { input.copyTo(it) }
                } ?: return@runCatching
                add(target, RecordingSource.IMPORT)
                count++
            }
        }
        count
    }

    /** Adds video files found in the recordings folder (copied over USB, for example) that aren't listed yet. */
    suspend fun rescan(): Int = withContext(Dispatchers.IO) {
        val known = store.state.value.recordings.map { File(it.filePath).absolutePath }.toSet()
        val found = directory().listFiles().orEmpty()
            .filter { it.isFile && it.extension.lowercase() in videoExtensions && it.absolutePath !in known && it.length() > 0 }
        found.forEach { add(it, RecordingSource.IMPORT) }
        found.size
    }

    private fun add(file: File, source: RecordingSource) {
        val username = legacyName.find(file.nameWithoutExtension)?.groupValues?.get(1)?.lowercase().orEmpty()
        store.addRecording(
            Recording(
                id = UUID.randomUUID().toString(),
                username = username,
                title = file.nameWithoutExtension,
                filePath = file.absolutePath,
                startedAt = file.lastModified(),
                endedAt = file.lastModified(),
                durationMs = durationOf(file),
                sizeBytes = file.length(),
                state = RecordingState.READY,
                source = source,
            ),
        )
    }

    private fun durationOf(file: File): Long = runCatching {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } finally {
            retriever.release()
        }
    }.getOrDefault(0L)

    private fun displayName(uri: Uri): String? =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }

    private fun uniqueFile(name: String): File {
        val safe = name.replace(Regex("""[\\/:*?"<>|]"""), "_")
        val dir = directory()
        var candidate = File(dir, safe)
        var n = 1
        while (candidate.exists()) {
            candidate = File(dir, "${safe.substringBeforeLast('.')}_$n.${safe.substringAfterLast('.', "mp4")}")
            n++
        }
        return candidate
    }
}
