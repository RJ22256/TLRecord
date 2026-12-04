@file:OptIn(ExperimentalMaterial3Api::class)

package com.tlrecord.app.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.videoFrameMillis
import com.tlrecord.app.container
import com.tlrecord.app.data.Profile
import com.tlrecord.app.data.Recording
import com.tlrecord.app.data.RecordingProgress
import com.tlrecord.app.data.RecordingSource
import com.tlrecord.app.data.RecordingState
import com.tlrecord.app.record.RecorderService
import com.tlrecord.app.ui.LocalSnackbar
import com.tlrecord.app.ui.components.Avatar
import com.tlrecord.app.ui.components.GlassChip
import com.tlrecord.app.ui.components.LiveBadge
import com.tlrecord.app.ui.components.gradientFor
import com.tlrecord.app.ui.theme.BadgeText
import com.tlrecord.app.ui.theme.LocalExtraColors
import com.tlrecord.app.util.Format
import kotlinx.coroutines.launch
import java.io.File

enum class RecordingAction { PLAY, STOP, SAVE_TO_GALLERY, SHARE, OPEN_WITH, DELETE }

@Composable
fun RecordingCard(
    recording: Recording,
    profile: Profile?,
    progress: RecordingProgress?,
    now: Long,
    onAction: (Recording, RecordingAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = recording.title.ifBlank {
        when (recording.source) {
            RecordingSource.LIVE -> "LIVE from ${profile?.displayName ?: "@${recording.username}"}"
            RecordingSource.LINK -> "Saved video"
            RecordingSource.IMPORT -> "Imported video"
        }
    }
    val inProgress = recording.state == RecordingState.RECORDING
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 0.dp,
    ) {
        Column(Modifier.clickable { onAction(recording, RecordingAction.PLAY) }) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(3f / 4f)
                    .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                    .background(gradientFor(recording.username.ifBlank { recording.id })),
            ) {
                Thumbnail(recording, profile)
                Box(Modifier.fillMaxSize().background(LocalExtraColors.current.scrim))

                Row(
                    Modifier.padding(8.dp).align(Alignment.TopStart),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    when (recording.state) {
                        RecordingState.RECORDING -> LiveBadge(
                            if (recording.source == RecordingSource.LIVE) "REC ${Format.duration(now - recording.startedAt)}" else "SAVING",
                        )
                        RecordingState.PROCESSING -> ProcessingBadge()
                        RecordingState.FAILED -> GlassChip("FAILED", icon = Icons.Rounded.ErrorOutline)
                        RecordingState.READY -> when (recording.source) {
                            RecordingSource.LINK -> GlassChip("LINK", icon = Icons.Rounded.Link)
                            RecordingSource.IMPORT -> GlassChip("IMPORTED", icon = Icons.Rounded.FolderOpen)
                            RecordingSource.LIVE -> Unit
                        }
                    }
                }
                val durationMs = if (inProgress && recording.source == RecordingSource.LIVE) 0L else recording.durationMs
                if (durationMs > 0) {
                    GlassChip(Format.duration(durationMs), Modifier.padding(8.dp).align(Alignment.TopEnd))
                }
                Row(
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (recording.username.isNotBlank()) {
                        Avatar(profile?.avatarUrl, profile?.displayName ?: recording.username, 22.dp)
                        Spacer(Modifier.size(6.dp))
                        Text(
                            "@${recording.username}",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Row(Modifier.padding(start = 12.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(2.dp))
                    val size = progress?.bytes ?: recording.sizeBytes
                    val meta = buildList {
                        add(Format.stamp(recording.startedAt))
                        if (size > 0) add(Format.bytes(size))
                        if (recording.state == RecordingState.FAILED) recording.error?.let { add(it) }
                    }.joinToString(" · ")
                    Text(
                        meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                RecordingMenu(recording, onAction)
            }
        }
    }
}

@Composable
private fun Thumbnail(recording: Recording, profile: Profile?) {
    val context = LocalContext.current
    val file = File(recording.filePath)
    val model: Any? = when {
        !recording.coverUrl.isNullOrBlank() -> recording.coverUrl
        recording.state == RecordingState.READY && file.extension.lowercase() != "flv" && file.exists() ->
            ImageRequest.Builder(context).data(file).videoFrameMillis(2_000).crossfade(true).build()
        else -> null
    }
    if (model != null) {
        AsyncImage(model = model, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    } else {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Avatar(profile?.avatarUrl, profile?.displayName ?: recording.username.ifBlank { "TL" }, 64.dp)
        }
    }
}

@Composable
private fun ProcessingBadge() {
    Row(
        Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color.Black.copy(alpha = 0.55f))
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        CircularProgressIndicator(Modifier.size(10.dp), color = Color.White, strokeWidth = 1.5.dp)
        Text("CONVERTING", style = BadgeText, color = Color.White)
    }
}

@Composable
private fun RecordingMenu(recording: Recording, onAction: (Recording, RecordingAction) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Rounded.MoreVert, "More options", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            val ready = recording.state == RecordingState.READY
            if (recording.state == RecordingState.RECORDING && recording.source == RecordingSource.LIVE) {
                DropdownMenuItem(
                    text = { Text("Stop recording") },
                    leadingIcon = { Icon(Icons.Rounded.Stop, null) },
                    onClick = { open = false; onAction(recording, RecordingAction.STOP) },
                )
            }
            DropdownMenuItem(
                text = { Text("Play") },
                leadingIcon = { Icon(Icons.Rounded.PlayArrow, null) },
                onClick = { open = false; onAction(recording, RecordingAction.PLAY) },
            )
            if (ready) {
                DropdownMenuItem(
                    text = { Text("Save to gallery") },
                    leadingIcon = { Icon(Icons.Rounded.Download, null) },
                    onClick = { open = false; onAction(recording, RecordingAction.SAVE_TO_GALLERY) },
                )
                DropdownMenuItem(
                    text = { Text("Share") },
                    leadingIcon = { Icon(Icons.Rounded.Share, null) },
                    onClick = { open = false; onAction(recording, RecordingAction.SHARE) },
                )
                DropdownMenuItem(
                    text = { Text("Open with…") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) },
                    onClick = { open = false; onAction(recording, RecordingAction.OPEN_WITH) },
                )
            }
            if (recording.state != RecordingState.RECORDING) {
                DropdownMenuItem(
                    text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                    leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error) },
                    onClick = { open = false; onAction(recording, RecordingAction.DELETE) },
                )
            }
        }
    }
}

