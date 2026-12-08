package com.tlrecord.app.ui.glass

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.tlrecord.app.ui.theme.Brand
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

data class GlassTab(
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
    val showDot: Boolean = false,
)

data class GlassAction(val icon: ImageVector, val label: String, val onClick: () -> Unit)

val GlassNavBarHeight = 64.dp

// liquid-glass's springs (omega, zeta) as Compose springs: stiffness = omega², damping = zeta.
private val SlideSpring = spring<Float>(dampingRatio = 0.75f, stiffness = 14f * 14f)
private val DragSpring = spring<Float>(dampingRatio = 0.999f, stiffness = 40f * 40f)
private val PressSpring = spring<Float>(dampingRatio = 0.6f, stiffness = 16f * 16f)

/** How much the lens swells while it is open: a little wider, much taller (it rises out of the bar). */
private const val TRAVEL_W = 0.12f
private const val TRAVEL_H = 0.35f

/** liquid-glass's lens optics: its design height, and how its numbers scale to it. */
private const val LENS_UNITS = 80f
private const val OPTICS = LENS_UNITS * 1.35f / 120f

/**
 * Floating glass tab bar with an optional round action button beside it.
 *
 * On Android 13+ it is liquid glass: the bar bends and lights the screen behind it, and the
 * selection is a lens that rests as a frosted pill, then clears, swells and magnifies while it
 * travels or is pressed. Drag along the bar and the lens follows the finger. Older versions get
 * blurred glass and a sliding pill.
 */
@Composable
fun GlassNavBar(
    tabs: List<GlassTab>,
    selected: Int,
    onSelect: (Int) -> Unit,
    haze: HazeState?,
    action: GlassAction?,
    modifier: Modifier = Modifier,
    backdrop: LiquidBackdrop? = null,
) {
    val liquid = backdrop != null && LiquidGlass.isSupported
    Row(
        modifier
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, bottom = 10.dp)
            .fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val bar = Modifier.weight(1f).height(GlassNavBarHeight)
        if (liquid) LiquidTabBar(tabs, selected, onSelect, backdrop!!, bar)
        else BlurTabBar(tabs, selected, onSelect, haze, bar)

        AnimatedVisibility(
            visible = action != null,
            enter = scaleIn(spring(dampingRatio = 0.6f)) + fadeIn(),
            exit = scaleOut() + fadeOut(),
        ) {
            // Keep showing the last action while it animates out.
            val last = remember { arrayOfNulls<GlassAction>(1) }
            if (action != null) last[0] = action
            val shown = last[0]
            if (shown != null) {
                if (liquid && (LiquidGlass.parts and 4) != 0) {
                    LiquidRoundButton(shown, backdrop!!, Brand.Rec, GlassNavBarHeight)
                } else {
                    GlassIconButton(
                        icon = shown.icon,
                        contentDescription = shown.label,
                        onClick = shown.onClick,
                        size = GlassNavBarHeight,
                        haze = haze,
                        tint = Brand.Rec.copy(alpha = 0.88f),
                        iconTint = Color.White,
                    )
                }
            }
        }
    }
}

