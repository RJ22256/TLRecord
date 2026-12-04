package com.tlrecord.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.tlrecord.app.ui.glass.glassCard
import com.tlrecord.app.ui.theme.BadgeText
import com.tlrecord.app.ui.theme.Brand
import kotlin.math.abs

private val avatarPalette = listOf(
    listOf(Color(0xFFFF6B81), Color(0xFFFF4757)),
    listOf(Color(0xFF9C88FF), Color(0xFF7B61FF)),
    listOf(Color(0xFF48DBB4), Color(0xFF1FAF8A)),
    listOf(Color(0xFFFFB86B), Color(0xFFFF8A3D)),
    listOf(Color(0xFF6BB8FF), Color(0xFF3D8BFF)),
    listOf(Color(0xFFF78FB3), Color(0xFFE84393)),
)

fun gradientFor(seed: String): Brush {
    val colors = avatarPalette[abs(seed.hashCode()) % avatarPalette.size]
    return Brush.linearGradient(colors, start = Offset.Zero, end = Offset.Infinite)
}

fun initialsOf(name: String): String {
    val words = name.removePrefix("@").split(' ', '.', '_').filter { it.isNotBlank() }
    return when {
        words.size >= 2 -> "${words[0].first()}${words[1].first()}"
        words.size == 1 -> words[0].take(2)
        else -> "?"
    }.uppercase()
}

/** Round profile picture with a coloured fallback, and an animated ring while LIVE. */
@Composable
fun Avatar(
    url: String?,
    name: String,
    size: Dp,
    modifier: Modifier = Modifier,
    live: Boolean = false,
) {
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        val inner = if (live) size - maxOf(size * 0.16f, 6.dp) else size
        val ringWidth = maxOf(size * 0.055f, 2.dp)
        val ringInset = size * 0.03f
        if (live) {
            val spin by rememberInfiniteTransition(label = "ring").animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing)),
                label = "spin",
            )
            Canvas(Modifier.fillMaxSize().rotate(spin)) {
                drawCircle(
                    brush = Brush.sweepGradient(listOf(Brand.Rec, Brand.Violet, Brand.Rec)),
                    style = Stroke(width = ringWidth.toPx(), cap = StrokeCap.Round),
                    radius = this.size.minDimension / 2 - ringInset.toPx(),
                )
            }
        }
        Box(
            Modifier
                .size(inner)
                .clip(CircleShape)
                .background(gradientFor(name)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                initialsOf(name),
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = (inner.value * 0.36f).sp,
            )
            if (!url.isNullOrBlank()) {
                AsyncImage(
                    model = url,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@Composable
fun PulsingDot(color: Color, size: Dp = 7.dp) {
    val alpha by rememberInfiniteTransition(label = "pulse").animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse),
        label = "alpha",
    )
    Box(
        Modifier
            .size(size)
            .alpha(alpha)
            .clip(CircleShape)
            .background(color),
    )
}

/** Red pill: "LIVE" or "REC 12:03". */
@Composable
fun LiveBadge(text: String = "LIVE", modifier: Modifier = Modifier) {
    Row(
        modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Brand.Rec)
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        PulsingDot(Color.White, 6.dp)
        Text(text, style = BadgeText, color = Color.White)
    }
}

/** Translucent pill for use on top of images. */
@Composable
fun GlassChip(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    val shape = RoundedCornerShape(7.dp)
    Row(
        modifier
            .clip(shape)
            .background(Color.Black.copy(alpha = 0.42f))
            .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.16f), Color.Transparent)))
            .border(0.75.dp, Color.White.copy(alpha = 0.22f), shape)
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (icon != null) Icon(icon, null, tint = Color.White, modifier = Modifier.size(12.dp))
        Text(text, style = BadgeText, color = Color.White)
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    count: Int? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    inset: Dp = 20.dp,
) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(start = inset, end = 8.dp, top = 20.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (count != null) {
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            ) {
                Text(count.toString(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.weight(1f))
        if (actionLabel != null && onAction != null) {
            TextButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(88.dp)
                .glassCard(CircleShape, strong = true)
                .background(
                    Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f),
                        ),
                    ),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(38.dp))
        }
        Spacer(Modifier.height(20.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(20.dp))
            Button(onClick = onAction) { Text(actionLabel) }
        }
    }
}

/** The TLRecord mark: open ring, record dot and orbiting signal. */
@Composable
fun BrandMark(size: Dp, modifier: Modifier = Modifier, ringColor: Color = MaterialTheme.colorScheme.onSurface) {
    Canvas(modifier.size(size)) {
        val s = this.size.minDimension
        val stroke = s * 0.11f
        val radius = s * 0.40f
        val c = center
        drawArc(
            color = ringColor,
            startAngle = -30f,
            sweepAngle = 310f,
            useCenter = false,
            topLeft = Offset(c.x - radius, c.y - radius),
            size = androidx.compose.ui.geometry.Size(radius * 2, radius * 2),
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
        drawCircle(Brand.Rec, radius = s * 0.18f, center = c)
        val angle = Math.toRadians(-55.0)
        drawCircle(
            Brand.Violet,
            radius = s * 0.065f,
            center = Offset(c.x + radius * kotlin.math.cos(angle).toFloat(), c.y + radius * kotlin.math.sin(angle).toFloat()),
        )
    }
}

/** A tinted icon in a soft rounded square, used to lead settings rows and cards. */
@Composable
fun IconTile(icon: ImageVector, tint: Color, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    Surface(
        modifier = modifier.size(size),
        shape = RoundedCornerShape(12.dp),
        color = tint.copy(alpha = 0.14f),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(size * 0.55f))
        }
    }
}

@Composable
fun OneLine(text: String, modifier: Modifier = Modifier, color: Color = Color.Unspecified, style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.bodyMedium) {
    Text(text, modifier = modifier, color = color, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
}
