@file:OptIn(ExperimentalMaterial3Api::class)

package com.tlrecord.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.tlrecord.app.container
import com.tlrecord.app.data.LiveStatus
import com.tlrecord.app.data.Profile
import com.tlrecord.app.data.Recording
import com.tlrecord.app.data.RecordingProgress
import com.tlrecord.app.data.RecordingSource
import com.tlrecord.app.data.RecordingState
import com.tlrecord.app.record.Notifications
import com.tlrecord.app.record.RecorderService
import com.tlrecord.app.ui.components.Avatar
import com.tlrecord.app.ui.components.BrandMark
import com.tlrecord.app.ui.components.EmptyState
import com.tlrecord.app.ui.components.GlassChip
import com.tlrecord.app.ui.components.LiveBadge
import com.tlrecord.app.ui.components.PulsingDot
import com.tlrecord.app.ui.components.SectionHeader
import com.tlrecord.app.ui.components.gradientFor
import com.tlrecord.app.ui.glass.GlassScaffold
import com.tlrecord.app.ui.glass.glassCard
import com.tlrecord.app.ui.glass.glassEdge
import com.tlrecord.app.ui.LocalShowPro
import com.tlrecord.app.ui.pro.ProBadge
import com.tlrecord.app.ui.rememberNotificationPermission
import com.tlrecord.app.ui.theme.Brand
import com.tlrecord.app.ui.theme.LocalExtraColors
import com.tlrecord.app.util.Format
import com.tlrecord.app.util.rememberNow

@Composable
fun HomeScreen(onOpenProfile: (String) -> Unit, onAddCreator: () -> Unit) {
    val context = LocalContext.current
    val store = context.container.store
    val state by store.state.collectAsStateWithLifecycle()
    val live by store.live.collectAsStateWithLifecycle()
    val progress by store.progress.collectAsStateWithLifecycle()
    val now by rememberNow()
    val askNotifications = rememberNotificationPermission()
    val isPro by context.container.pro.isPro.collectAsStateWithLifecycle()
    val showPro = LocalShowPro.current

    val activeByUser: Map<String, Recording> = state.recordings
        .filter { it.state == RecordingState.RECORDING && it.source == RecordingSource.LIVE }
        .associateBy { it.username }
    val profiles = state.profiles.sortedWith(
        compareByDescending<Profile> { activeByUser.containsKey(it.username) }
            .thenByDescending { live[it.username]?.isLive == true }
            .thenByDescending { it.lastLiveAt ?: 0L }
            .thenBy { it.displayName.lowercase() },
    )
    val liveNow = profiles.filter { live[it.username]?.isLive == true || activeByUser.containsKey(it.username) }
    val saved = state.recordings.count { it.state == RecordingState.READY }

    val listState = rememberLazyListState()
    val scrolled by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 8 } }

    GlassScaffold(
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BrandMark(26.dp)
                Spacer(Modifier.width(10.dp))
                Text("TLRecord")
            }
        },
        scrolled = scrolled,
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(top = padding.calculateTopPadding() + 4.dp, bottom = padding.calculateBottomPadding()),
        ) {
            item {
                MonitorCard(
                    monitoring = state.settings.monitoring,
                    creators = profiles.size,
                    liveCount = liveNow.size,
                    recordingCount = activeByUser.size,
                    savedCount = saved,
                    pollSeconds = state.settings.pollSeconds,
                    isPro = isPro,
                    onGetPro = showPro,
                    onToggle = { on ->
                        store.updateSettings { it.copy(monitoring = on) }
                        if (on) askNotifications()
                        RecorderService.sync(context)
                    },
                )
            }
            if (liveNow.isNotEmpty()) {
                item { SectionHeader("Live now", count = liveNow.size) }
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(liveNow, key = { it.username }) { p ->
                            LiveCard(
                                profile = p,
                                status = live[p.username],
                                recording = activeByUser[p.username],
                                progress = activeByUser[p.username]?.let { progress[it.id] },
                                now = now,
                                onClick = { onOpenProfile(p.username) },
                            )
                        }
                    }
                }
            }
            item { SectionHeader("Watchlist", count = profiles.size.takeIf { it > 0 }) }
            if (profiles.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Rounded.WifiTethering,
                        title = "Never miss a LIVE",
                        body = "Add the creators you follow. TLRecord checks when they go LIVE and records the whole stream to your phone.",
                        actionLabel = "Add your first creator",
                        onAction = onAddCreator,
                    )
                }
            }
            items(profiles, key = { it.username }) { p ->
                val rec = activeByUser[p.username]
                ProfileRow(
                    profile = p,
                    status = live[p.username],
                    recording = rec,
                    bytes = rec?.let { progress[it.id]?.bytes },
                    now = now,
                    onClick = { onOpenProfile(p.username) },
                    onToggleAuto = { store.updateProfile(p.username) { it.copy(autoRecord = !it.autoRecord) } },
                )
            }
        }
    }
}

