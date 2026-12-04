package com.tlrecord.app.ui.glass

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tlrecord.app.ui.theme.Brand
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

data class GlassTab(
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
    val showDot: Boolean = false,
)

data class GlassAction(val icon: ImageVector, val label: String, val onClick: () -> Unit)

val GlassNavBarHeight = 64.dp

/**
 * Floating liquid-glass tab bar. The selection lens glides between tabs and stretches while it
 * moves: its leading edge springs ahead and its trailing edge catches up, like a drop of liquid.
 * An optional round glass button sits beside it for the current screen's main action.
 */
@Composable
fun GlassNavBar(
    tabs: List<GlassTab>,
    selected: Int,
    onSelect: (Int) -> Unit,
    haze: HazeState?,
    action: GlassAction?,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, bottom = 10.dp)
            .fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BoxWithConstraints(
            Modifier
                .weight(1f)
                .height(GlassNavBarHeight)
                .glassBlur(haze, CircleShape),
        ) {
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
            Box {
                Icon(
                    if (selected) tab.selectedIcon else tab.icon,
                    contentDescription = null,
                    tint = color.copy(alpha = if (selected) 1f else 0.72f),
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
