@file:OptIn(ExperimentalMaterial3Api::class)

package com.tlrecord.app.ui.profile

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tlrecord.app.container
import com.tlrecord.app.data.Recording
import com.tlrecord.app.data.RecordingSource
import com.tlrecord.app.data.RecordingState
import com.tlrecord.app.record.RecorderService
import com.tlrecord.app.ui.components.Avatar
import com.tlrecord.app.ui.components.GlassChip
import com.tlrecord.app.ui.components.IconTile
import com.tlrecord.app.ui.glass.GlassIconButton
import com.tlrecord.app.ui.glass.GlassScaffold
import com.tlrecord.app.ui.glass.glassCard
import com.tlrecord.app.ui.components.LiveBadge
import com.tlrecord.app.ui.components.SectionHeader
import com.tlrecord.app.ui.library.RecordingCard
import com.tlrecord.app.ui.library.rememberRecordingActions
import com.tlrecord.app.ui.LocalShowPro
import com.tlrecord.app.ui.rememberNotificationPermission
import com.tlrecord.app.ui.theme.Brand
import com.tlrecord.app.util.Format
import com.tlrecord.app.util.rememberNow

@Composable
fun ProfileScreen(username: String, onBack: () -> Unit, onPlay: (Recording) -> Unit) {
    val context = LocalContext.current
    val store = context.container.store
    val state by store.state.collectAsStateWithLifecycle()
    val live by store.live.collectAsStateWithLifecycle()
    val progress by store.progress.collectAsStateWithLifecycle()
    val now by rememberNow()
    val onAction = rememberRecordingActions(onPlay)
    val askNotifications = rememberNotificationPermission()
    val isPro by context.container.pro.isPro.collectAsStateWithLifecycle()
    val showPro = LocalShowPro.current
    var menu by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }

    val profile = state.profiles.firstOrNull { it.username == username }
    val status = live[username]
    val recordings = state.recordings.filter { it.username == username }.sortedByDescending { it.startedAt }
    val active = recordings.firstOrNull { it.state == RecordingState.RECORDING && it.source == RecordingSource.LIVE }
    val isLive = status?.isLive == true || active != null
    val name = profile?.displayName ?: "@$username"

    if (confirmRemove) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = { Text("Stop watching $name?") },
            text = { Text("Their recordings stay in your library.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmRemove = false
                    RecorderService.stopRecording(context, username)
                    store.removeProfile(username)
                    store.clearLive(username)
                    onBack()
                }) { Text("Remove", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmRemove = false }) { Text("Cancel") } },
        )
    }

    val gridState = rememberLazyGridState()
    val scrolled by remember { derivedStateOf { gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 8 } }

    GlassScaffold(
        title = {},
        scrolled = scrolled,
        navigationIcon = { GlassIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack) },
        actions = {
            if (profile != null) {
                Box {
                    GlassIconButton(Icons.Rounded.MoreVert, "More", { menu = true })
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text("Remove from watchlist") },
                            leadingIcon = { Icon(Icons.Rounded.RemoveCircleOutline, null) },
                            onClick = {
                                menu = false
                                confirmRemove = true
                            },
                        )
                    }
                }
            }
        },
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(160.dp),
            state = gridState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding()),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Avatar(profile?.avatarUrl, name, 112.dp, live = isLive)
                    Spacer(Modifier.height(14.dp))
                    Text(name, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                    Text("@$username", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        when {
                            active != null -> LiveBadge("REC ${Format.duration(now - active.startedAt)}")
                            isLive -> LiveBadge()
                            else -> GlassChip(
                                profile?.lastLiveAt?.let { "LAST LIVE ${Format.ago(it, now).uppercase()}" } ?: "OFFLINE",
                            )
                        }
                        status?.viewers?.takeIf { isLive }?.let { GlassChip("${Format.compact(it)} WATCHING") }
                    }
                    if (isLive && !status?.title.isNullOrBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            status?.title.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 24.dp),
                        )
                    }
                    Spacer(Modifier.height(20.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (active != null) {
                            Button(
                                onClick = { RecorderService.stopRecording(context, username) },
                                modifier = Modifier.weight(1f).height(50.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.inverseSurface,
                                    contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                                ),
                            ) {
                                Icon(Icons.Rounded.Stop, null)
                                Spacer(Modifier.width(8.dp))
                                Text("Stop recording")
                            }
                        } else {
                            Button(
                                onClick = {
                                    val othersRecording = state.recordings.any {
                                        it.state == RecordingState.RECORDING && it.source == RecordingSource.LIVE && it.username != username
                                    }
                                    if (!isPro && othersRecording) {
                                        showPro()
                                    } else {
                                        askNotifications()
                                        RecorderService.recordNow(context, username)
                                    }
                                },
                                modifier = Modifier.weight(1f).height(50.dp),
                            ) {
                                Icon(Icons.Rounded.FiberManualRecord, null)
                                Spacer(Modifier.width(8.dp))
                                Text("Record now")
                            }
                        }
                        TextButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse("https://www.tiktok.com/@$username/live")),
                                    )
                                }
                            },
                            modifier = Modifier.weight(1f).height(50.dp).glassCard(CircleShape),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, null)
                            Spacer(Modifier.width(8.dp))
                            Text("Open TikTok")
                        }
                    }
                    if (profile != null) {
                        Spacer(Modifier.height(14.dp))
                        Box(Modifier.glassCard(MaterialTheme.shapes.medium)) {
                            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                IconTile(Icons.Rounded.FiberManualRecord, Brand.Rec)
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Text("Auto-record", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "Record every LIVE from @$username",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = profile.autoRecord,
                                    onCheckedChange = { on -> store.updateProfile(username) { it.copy(autoRecord = on) } },
                                )
                            }
                        }
                    }
                    status?.error?.let { message ->
                        Spacer(Modifier.height(10.dp))
                        Box(Modifier.glassCard(MaterialTheme.shapes.medium)) {
                            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                IconTile(Icons.Rounded.Info, MaterialTheme.colorScheme.secondary)
                                Spacer(Modifier.width(14.dp))
                                Text(
                                    "Last check: $message",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                SectionHeader("Recordings", count = recordings.size, inset = 4.dp)
            }
            if (recordings.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        if (profile?.autoRecord == true) "Their next LIVE will be saved here automatically." else "Tap Record now while they're LIVE to save it here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }
            items(recordings, key = { it.id }) { rec ->
                RecordingCard(rec, profile, progress[rec.id], now, onAction)
            }
        }
    }
}
