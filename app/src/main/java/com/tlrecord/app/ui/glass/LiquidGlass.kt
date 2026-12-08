package com.tlrecord.app.ui.glass

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.IntSize
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max

/**
 * Liquid glass: glass that bends, magnifies and lights what lies behind it, as a real lens would.
 *
 * Mark what the glass sits on with [liquidSource] and draw the glass with [liquidGlass]. The glass
 * reads its source live every frame on the GPU, through an AGSL shader ported from liquid-glass
 * (see [LIQUID_GLASS_SHADER]). It needs Android 13; before that, [LiquidGlass.isSupported] is
 * false and callers draw their blur or tint fallback instead.
 */
object LiquidGlass {
    private val available: Boolean by lazy {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && compiles()
    }

    /** Debug builds: draw the blurred glass instead, to compare the two. Set before the UI starts. */
    var turnedOff = false

    /** Debug builds: which glass of the tab bar is liquid (1 bar, 2 lens, 4 button), and logging of every draw. */
    var parts = 7
    var trace = false

    internal inline fun log(message: () -> String) {
        if (trace) Log.d("TLRecordGlass", message())
    }

    val isSupported: Boolean get() = !turnedOff && available

    private fun compiles(): Boolean = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) RuntimeShader(LIQUID_GLASS_SHADER)
        Log.i("TLRecord", "Liquid glass ready")
        true
    } catch (e: Throwable) {
        // A device whose driver rejects the shader keeps the blurred glass.
        Log.w("TLRecord", "Liquid glass unavailable", e)
        false
    }
}

/** What a piece of liquid glass sees through itself. */
@Stable
class LiquidBackdrop {
    internal var layer: GraphicsLayer? by mutableStateOf(null)
    internal var position: Offset by mutableStateOf(Offset.Zero)
}

/** Everything the app draws, for glass that floats above it (the tab bar). */
val LocalAppBackdrop = compositionLocalOf<LiquidBackdrop?> { null }

/**
 * Records what this draws, so [liquidGlass] elsewhere can see it. The glass must not be inside it.
 * With [draw] false it is only recorded: something that only glass sees.
 */
@Composable
fun Modifier.liquidSource(backdrop: LiquidBackdrop?, draw: Boolean = true, name: String = "source"): Modifier {
    if (backdrop == null || !LiquidGlass.isSupported) return this
    val layer = rememberGraphicsLayer()
    DisposableEffect(backdrop, layer) {
        backdrop.layer = layer
        onDispose { if (backdrop.layer === layer) backdrop.layer = null }
    }
    return this
        .onGloballyPositioned {
            val at = it.positionInWindow()
            if (at != backdrop.position) LiquidGlass.log { "$name moved to $at" }
            backdrop.position = at
        }
        .drawWithContent {
            LiquidGlass.log { "$name recorded" }
            layer.record { this@drawWithContent.drawContent() }
            if (draw) drawLayer(layer)
        }
}

/**
 * One piece of glass. Lengths in px are relative to the modified element; the optics are in the
 * original's design units, of which [unit] px make one.
 */
@Immutable
data class LiquidSpec(
    /** Middle of the glass, px from the element's top left. */
    val center: Offset,
    /** Half its width and height, px. */
    val halfSize: Size,
    /** Corner radius, px (at most half the height: a pill). */
    val cornerRadius: Float,
    val unit: Float,
    val bevel: Float,
    /** Clear glass bends what lies behind; tinted glass is its own colour. */
    val clear: Boolean = true,
    val refract: Float = 44f,
    val magnify: Float = 0f,
    val dispersion: Float = 0.12f,
    val saturation: Float = 1f,
    val blurCenter: Float = 0.35f,
    val blurEdge: Float = 2.2f,
    /** Clear glass: laid over what shows through, by its alpha. Tinted glass: its colour. */
    val tint: Color = Color.Transparent,
    val edgeClear: Float = 0f,
    /** Behind everything: shows where the backdrop has nothing. */
    val surface: Color = Color.White,
    /** The light (rim, caustic, inner shading, reflection) and the shadow scale with it. */
    val strength: Float = 1f,
    val shadow: Float = 0.12f * 0.55f,
    val shadowSoftness: Float = 34f * 0.6f,
    val shadowOffset: Float = 22f * 0.5f,
    /** A press's glow: centre (px from the glass's middle), radius px, amount (0 = none). */
    val glowAt: Offset = Offset.Zero,
    val glowRadius: Float = 0f,
    val glow: Float = 0f,
    /** The pointer's light: centre (px from the glass's middle), radius px, whiteness (0 = none). */
    val lightAt: Offset = Offset.Zero,
    val lightRadius: Float = 0f,
    val light: Float = 0f,
)

