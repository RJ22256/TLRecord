package com.tlrecord.app.ui.glass

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tlrecord.app.ui.theme.Brand
import com.tlrecord.app.ui.theme.LocalExtraColors
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

/** Colours for TLRecord's glass surfaces, tuned separately for light and dark. */
@Immutable
data class GlassColors(
    /** Fill for glass cards that sit on the backdrop without live blur. */
    val fill: Color,
    val fillStrong: Color,
    /** Tint laid over live-blurred content (tab bar, top bars). */
    val tint: Color,
    /** The lighter pill that marks the selected tab. */
    val lens: Color,
    val edgeTop: Color,
    val edgeMid: Color,
    val edgeBottom: Color,
    /** Soft highlight across the top of a surface. */
    val sheen: Color,
    /** Used instead of blur on Android 10 and 11, which can't blur what's behind a view. */
    val fallback: Color,
    val isDark: Boolean,
)

private val DarkGlass = GlassColors(
    fill = Color.White.copy(alpha = 0.055f),
    fillStrong = Color.White.copy(alpha = 0.085f),
    tint = Color(0xFF121218).copy(alpha = 0.55f),
    lens = Color.White.copy(alpha = 0.13f),
    edgeTop = Color.White.copy(alpha = 0.28f),
    edgeMid = Color.White.copy(alpha = 0.05f),
    edgeBottom = Color.White.copy(alpha = 0.13f),
    sheen = Color.White.copy(alpha = 0.07f),
    fallback = Color(0xFF17171F).copy(alpha = 0.97f),
    isDark = true,
)

private val LightGlass = GlassColors(
    fill = Color.White.copy(alpha = 0.58f),
    fillStrong = Color.White.copy(alpha = 0.74f),
    tint = Color.White.copy(alpha = 0.58f),
    lens = Color(0xFF14131B).copy(alpha = 0.07f),
    edgeTop = Color.White,
    edgeMid = Color.White.copy(alpha = 0.55f),
    edgeBottom = Color(0xFF14131B).copy(alpha = 0.08f),
    sheen = Color.White.copy(alpha = 0.55f),
    fallback = Color(0xFFFBFAFD).copy(alpha = 0.97f),
    isDark = false,
)

@Composable
fun glassColors(): GlassColors = if (LocalExtraColors.current.isDark) DarkGlass else LightGlass

/** The blur source for the tab bar: everything the app draws under it. */
val LocalAppHaze = compositionLocalOf<HazeState?> { null }

/** Space the floating tab bar takes at the bottom, so lists can scroll clear of it. */
val LocalBottomBarSpace = compositionLocalOf { 0.dp }

/** The light catching the rim of a piece of glass: bright top-left, faint middle, soft bottom-right. */
@Composable
fun Modifier.glassEdge(shape: Shape, width: Dp = 1.dp): Modifier {
    val c = glassColors()
    return border(
        width = width,
        brush = Brush.linearGradient(
            0f to c.edgeTop,
            0.45f to c.edgeMid,
            1f to c.edgeBottom,
            start = Offset.Zero,
            end = Offset.Infinite,
        ),
        shape = shape,
    )
}

/** Frosted card for content that sits on the glowing backdrop. */
@Composable
fun Modifier.glassCard(shape: Shape = MaterialTheme.shapes.large, strong: Boolean = false): Modifier {
    val c = glassColors()
    return this
        .clip(shape)
        .background(if (strong) c.fillStrong else c.fill)
        .background(Brush.verticalGradient(0f to c.sheen, 0.55f to Color.Transparent))
        .glassEdge(shape)
}

/** Live glass: blurs whatever scrolls underneath, then adds tint, sheen and a lit edge. */
@Composable
fun Modifier.glassBlur(
    state: HazeState?,
    shape: Shape,
    tint: Color? = null,
    blurRadius: Dp = 26.dp,
    edge: Boolean = true,
): Modifier {
    val c = glassColors()
    val background = MaterialTheme.colorScheme.background
    val t = tint ?: c.tint
    val base = this.clip(shape)
    val blurred = if (state != null) {
        base.hazeEffect(state = state) {
            this.blurRadius = blurRadius
            this.backgroundColor = background
            this.noiseFactor = 0.04f
            this.tints = listOf(HazeTint(t))
            this.fallbackTint = HazeTint(if (tint != null) t.copy(alpha = 0.96f) else c.fallback)
        }
    } else {
        base.background(if (tint != null) t else c.fallback)
    }
    val lit = blurred.background(Brush.verticalGradient(0f to c.sheen, 0.6f to Color.Transparent))
    return if (edge) lit.glassEdge(shape) else lit
}

/** Soft brand-coloured glow behind every screen, so the glass has something to catch. */
@Composable
fun GlassBackdrop(modifier: Modifier = Modifier) {
    val dark = LocalExtraColors.current.isDark
    val base = MaterialTheme.colorScheme.background
    Canvas(modifier.fillMaxSize()) {
        drawRect(base)
        glow(Offset(size.width * 0.05f, size.height * 0.02f), size.width * 0.95f, Brand.Rec.copy(alpha = if (dark) 0.30f else 0.22f))
        glow(Offset(size.width * 1.0f, size.height * 0.16f), size.width * 0.85f, Brand.Violet.copy(alpha = if (dark) 0.34f else 0.24f))
        glow(Offset(size.width * 0.15f, size.height * 0.78f), size.width * 0.9f, Brand.Violet.copy(alpha = if (dark) 0.14f else 0.12f))
        glow(Offset(size.width * 0.95f, size.height * 0.95f), size.width * 0.7f, Brand.Rec.copy(alpha = if (dark) 0.12f else 0.10f))
    }
}

private fun DrawScope.glow(center: Offset, radius: Float, color: Color) {
    drawCircle(
        brush = Brush.radialGradient(listOf(color, color.copy(alpha = 0f)), center = center, radius = radius),
        radius = radius,
        center = center,
    )
}