@Composable
private fun LiquidTabBar(
    tabs: List<GlassTab>,
    selected: Int,
    onSelect: (Int) -> Unit,
    backdrop: LiquidBackdrop,
    modifier: Modifier,
) {
    val dark = glassColors().isDark
    val surface = MaterialTheme.colorScheme.background
    // The bar's tint over what shows through it, and the lens's flat colour at rest.
    val barTint = if (dark) Color(0xFF1A1A22).copy(alpha = 0.6f) else Color.White.copy(alpha = 0.6f)
    val lensTint = if (dark) Color(0xFF3A3A45).copy(alpha = 0.92f) else Color(0xFFE4E3EA).copy(alpha = 0.92f)
    val lightStrength = if (dark) 0.16f else 0.3f
    val neutral = MaterialTheme.colorScheme.onSurface
    val chosen = Brand.Rec

    BoxWithConstraints(modifier) {
        val density = LocalDensity.current
        val width = constraints.maxWidth.toFloat()
        val inset = with(density) { 5.dp.toPx() }
        val lightMin = with(density) { 36.dp.toPx() }
        val lightMax = with(density) { 180.dp.toPx() }
        val slot = width / tabs.size
        val select by rememberUpdatedState(onSelect)

        val lensX = remember { Animatable(slot * (selected + 0.5f)) }
        val press = remember { Animatable(0f) }
        val light = remember { Animatable(0f) }
        var pressed by remember { mutableStateOf(false) }
        var dragX by remember { mutableStateOf<Float?>(null) }
        var touch by remember { mutableStateOf(Offset.Zero) }

        val goal by rememberUpdatedState(
            dragX?.coerceIn(slot / 2f, width - slot / 2f) ?: (slot * (selected + 0.5f)),
        )
        LaunchedEffect(lensX) {
            snapshotFlow { goal to (dragX != null) }.collectLatest { (to, dragging) ->
                lensX.animateTo(to, if (dragging) DragSpring else SlideSpring)
            }
        }
        // The lens stays clear until it is within 6 % of a tab's width of where it is going.
        val traveling by remember(slot) { derivedStateOf { abs(lensX.value - goal) > slot * 0.06f } }
        val open = pressed || traveling
        LaunchedEffect(open) { press.animateTo(if (open) 1f else 0f, PressSpring) }
        LaunchedEffect(pressed) {
            if (pressed) light.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = 300f))
            else light.animateTo(0f, tween(420))
        }

        fun DrawScope.lensRect(): Pair<Offset, Size> {
            val p = press.value.coerceIn(-0.12f, 1.15f)
            val restW = slot - 2 * inset
            val restH = size.height - 2 * inset
            return Offset(lensX.value, size.height / 2f) to
                Size(restW / 2f * (1f + TRAVEL_W * p), restH / 2f * (1f + TRAVEL_H * p))
        }

        val capsule = remember { LiquidBackdrop() }
        val lensView = remember { LiquidBackdrop() }

        // The bar: what is behind it, bent and tinted. It is also what the lens looks through.
        Box(
            Modifier
                .matchParentSize()
                .liquidSource(capsule, name = "bar source")
                .liquidGlass(backdrop, name = "bar") {
                    if ((LiquidGlass.parts and 1) == 0) return@liquidGlass null
                    LiquidSpec(
                        center = size.center,
                        halfSize = size / 2f,
                        cornerRadius = size.height / 2f,
                        unit = size.height / 120f,
                        bevel = 120f * 0.42f,
                        tint = barTint,
                        surface = surface,
                    )
                },
        )
        TabIcons(tabs, selected, neutral, Modifier.matchParentSize())

        // What the lens sees (not drawn itself): the bar, with the tabs in the selected colour,
        // so a tab takes that colour as the lens passes over it.
        Box(Modifier.matchParentSize().liquidSource(lensView, draw = false, name = "lens source")) {
            Box(Modifier.matchParentSize().drawBehind { capsule.layer?.let { drawLayer(it) } })
            TabIcons(tabs, selected, chosen, Modifier.matchParentSize(), dimOthers = false)
        }

        // The lens.
        Box(
            Modifier
                .matchParentSize()
                .liquidGlass(lensView, name = "lens") {
                    if ((LiquidGlass.parts and 2) == 0) return@liquidGlass null
                    val pc = press.value.coerceIn(0f, 1f)
                    val frost = 1f - pc
                    val (center, half) = lensRect()
                    val unit = (size.height - 2 * inset) / LENS_UNITS
                    LiquidSpec(
                        center = center,
                        halfSize = half,
                        cornerRadius = half.height,
                        unit = unit,
                        bevel = lerp(LENS_UNITS * 0.42f, 62f * OPTICS, pc),
                        refract = lerp(6f, 37f, pc) * OPTICS * lerp(0.06f, 1f, pc),
                        magnify = 0.12f * pc,
                        dispersion = 0.12f * pc,
                        blurCenter = lerp(0.35f, 4f, frost),
                        blurEdge = lerp(2.2f, 4f, frost),
                        tint = lensTint.copy(alpha = lensTint.alpha * frost),
                        surface = surface,
                        strength = pc,
                        shadow = 0.12f * lerp(0.55f, 1f, pc),
                        shadowSoftness = 34f * OPTICS * lerp(0.6f, 1f, pc),
                        shadowOffset = 22f * OPTICS * lerp(0.5f, 1f, pc),
                        lightAt = touch - center,
                        lightRadius = (max(half.width, half.height) * 2f * 0.9f).coerceIn(lightMin, lightMax),
                        light = lightStrength * light.value,
                    )
                },
        )

        // On the frosted lens the selected tab is drawn crisp, fading out as the lens clears.
        TabIcons(
            tabs,
            selected,
            chosen,
            Modifier
                .matchParentSize()
                .graphicsLayer { alpha = 1f - press.value.coerceIn(0f, 1f) }
                .drawWithContent {
                    val (center, half) = lensRect()
                    val path = Path().apply {
                        addRoundRect(RoundRect(Rect(center - Offset(half.width, half.height), half * 2f), CornerRadius(half.height)))
                    }
                    clipPath(path) { this@drawWithContent.drawContent() }
                },
        )

        // Touch: tap a tab, or press and drag the lens along the bar.
        Row(
            Modifier
                .matchParentSize()
                .pointerInput(tabs.size) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val slotNow = size.width.toFloat() / tabs.size
                        fun tabAt(x: Float) = (x / slotNow).toInt().coerceIn(0, tabs.lastIndex)
                        touch = down.position
                        pressed = true
                        var dragging = false
                        var x = down.position.x
                        var up = false
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                up = true
                                break
                            }
                            if (change.isConsumed) break
                            x = change.position.x
                            touch = change.position
                            if (!dragging && abs(x - down.position.x) > viewConfiguration.touchSlop) dragging = true
                            if (dragging) {
                                dragX = x
                                change.consume()
                            }
                        }
                        pressed = false
                        dragX = null
                        if (up) select(tabAt(if (dragging) x else down.position.x))
                    }
                },
        ) {
            tabs.forEachIndexed { index, tab ->
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .semantics {
                            role = Role.Tab
                            this.selected = index == selected
                            contentDescription = tab.label
                            onClick {
                                select(index)
                                true
                            }
                        },
                )
            }
        }
    }
}