/**
 * Draws liquid glass behind this element's content, reading [backdrop]. [spec] runs while drawing,
 * so animated values read there redraw the glass without recomposing; null draws no glass.
 */
@Composable
fun Modifier.liquidGlass(backdrop: LiquidBackdrop?, name: String = "glass", spec: DrawScope.() -> LiquidSpec?): Modifier {
    if (backdrop == null || !LiquidGlass.isSupported || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return this
    val layer = rememberGraphicsLayer()
    val renderer = remember { LiquidRenderer() }
    val position = remember { mutableStateOf(Offset.Zero) }
    return this
        .onGloballyPositioned {
            val at = it.positionInWindow()
            if (at != position.value) LiquidGlass.log { "$name moved to $at" }
            position.value = at
        }
        .drawWithContent {
            LiquidGlass.log { "$name drawn" }
            val source = backdrop.layer
            val s = spec()
            if (source != null && s != null && s.halfSize.minDimension > 0f) {
                renderer.draw(this, layer, source, backdrop.position - position.value, s)
            }
            drawContent()
        }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class LiquidRenderer {
    private val shader = RuntimeShader(LIQUID_GLASS_SHADER)

    fun draw(scope: DrawScope, layer: GraphicsLayer, source: GraphicsLayer, sourceOffset: Offset, s: LiquidSpec) = with(scope) {
        val u = s.unit
        // The layer covers the glass and its shadow, which falls below it.
        val softly = s.shadowSoftness * 1.5f * u
        val below = s.shadowOffset * 1.6f * u + softly + 16f
        val beside = softly + 16f
        val above = max(softly - s.shadowOffset * 1.6f * u, 0f) + 16f
        val left = floor(s.center.x - s.halfSize.width - beside)
        val top = floor(s.center.y - s.halfSize.height - above)
        val width = ceil(s.center.x + s.halfSize.width + beside - left).toInt()
        val height = ceil(s.center.y + s.halfSize.height + below - top).toInt()
        if (width <= 0 || height <= 0) return@with

        layer.record(size = IntSize(width, height)) {
            translate(sourceOffset.x - left, sourceOffset.y - top) { drawLayer(source) }
        }

        val half = Size(max(s.halfSize.width / u, 0.5f), max(s.halfSize.height / u, 0.5f))
        val radius = (s.cornerRadius / u).coerceIn(0f, max(half.minDimension - 0.01f, 0f))
        shader.setFloatUniform("uSize", width.toFloat(), height.toFloat())
        shader.setFloatUniform("uCenter", s.center.x - left, s.center.y - top)
        shader.setFloatUniform("uUnit", u)
        shader.setFloatUniform("uHalf", half.width, half.height)
        shader.setFloatUniform("uRadius", radius)
        shader.setFloatUniform("uBevel", max(s.bevel, 2f))
        shader.setFloatUniform("uTextured", if (s.clear) 1f else 0f)
        shader.setFloatUniform("uOptics", s.refract, s.magnify, s.dispersion, s.saturation)
        shader.setFloatUniform("uBlur", s.blurCenter, s.blurEdge)
        shader.setFloatUniform("uColor", s.tint.red, s.tint.green, s.tint.blue, s.tint.alpha)
        shader.setFloatUniform("uEdgeClear", s.edgeClear)
        shader.setFloatUniform("uSurface", s.surface.red, s.surface.green, s.surface.blue)
        val k = s.strength
        shader.setFloatUniform("uLook", 0.55f * k, 0.08f * k, 0.1f * k, 0.3f * k)
        shader.setFloatUniform("uLook2", 0.02f * k, 0.02f)
        shader.setFloatUniform("uShadow", s.shadow * k, s.shadowSoftness, s.shadowOffset)
        shader.setFloatUniform("uGlow", s.glowAt.x / u, s.glowAt.y / u, s.glowRadius / u, max(s.glow, 0f))
        shader.setFloatUniform("uLight", s.lightAt.x / u, s.lightAt.y / u, s.lightRadius / u, max(s.light, 0f))
        layer.renderEffect = RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()

        translate(left, top) { drawLayer(layer) }
    }
}
