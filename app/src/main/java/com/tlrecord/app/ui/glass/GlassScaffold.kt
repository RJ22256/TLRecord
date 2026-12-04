package com.tlrecord.app.ui.glass

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource

/** Height of the content row of [GlassScaffold]'s top bar, below the status bar. */
val GlassTopBarHeight = 64.dp

/**
 * A screen with the glowing backdrop, content that scrolls under a frosted top bar, and room
 * at the bottom for the floating tab bar. [content] gets the padding it should apply.
 */
@Composable
fun GlassScaffold(
    title: @Composable () -> Unit,
    scrolled: Boolean,
    modifier: Modifier = Modifier,
    navigationIcon: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    overlay: @Composable BoxScope.() -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    val haze = remember { HazeState() }
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + GlassTopBarHeight
    val bottom = LocalBottomBarSpace.current
    // Material's Scaffold normally sets the text colour; this replaces it.
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
        Box(modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().hazeSource(haze)) {
                GlassBackdrop()
                content(PaddingValues(top = top, bottom = bottom))
            }
            GlassTopBar(haze, scrolled, title, navigationIcon, actions)
            overlay()
        }
    }
}

@Composable
private fun GlassTopBar(
    haze: HazeState,
    scrolled: Boolean,
    title: @Composable () -> Unit,
    navigationIcon: (@Composable () -> Unit)?,
    actions: @Composable RowScope.() -> Unit,
) {
    val glass by animateFloatAsState(if (scrolled) 1f else 0f, tween(220), label = "topbar")
    val c = glassColors()
    Box(Modifier.fillMaxWidth()) {
        // The frosted layer fades in once content starts sliding under the bar.
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer { alpha = glass }
                .glassBlur(haze, RectangleShape, edge = false),
        )
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(1.dp)
                .graphicsLayer { alpha = glass }
                .background(if (c.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f)),
        )
        Row(
            Modifier
                .statusBarsPadding()
                .fillMaxWidth()
                .height(GlassTopBarHeight)
                .padding(start = if (navigationIcon != null) 8.dp else 20.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (navigationIcon != null) {
                navigationIcon()
                Spacer(Modifier.width(8.dp))
            }
            Box(Modifier.weight(1f)) {
                ProvideTextStyle(MaterialTheme.typography.headlineSmall) { title() }
            }
            actions()
        }
    }
}

/** Round glass button, as used for back and for the floating action next to the tab bar. */
@Composable
fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    haze: HazeState? = null,
    tint: Color? = null,
    iconTint: Color = MaterialTheme.colorScheme.onSurface,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.9f else 1f, label = "press")
    Box(
        modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(if (haze != null || tint != null) Modifier.glassBlur(haze, CircleShape, tint) else Modifier.glassCard(CircleShape, strong = true))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription, tint = iconTint, modifier = Modifier.size(size * 0.48f))
    }
}

/** Pill-shaped choice chip: glass when idle, solid brand colour when chosen. */
@Composable
fun GlassFilterChip(selected: Boolean, onClick: () -> Unit, label: String, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(50)
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier
            .height(36.dp)
            .then(
                if (selected) Modifier.clip(shape).background(scheme.primary).glassEdge(shape)
                else Modifier.glassCard(shape),
            )
            .clickable(onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) scheme.onPrimary else scheme.onSurface,
        )
    }
}
