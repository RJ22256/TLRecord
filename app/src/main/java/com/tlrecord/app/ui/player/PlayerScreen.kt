package com.tlrecord.app.ui.player

import android.app.Activity
import android.net.Uri
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.tlrecord.app.container
import com.tlrecord.app.util.Format
import kotlinx.coroutines.delay
import java.io.File

/**
 * Smoked glass for use over video. A video surface can't be blurred from Compose,
 * so this relies on a dark tint, a top sheen and a lit rim instead.
 */
private fun Modifier.videoGlass(shape: Shape): Modifier = this
    .clip(shape)
    .background(Color(0xFF0E0E14).copy(alpha = 0.55f))
    .background(Brush.verticalGradient(0f to Color.White.copy(alpha = 0.14f), 0.6f to Color.Transparent))
    .border(
        1.dp,
        Brush.linearGradient(
            0f to Color.White.copy(alpha = 0.35f),
            0.5f to Color.White.copy(alpha = 0.06f),
            1f to Color.White.copy(alpha = 0.18f),
        ),
        shape,
    )

@Composable
private fun VideoGlassButton(icon: ImageVector, description: String?, onClick: () -> Unit, size: Dp = 44.dp) {
    Box(
        Modifier
            .size(size)
            .videoGlass(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, tint = Color.White, modifier = Modifier.size(size * 0.5f))
    }
}

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(recordingId: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val container = context.container
    val state by container.store.state.collectAsStateWithLifecycle()
    val recording = state.recordings.firstOrNull { it.id == recordingId }
    val path = recording?.filePath
    var error by remember { mutableStateOf<String?>(null) }
    var controls by remember { mutableStateOf(true) }
    var playing by remember { mutableStateOf(true) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var scrubbing by remember { mutableStateOf(false) }
    var scrubValue by remember { mutableFloatStateOf(0f) }

    // Light status bar icons over the black player, restored on the way out.
    val view = LocalView.current
    DisposableEffect(Unit) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val before = controller?.isAppearanceLightStatusBars
        controller?.isAppearanceLightStatusBars = false
        onDispose { if (before != null) controller?.isAppearanceLightStatusBars = before }
    }

    val player = remember(path) {
        ExoPlayer.Builder(context).build().apply {
            if (path != null) {
                setMediaItem(MediaItem.fromUri(Uri.fromFile(File(path))))
                prepare()
                playWhenReady = true
            }
        }
    }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(e: PlaybackException) {
                error = e.errorCodeName
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }
    LaunchedEffect(player) {
        while (true) {
            position = player.currentPosition.coerceAtLeast(0)
            duration = player.duration.takeIf { it > 0 } ?: 0L
            delay(250)
        }
    }
    // Controls fade away while the video plays and come back with a tap.
    LaunchedEffect(controls, playing, scrubbing) {
        if (controls && playing && !scrubbing) {
            delay(3_500)
            controls = false
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, player) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) player.pause() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    useController = false
                    setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                    this.player = player
                }
            },
            update = { it.player = player },
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            Modifier
                .fillMaxSize()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { controls = !controls },
        )

        AnimatedVisibility(controls || error != null || recording == null, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent)))
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VideoGlassButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            recording?.title?.ifBlank { null } ?: recording?.username?.let { "@$it" } ?: "Recording",
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (recording != null) {
                            Text(
                                listOfNotNull(
                                    recording.username.takeIf { it.isNotBlank() }?.let { "@$it" },
                                    Format.stamp(recording.startedAt),
                                    Format.bytes(recording.sizeBytes).takeIf { recording.sizeBytes > 0 },
                                ).joinToString(" · "),
                                color = Color.White.copy(alpha = 0.7f),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                            )
                        }
                    }
                    if (recording != null) {
                        Spacer(Modifier.width(12.dp))
                        VideoGlassButton(Icons.Rounded.Share, "Share", {
                            runCatching { context.startActivity(container.library.shareIntent(recording)) }
                        })
                    }
                }

                if (recording != null && error == null) {
                    Column(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .fillMaxWidth()
                            .videoGlass(RoundedCornerShape(28.dp))
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                Format.duration(if (scrubbing) scrubValue.toLong() else position),
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium,
                            )
                            Slider(
                                value = if (scrubbing) scrubValue else position.toFloat().coerceAtMost(duration.toFloat().coerceAtLeast(1f)),
                                onValueChange = {
                                    scrubbing = true
                                    scrubValue = it
                                },
                                onValueChangeFinished = {
                                    player.seekTo(scrubValue.toLong())
                                    scrubbing = false
                                },
                                valueRange = 0f..duration.coerceAtLeast(1L).toFloat(),
                                enabled = duration > 0,
                                colors = SliderDefaults.colors(
                                    thumbColor = Color.White,
                                    activeTrackColor = Color.White,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.25f),
                                    disabledThumbColor = Color.White.copy(alpha = 0.5f),
                                    disabledActiveTrackColor = Color.White.copy(alpha = 0.5f),
                                    disabledInactiveTrackColor = Color.White.copy(alpha = 0.2f),
                                ),
                                modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                            )
                            Text(
                                if (duration > 0) Format.duration(duration) else "LIVE",
                                color = Color.White.copy(alpha = 0.75f),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                            VideoGlassButton(Icons.Rounded.Replay10, "Back 10 seconds", {
                                player.seekTo((player.currentPosition - 10_000).coerceAtLeast(0))
                            })
                            Spacer(Modifier.width(28.dp))
                            VideoGlassButton(
                                if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                if (playing) "Pause" else "Play",
                                {
                                    if (player.isPlaying) {
                                        player.pause()
                                    } else {
                                        if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
                                        player.play()
                                    }
                                },
                                size = 64.dp,
                            )
                            Spacer(Modifier.width(28.dp))
                            VideoGlassButton(Icons.Rounded.Forward10, "Forward 10 seconds", {
                                player.seekTo(player.currentPosition + 10_000)
                            })
                        }
                    }
                }
            }
        }

        if (recording == null || error != null) {
            Column(
                Modifier
                    .align(Alignment.Center)
                    .padding(32.dp)
                    .videoGlass(RoundedCornerShape(28.dp))
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    if (recording == null) "This recording no longer exists" else "This video can't play here",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                )
                if (recording != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Some LIVEs use a format Android's player doesn't support. Another video player app can usually open it.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.75f),
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = { runCatching { context.startActivity(container.library.openWithIntent(recording)) } }) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Open with…")
                    }
                }
            }
        }
    }
}
