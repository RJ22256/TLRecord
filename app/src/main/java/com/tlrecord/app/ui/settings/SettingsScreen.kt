@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.tlrecord.app.ui.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tlrecord.app.BuildConfig
import com.tlrecord.app.container
import com.tlrecord.app.data.Quality
import com.tlrecord.app.data.ThemeMode
import com.tlrecord.app.record.Notifications
import com.tlrecord.app.record.RecorderService
import com.tlrecord.app.ui.LocalSnackbar
import com.tlrecord.app.ui.components.BrandMark
import com.tlrecord.app.ui.components.IconTile
import com.tlrecord.app.ui.rememberNotificationPermission
import com.tlrecord.app.ui.theme.Brand
import com.tlrecord.app.util.Format
import kotlinx.coroutines.launch

private val intervals = listOf(30, 60, 120, 300, 600)

@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val container = context.container
    val store = container.store
    val state by store.state.collectAsStateWithLifecycle()
    val settings = state.settings
    val snackbar = LocalSnackbar.current
    val scope = rememberCoroutineScope()
    val askNotifications = rememberNotificationPermission()
    var editSession by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme

    if (editSession) {
        SessionDialog(
            current = settings.sessionId,
            onDismiss = { editSession = false },
            onSave = { value ->
                store.updateSettings { it.copy(sessionId = value.trim()) }
                editSession = false
            },
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = { Text("Settings", style = MaterialTheme.typography.headlineSmall) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Group("Watching") {
                    SwitchRow(
                        icon = Icons.Rounded.WifiTethering,
                        tint = Brand.Rec,
                        title = "Watch creators",
                        body = "Check your watchlist in the background and record automatically",
                        checked = settings.monitoring,
                        onChange = { on ->
                            store.updateSettings { it.copy(monitoring = on) }
                            if (on) askNotifications()
                            RecorderService.sync(context)
                        },
                    )
                    Divider()
                    ChoiceRow(
                        icon = Icons.Rounded.Timer,
                        tint = scheme.secondary,
                        title = "Check every",
                        body = "Shorter catches the start of a LIVE; longer saves battery",
                    ) {
                        intervals.forEach { seconds ->
                            FilterChip(
                                selected = settings.pollSeconds == seconds,
                                onClick = { store.updateSettings { it.copy(pollSeconds = seconds) } },
                                label = { Text(Notifications.formatInterval(seconds)) },
                            )
                        }
                    }
                    Divider()
                    SwitchRow(
                        icon = Icons.Rounded.NotificationsActive,
                        tint = scheme.tertiary,
                        title = "LIVE alerts",
                        body = "Notify me when a creator goes LIVE",
                        checked = settings.notifyOnLive,
                        onChange = { on ->
                            store.updateSettings { it.copy(notifyOnLive = on) }
                            if (on) askNotifications()
                        },
                    )
                }
            }
            item {
                Group("Recording") {
                    ChoiceRow(
                        icon = Icons.Rounded.HighQuality,
                        tint = Brand.Rec,
                        title = "Quality",
                        body = settings.quality.detail,
                    ) {
                        Quality.entries.forEach { q ->
                            FilterChip(
                                selected = settings.quality == q,
                                onClick = { store.updateSettings { it.copy(quality = q) } },
                                label = { Text(q.label) },
                            )
                        }
                    }
                    Divider()
                    SwitchRow(
                        icon = Icons.Rounded.Movie,
                        tint = scheme.secondary,
                        title = "Convert to MP4",
                        body = "Plays in any gallery or editor. Runs for a moment after each LIVE, without re-encoding.",
                        checked = settings.convertToMp4,
                        onChange = { on -> store.updateSettings { it.copy(convertToMp4 = on) } },
                    )
                    Divider()
                    NavRow(
                        icon = Icons.Rounded.VpnKey,
                        tint = scheme.tertiary,
                        title = "Age-restricted LIVEs",
                        body = if (settings.sessionId.isBlank()) "Not set up · only needed for 18+ LIVEs" else "Your TikTok session is saved on this phone",
                        onClick = { editSession = true },
                    )
                }
            }
            item {
                Group("Appearance") {
                    ChoiceRow(icon = Icons.Rounded.Palette, tint = scheme.secondary, title = "Theme", body = null) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.theme == mode,
                                onClick = { store.updateSettings { it.copy(theme = mode) } },
                                label = { Text(mode.label) },
                            )
                        }
                    }
                }
            }
            item {
                Group("Phone") {
                    NavRow(
                        icon = Icons.Rounded.BatteryChargingFull,
                        tint = scheme.tertiary,
                        title = "Battery optimisation",
                        body = "Set TLRecord to Unrestricted so Android doesn't pause it",
                        onClick = {
                            runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
                        },
                    )
                    Divider()
                    NavRow(
                        icon = Icons.Rounded.Notifications,
                        tint = Brand.Rec,
                        title = "Notifications",
                        body = "Choose which alerts you get",
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                                )
                            }
                        },
                    )
                }
            }
            item {
                val total = state.recordings.sumOf { it.sizeBytes }
                Group("Storage") {
                    InfoRow(
                        icon = Icons.Rounded.Folder,
                        tint = scheme.secondary,
                        title = "${state.recordings.size} ${if (state.recordings.size == 1) "recording" else "recordings"} · ${Format.bytes(total)}",
                        body = container.recordingsDir.absolutePath,
                    )
                    Divider()
                    NavRow(
                        icon = Icons.Rounded.Refresh,
                        tint = scheme.tertiary,
                        title = "Rescan folder",
                        body = "Add videos you copied into the recordings folder",
                        onClick = {
                            scope.launch {
                                val found = container.library.rescan()
                                snackbar.showSnackbar(if (found == 0) "No new videos found" else "Added $found to your library")
                            }
                        },
                    )
                }
            }
            item {
                Group("About") {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        BrandMark(40.dp)
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text("TLRecord ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Not affiliated with TikTok. Record and share only what you have the right to keep.",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }
                    Divider()
                    NavRow(
                        icon = Icons.Rounded.Code,
                        tint = scheme.onSurfaceVariant,
                        title = "Source code",
                        body = "github.com/RJ22256/TLRecord",
                        onClick = {
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/RJ22256/TLRecord"))) }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    Column {
        Text(
            title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 8.dp, bottom = 8.dp),
        )
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
            Column { content() }
        }
    }
}