/**
 * Carries out card actions (play, share, save, delete with confirmation).
 * Emits the delete confirmation dialog itself, so call it once per screen.
 */
@Composable
fun rememberRecordingActions(onPlay: (Recording) -> Unit): (Recording, RecordingAction) -> Unit {
    val context = LocalContext.current
    val library = context.container.library
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    var pendingDelete by remember { mutableStateOf<Recording?>(null) }
    val currentOnPlay by rememberUpdatedState(onPlay)

    pendingDelete?.let { rec ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete recording?") },
            text = { Text("This removes the video from your phone. It can't be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    library.delete(rec)
                    pendingDelete = null
                    scope.launch { snackbar.showSnackbar("Recording deleted") }
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancel") } },
        )
    }

    return remember(library) {
        { rec: Recording, action: RecordingAction ->
            when (action) {
                RecordingAction.PLAY -> {
                    if (File(rec.filePath).exists()) currentOnPlay(rec)
                    else scope.launch { snackbar.showSnackbar("The video file is missing") }
                }
                RecordingAction.STOP -> RecorderService.stopRecording(context, rec.username)
                RecordingAction.SAVE_TO_GALLERY -> scope.launch {
                    val result = runCatching { library.saveToGallery(rec) }
                    snackbar.showSnackbar(
                        if (result.isSuccess) "Saved to Movies/TLRecord" else "Couldn't save: ${result.exceptionOrNull()?.message}",
                    )
                }
                RecordingAction.SHARE -> runCatching { context.startActivity(library.shareIntent(rec)) }
                RecordingAction.OPEN_WITH -> runCatching { context.startActivity(library.openWithIntent(rec)) }
                RecordingAction.DELETE -> pendingDelete = rec
            }
        }
    }
}
