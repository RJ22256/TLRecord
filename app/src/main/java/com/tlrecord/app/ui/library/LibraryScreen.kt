@file:OptIn(ExperimentalMaterial3Api::class)

package com.tlrecord.app.ui.library

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tlrecord.app.container
import com.tlrecord.app.data.Recording
import com.tlrecord.app.data.RecordingSource
import com.tlrecord.app.tiktok.TikTokParsers
import com.tlrecord.app.ui.LocalSnackbar
import com.tlrecord.app.ui.components.EmptyState
import com.tlrecord.app.util.Format
import com.tlrecord.app.util.rememberNow
import kotlinx.coroutines.launch

private enum class Filter(val label: String) {
    ALL("All"),
    LIVES("LIVEs"),
    LINKS("Saved links"),
    IMPORTED("Imported"),
}

@Composable
fun LibraryScreen(onPlay: (Recording) -> Unit, onSaveLink: () -> Unit) {
    val context = LocalContext.current
    val container = context.container
    val state by container.store.state.collectAsStateWithLifecycle()
    val progress by container.store.progress.collectAsStateWithLifecycle()
    val now by rememberNow()
    val snackbar = LocalSnackbar.current
    val scope = rememberCoroutineScope()
    val onAction = rememberRecordingActions(onPlay)
    var filter by rememberSaveable { mutableStateOf(Filter.ALL) }
    var menu by remember { mutableStateOf(false) }

    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            snackbar.showSnackbar("Importing ${uris.size} ${if (uris.size == 1) "video" else "videos"}…")
            val count = container.library.import(uris)
            snackbar.showSnackbar("Imported $count ${if (count == 1) "video" else "videos"}")
        }
    }

    val profiles = state.profiles.associateBy { it.username }
    val all = state.recordings.sortedByDescending { it.startedAt }
    val shown = all.filter {
        when (filter) {
            Filter.ALL -> true
            Filter.LIVES -> it.source == RecordingSource.LIVE
            Filter.LINKS -> it.source == RecordingSource.LINK
            Filter.IMPORTED -> it.source == RecordingSource.IMPORT
        }
    }
    val totalBytes = all.sumOf { it.sizeBytes }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = { Text("Library", style = MaterialTheme.typography.headlineSmall) },
                actions = {
                    IconButton(onClick = onSaveLink) { Icon(Icons.Rounded.Link, "Save from a link") }
                    IconButton(onClick = { importer.launch(arrayOf("video/*")) }) { Icon(Icons.Rounded.FolderOpen, "Import videos") }
                    IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "More") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text("Rescan recordings folder") },
                            leadingIcon = { Icon(Icons.Rounded.Refresh, null) },
                            onClick = {
                                menu = false
                                scope.launch {
                                    val found = container.library.rescan()
                                    snackbar.showSnackbar(if (found == 0) "No new videos found" else "Added $found ${if (found == 1) "video" else "videos"}")
                                }
                            },
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(160.dp),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    Text(
                        if (all.isEmpty()) "Nothing saved yet" else "${all.size} ${if (all.size == 1) "video" else "videos"} · ${Format.bytes(totalBytes)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
                    )
                    if (all.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(Filter.entries) { f ->
                                FilterChip(
                                    selected = filter == f,
                                    onClick = { filter = f },
                                    label = { Text(f.label) },
                                )
                            }
                        }
                    }
                }
            }
            if (shown.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    if (all.isEmpty()) {
                        EmptyState(
                            icon = Icons.Rounded.VideoLibrary,
                            title = "Your recordings live here",
                            body = "LIVEs from your watchlist are saved automatically. You can also save a public video or LIVE replay from a link, or import videos you already have.",
                            actionLabel = "Save from a link",
                            onAction = onSaveLink,
                        )
                    } else {
                        Text(
                            "Nothing here yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                        )
                    }
                }
            }
            items(shown, key = { it.id }) { rec ->
                RecordingCard(
                    recording = rec,
                    profile = profiles[rec.username],
                    progress = progress[rec.id],
                    now = now,
                    onAction = onAction,
                )
            }
        }
    }
}

/** Save a public TikTok video or a LIVE replay the creator posted. */
@Composable
fun SaveLinkDialog(prefill: String, onDismiss: () -> Unit, onSubmit: (String) -> Unit) {
    var text by remember { mutableStateOf(prefill) }
    val valid = TikTokParsers.extractTikTokUrl(text) != null
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Link, null) },
        title = { Text("Save from a link") },
        text = {
            Column {
                Text(
                    "Paste a link to a public TikTok video or a LIVE replay the creator posted. It downloads in the background.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("TikTok link") },
                    placeholder = { Text("https://www.tiktok.com/@…/video/…") },
                    isError = text.isNotBlank() && !valid,
                    supportingText = { if (text.isNotBlank() && !valid) Text("That isn't a tiktok.com link") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = {
                    onSubmit(text)
                    onDismiss()
                },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
