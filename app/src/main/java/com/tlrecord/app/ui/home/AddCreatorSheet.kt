@file:OptIn(ExperimentalMaterial3Api::class)

package com.tlrecord.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.tlrecord.app.container
import com.tlrecord.app.data.Profile
import com.tlrecord.app.record.RecorderService
import com.tlrecord.app.tiktok.TikTokException
import com.tlrecord.app.tiktok.TikTokParsers
import com.tlrecord.app.tiktok.UserRoom
import com.tlrecord.app.ui.components.Avatar
import com.tlrecord.app.ui.components.LiveBadge
import com.tlrecord.app.ui.glass.glassCard
import com.tlrecord.app.ui.rememberNotificationPermission
import kotlinx.coroutines.launch

private sealed interface Lookup {
    data object Idle : Lookup
    data object Loading : Lookup
    data class Found(val room: UserRoom) : Lookup
    data class Failed(val username: String, val message: String, val canAddAnyway: Boolean) : Lookup
}

@Composable
fun AddCreatorSheet(prefill: String, onDismiss: () -> Unit, onAdded: (String) -> Unit) {
    val context = LocalContext.current
    val container = context.container
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val askNotifications = rememberNotificationPermission()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val focus = remember { FocusRequester() }

    var input by remember { mutableStateOf(prefill) }
    var lookup by remember { mutableStateOf<Lookup>(Lookup.Idle) }
    var autoRecord by remember { mutableStateOf(true) }
    val existing = container.store.state.value.profiles.map { it.username }.toSet()

    fun search() {
        val username = TikTokParsers.normalizeUsername(input)
        if (username == null) {
            lookup = Lookup.Failed("", "That doesn't look like a TikTok username.", canAddAnyway = false)
            return
        }
        lookup = Lookup.Loading
        scope.launch {
            lookup = try {
                Lookup.Found(container.tiktok.lookup(username))
            } catch (e: TikTokException) {
                val retryable = e.kind == TikTokException.Kind.BLOCKED || e.kind == TikTokException.Kind.NETWORK
                Lookup.Failed(username, e.message ?: "Couldn't look that up", retryable)
            }
        }
    }

    fun add(username: String, nickname: String, avatar: String?) {
        container.store.upsertProfile(
            Profile(username = username, nickname = nickname, avatarUrl = avatar, autoRecord = autoRecord),
        )
        askNotifications()
        RecorderService.sync(context)
        scope.launch { sheetState.hide() }.invokeOnCompletion {
            onDismiss()
            onAdded(username)
        }
    }

    LaunchedEffect(Unit) {
        if (prefill.isNotBlank()) search() else runCatching { focus.requestFocus() }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
        scrimColor = Color.Black.copy(alpha = 0.35f),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .navigationBarsPadding()
                .imePadding()
                .padding(bottom = 16.dp),
        ) {
            Text("Add a creator", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(4.dp))
            Text(
                "Enter their TikTok username or paste a link to their profile.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(20.dp))
            OutlinedTextField(
                value = input,
                onValueChange = {
                    input = it
                    if (lookup !is Lookup.Loading) lookup = Lookup.Idle
                },
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                singleLine = true,
                label = { Text("Username or link") },
                placeholder = { Text("creator.name") },
                leadingIcon = { Icon(Icons.Rounded.AlternateEmail, null) },
                trailingIcon = {
                    IconButton(onClick = { clipboard.getText()?.text?.let { input = it.trim(); search() } }) {
                        Icon(Icons.Rounded.ContentPaste, "Paste")
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { search() }),
                shape = MaterialTheme.shapes.small,
            )
            Spacer(Modifier.height(16.dp))

            when (val l = lookup) {
                Lookup.Idle -> Button(
                    onClick = { search() },
                    enabled = input.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text("Look up") }

                Lookup.Loading -> Row(
                    Modifier.fillMaxWidth().height(52.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
                    Spacer(Modifier.width(12.dp))
                    Text("Checking TikTok…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                is Lookup.Found -> {
                    val room = l.room
                    Box(Modifier.glassCard(MaterialTheme.shapes.medium, strong = true)) {
                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Avatar(room.avatarUrl, room.nickname.ifBlank { room.username }, 52.dp, live = room.isLive)
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(room.nickname.ifBlank { "@${room.username}" }, style = MaterialTheme.typography.titleMedium)
                                Text("@${room.username}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (room.isLive) LiveBadge()
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Auto-record", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Start recording as soon as they go LIVE",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = autoRecord, onCheckedChange = { autoRecord = it })
                    }
                    Spacer(Modifier.height(16.dp))
                    if (room.username in existing) {
                        FilledTonalButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                            Icon(Icons.Rounded.CheckCircle, null)
                            Spacer(Modifier.width(8.dp))
                            Text("Already on your watchlist")
                        }
                    } else {
                        Button(
                            onClick = { add(room.username, room.nickname, room.avatarUrl) },
                            modifier = Modifier.fillMaxWidth().height(52.dp),
                        ) { Text("Add to watchlist") }
                    }
                }

                is Lookup.Failed -> {
                    Text(l.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { search() }, enabled = input.isNotBlank()) { Text("Try again") }
                        if (l.canAddAnyway && l.username !in existing) {
                            TextButton(onClick = { add(l.username, "", null) }) { Text("Add @${l.username} anyway") }
                        }
                    }
                }
            }
        }
    }
}