/** The row of tab icons and labels in one colour, the unselected ones dimmed unless [dimOthers] is false. */
@Composable
private fun TabIcons(
    tabs: List<GlassTab>,
    selected: Int,
    color: Color,
    modifier: Modifier,
    dimOthers: Boolean = true,
) {
    Row(modifier.clearAndSetSemantics {}) {
        tabs.forEachIndexed { index, tab ->
            val isSelected = index == selected
            val strong = isSelected || !dimOthers
            Column(
                Modifier.weight(1f).fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                TabGlyph(tab, isSelected, color.copy(alpha = if (strong) 1f else 0.72f))
                Spacer(Modifier.height(3.dp))
                Text(
                    tab.label,
                    fontSize = 11.sp,
                    style = MaterialTheme.typography.labelSmall,
                    color = color.copy(alpha = if (strong) 1f else 0.68f),
                )
            }
        }
    }
}

@Composable
private fun TabGlyph(tab: GlassTab, selected: Boolean, tint: Color) {
    Box {
        Icon(
            if (selected) tab.selectedIcon else tab.icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(24.dp),
        )
        if (tab.showDot) {
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 3.dp, y = 2.dp)
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(Brand.Rec),
            )
        }
    }
}

/**
 * A round button of tinted liquid glass: it grows a little under the finger, lights up where it is
 * pressed and lets a glow in that spreads as it fades.
 */