@Composable
private fun Divider() = HorizontalDivider(Modifier.padding(start = 70.dp), color = MaterialTheme.colorScheme.outlineVariant)

@Composable
private fun RowText(title: String, body: String?, modifier: Modifier) {
    Column(modifier) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        if (body != null) {
            Spacer(Modifier.height(2.dp))
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SwitchRow(icon: ImageVector, tint: Color, title: String, body: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(icon, tint)
        Spacer(Modifier.width(14.dp))
        RowText(title, body, Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun NavRow(icon: ImageVector, tint: Color, title: String, body: String?, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(icon, tint)
        Spacer(Modifier.width(14.dp))
        RowText(title, body, Modifier.weight(1f))
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun InfoRow(icon: ImageVector, tint: Color, title: String, body: String?) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        IconTile(icon, tint)
        Spacer(Modifier.width(14.dp))
        RowText(title, body, Modifier.weight(1f))
    }
}

@Composable
private fun ChoiceRow(icon: ImageVector, tint: Color, title: String, body: String?, chips: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon, tint)
            Spacer(Modifier.width(14.dp))
            RowText(title, body, Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        FlowRow(
            Modifier.padding(start = 54.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) { chips() }
    }
}

@Composable
private fun SessionDialog(current: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var value by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.VpnKey, null) },
        title = { Text("Age-restricted LIVEs") },
        text = {
            Column {
                Text(
                    "TikTok only shows 18+ LIVEs to signed-in adults. To record them, paste the sessionid cookie from tiktok.com in a browser where you're signed in " +
                        "(Developer tools → Application → Cookies). It stays on this phone and is only sent to tiktok.com.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    label = { Text("sessionid") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSave(value) }) { Text("Save") } },
        dismissButton = {
            Row {
                if (current.isNotBlank()) TextButton(onClick = { onSave("") }) { Text("Remove") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}