@Composable
private fun MonitorCard(
    monitoring: Boolean,
    creators: Int,
    liveCount: Int,
    recordingCount: Int,
    savedCount: Int,
    pollSeconds: Int,
    isPro: Boolean,
    onGetPro: () -> Unit,
    onToggle: (Boolean) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val background = if (monitoring) {
        Brush.linearGradient(listOf(scheme.primary.copy(alpha = 0.14f), scheme.secondary.copy(alpha = 0.12f)))
    } else {
        Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))
    }
    Box(
        Modifier
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .fillMaxWidth()
            .glassCard(MaterialTheme.shapes.large, strong = true)
            .background(background)
            .padding(18.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(if (monitoring) scheme.primary else scheme.surfaceContainerHighest),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.WifiTethering,
                        null,
                        tint = if (monitoring) scheme.onPrimary else scheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (monitoring) "Watching" else "Paused", style = MaterialTheme.typography.titleLarge)
                        if (monitoring && creators > 0) {
                            Spacer(Modifier.width(8.dp))
                            PulsingDot(LocalExtraColors.current.success)
                        }
                    }
                    Text(
                        when {
                            creators == 0 -> "Add creators to start"
                            monitoring -> "Checks every ${Notifications.formatInterval(pollSeconds)} · $creators ${if (creators == 1) "creator" else "creators"}"
                            else -> "Turn on to record automatically"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = monitoring,
                    onCheckedChange = onToggle,
                    colors = SwitchDefaults.colors(checkedTrackColor = scheme.primary),
                )
            }
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth()) {
                Stat("Live now", liveCount, Modifier.weight(1f), highlight = liveCount > 0)
                Stat("Recording", recordingCount, Modifier.weight(1f), highlight = recordingCount > 0)
                Stat("Saved", savedCount, Modifier.weight(1f))
            }
            if (!isPro) {
                Spacer(Modifier.height(14.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(scheme.onSurface.copy(alpha = 0.05f))
                        .clickable(onClick = onGetPro)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ProBadge()
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "Free plan records 1 LIVE at a time",
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Text("Get Pro", style = MaterialTheme.typography.labelLarge, color = scheme.primary)
                }
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: Int, modifier: Modifier, highlight: Boolean = false) {
    Column(modifier) {
        Text(
            value.toString(),
            style = MaterialTheme.typography.headlineSmall,
            color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun LiveCard(
    profile: Profile,
    status: LiveStatus?,
    recording: Recording?,
    progress: RecordingProgress?,
    now: Long,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .width(168.dp)
            .height(224.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(gradientFor(profile.username))
            .clickable(onClick = onClick),
    ) {
        val cover = status?.coverUrl ?: recording?.coverUrl
        if (cover != null) {
            AsyncImage(cover, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Avatar(profile.avatarUrl, profile.displayName, 72.dp, live = true)
            }
        }
        Box(Modifier.fillMaxSize().background(LocalExtraColors.current.scrim))
        Box(Modifier.fillMaxSize().glassEdge(MaterialTheme.shapes.medium))
        Row(
            Modifier.padding(10.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            if (recording != null) LiveBadge("REC ${Format.duration(now - recording.startedAt)}") else LiveBadge()
            status?.viewers?.let { GlassChip(Format.compact(it), icon = Icons.Rounded.Visibility) }
        }
        Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(profile.avatarUrl, profile.displayName, 24.dp)
                Spacer(Modifier.width(6.dp))
                Text(
                    profile.displayName,
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val subtitle = status?.title ?: recording?.title
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.85f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (progress != null) {
                Spacer(Modifier.height(4.dp))
                Text(Format.bytes(progress.bytes), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
            }
        }
    }
}

@Composable
private fun ProfileRow(
    profile: Profile,
    status: LiveStatus?,
    recording: Recording?,
    bytes: Long?,
    now: Long,
    onClick: () -> Unit,
    onToggleAuto: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val isLive = status?.isLive == true || recording != null
    Box(
        Modifier
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .fillMaxWidth()
            .glassCard(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
    ) {
        Row(Modifier.padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(profile.avatarUrl, profile.displayName, 50.dp, live = isLive)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(profile.displayName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("@${profile.username}", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1)
                Spacer(Modifier.height(4.dp))
                StatusLine(profile, status, recording, bytes, now)
            }
            IconButton(onClick = onToggleAuto) {
                Icon(
                    if (profile.autoRecord) Icons.Rounded.RadioButtonChecked else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = if (profile.autoRecord) "Auto-record on" else "Auto-record off",
                    tint = if (profile.autoRecord) Brand.Rec else scheme.outline,
                )
            }
        }
    }
}

@Composable
private fun StatusLine(profile: Profile, status: LiveStatus?, recording: Recording?, bytes: Long?, now: Long) {
    val scheme = MaterialTheme.colorScheme
    val live = LocalExtraColors.current.live
    Row(verticalAlignment = Alignment.CenterVertically) {
        when {
            recording != null -> {
                PulsingDot(live, 6.dp)
                Spacer(Modifier.width(6.dp))
                val size = bytes?.let { " · ${Format.bytes(it)}" }.orEmpty()
                Text(
                    "Recording ${Format.duration(now - recording.startedAt)}$size",
                    style = MaterialTheme.typography.labelMedium,
                    color = live,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            status?.isLive == true && status.waitingForPro -> {
                PulsingDot(live, 6.dp)
                Spacer(Modifier.width(6.dp))
                Text("LIVE · not recording", style = MaterialTheme.typography.labelMedium, color = live, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(6.dp))
                ProBadge()
            }
            status?.isLive == true -> {
                PulsingDot(live, 6.dp)
                Spacer(Modifier.width(6.dp))
                val viewers = status.viewers?.let { " · ${Format.compact(it)} watching" }.orEmpty()
                Text("LIVE now$viewers", style = MaterialTheme.typography.labelMedium, color = live, fontWeight = FontWeight.SemiBold)
            }
            status?.error != null -> Text(
                "Couldn't check · ${status.error}",
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            else -> {
                val last = profile.lastLiveAt?.let { "last LIVE ${Format.ago(it, now)}" }
                val checked = status?.let { "checked ${Format.ago(it.checkedAt, now)}" }
                Text(
                    listOfNotNull("Offline", last ?: checked).joinToString(" · "),
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        if (!profile.autoRecord && recording == null) {
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(scheme.surfaceContainerHighest)
                    .padding(horizontal = 5.dp, vertical = 1.dp),
            ) {
                Text("manual", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
            }
        }
    }
}