@Composable
private fun LiquidRoundButton(action: GlassAction, backdrop: LiquidBackdrop, color: Color, diameter: Dp) {
    val surface = MaterialTheme.colorScheme.background
    val lightStrength = if (glassColors().isDark) 0.16f else 0.3f
    val press = remember { Animatable(0f) }
    val glow = remember { Animatable(0f) }
    val spread = remember { Animatable(0f) }
    var touch by remember { mutableStateOf(Offset.Unspecified) }
    val scope = rememberCoroutineScope()
    val click by rememberUpdatedState(action.onClick)
    Box(
        Modifier
            .size(diameter)
            .graphicsLayer {
                val s = 1f + 0.06f * press.value
                scaleX = s
                scaleY = s
            }
            .liquidGlass(backdrop, name = "button") {
                val pc = press.value.coerceIn(0f, 1f)
                val at = if (touch.isSpecified) touch - size.center else Offset.Zero
                LiquidSpec(
                    center = size.center,
                    halfSize = size / 2f,
                    cornerRadius = size.minDimension / 2f,
                    unit = size.height / 120f,
                    bevel = lerp(120f * 0.42f, 62f, pc),
                    clear = false,
                    tint = color,
                    edgeClear = 0.2f,
                    surface = surface,
                    shadow = 0.12f * lerp(0.55f, 1f, pc),
                    shadowSoftness = 34f * lerp(0.6f, 1f, pc),
                    shadowOffset = 22f * lerp(0.5f, 1f, pc),
                    glowAt = at,
                    glowRadius = size.height * (1.65f + 3f * spread.value),
                    glow = 3.55f * glow.value,
                    lightAt = at,
                    lightRadius = size.maxDimension * 0.9f,
                    light = lightStrength * pc,
                )
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = { at ->
                        touch = at
                        scope.launch { press.animateTo(1f, PressSpring) }
                        // A flash: the light comes up, holds a moment, then spreads as it fades.
                        scope.launch {
                            spread.snapTo(0f)
                            glow.animateTo(1f, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 900f))
                            delay(200)
                            launch { spread.animateTo(1f, tween(700)) }
                            glow.animateTo(0f, tween(700))
                        }
                        tryAwaitRelease()
                        scope.launch { press.animateTo(0f, PressSpring) }
                    },
                    onTap = { click() },
                )
            }
            .semantics {
                role = Role.Button
                contentDescription = action.label
                onClick {
                    click()
                    true
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(action.icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(diameter * 0.48f))
    }
}

/** The blurred bar for Android 12 and older: a pill that slides and stretches between tabs. */
@Composable
private fun BlurTabBar(
    tabs: List<GlassTab>,
    selected: Int,
    onSelect: (Int) -> Unit,
    haze: HazeState?,
    modifier: Modifier,
) {
    BoxWithConstraints(modifier.glassBlur(haze, CircleShape)) {
        val density = LocalDensity.current
        val inset = with(density) { 5.dp.toPx() }
        val slot = constraints.maxWidth.toFloat() / tabs.size
        val targetLeft = slot * selected + inset
        val targetRight = slot * (selected + 1) - inset
        val left = remember { Animatable(targetLeft) }
        val right = remember { Animatable(targetRight) }

        LaunchedEffect(selected, slot) {
            val movingRight = targetLeft > left.value
            val lead = spring<Float>(dampingRatio = 0.72f, stiffness = 700f)
            val trail = spring<Float>(dampingRatio = 0.86f, stiffness = Spring.StiffnessLow)
            launch { left.animateTo(targetLeft, if (movingRight) trail else lead) }
            launch { right.animateTo(targetRight, if (movingRight) lead else trail) }
        }

        val restWidth = (slot - 2 * inset).coerceAtLeast(1f)
        val width = (right.value - left.value).coerceAtLeast(restWidth * 0.6f)
        val stretch = ((width / restWidth) - 1f).coerceIn(0f, 1f)
        Box(
            Modifier
                .offset { IntOffset(left.value.roundToInt(), 0) }
                .width(with(density) { width.toDp() })
                .fillMaxHeight()
                .padding(vertical = 5.dp)
                .graphicsLayer { scaleY = 1f - 0.14f * stretch }
                .clip(CircleShape)
                .background(glassColors().lens)
                .glassEdge(CircleShape),
        )

        Row(Modifier.fillMaxSize()) {
            tabs.forEachIndexed { index, tab ->
                TabItem(
                    tab = tab,
                    selected = index == selected,
                    onClick = { onSelect(index) },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        }
    }
}

@Composable
private fun TabItem(tab: GlassTab, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.86f else 1f, spring(dampingRatio = 0.5f), label = "tab")
    val color = MaterialTheme.colorScheme.onSurface
    Box(
        modifier
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .semantics {
                role = Role.Tab
                this.selected = selected
                contentDescription = tab.label
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        ) {
            TabGlyph(tab, selected, color.copy(alpha = if (selected) 1f else 0.72f))
            Spacer(Modifier.height(3.dp))
            Text(
                tab.label,
                fontSize = 11.sp,
                style = MaterialTheme.typography.labelSmall,
                color = color.copy(alpha = if (selected) 1f else 0.68f),
            )
        }
    }
}
