package com.tlrecord.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tlrecord.app.R
import com.tlrecord.app.data.ThemeMode

object Brand {
    val Rec = Color(0xFFFF4757)
    val RecDeep = Color(0xFFE8283C)
    val Violet = Color(0xFF7B61FF)
    val VioletSoft = Color(0xFFA493FF)
    val Mint = Color(0xFF2DD4A3)
    val Ink = Color(0xFF0C0C11)
    val Paper = Color(0xFFF7F6FA)
    val signal = Brush.linearGradient(listOf(Rec, Violet))
}

private val DarkColors = darkColorScheme(
    primary = Brand.Rec,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF3A1219),
    onPrimaryContainer = Color(0xFFFFB3BA),
    secondary = Brand.VioletSoft,
    onSecondary = Color(0xFF1A0F4D),
    secondaryContainer = Color(0xFF2A2350),
    onSecondaryContainer = Color(0xFFDDD6FF),
    tertiary = Brand.Mint,
    onTertiary = Color(0xFF00281C),
    tertiaryContainer = Color(0xFF0F3A2F),
    onTertiaryContainer = Color(0xFFA7F3DA),
    background = Brand.Ink,
    onBackground = Color(0xFFF3F2F8),
    surface = Brand.Ink,
    onSurface = Color(0xFFF3F2F8),
    surfaceVariant = Color(0xFF1E1E28),
    onSurfaceVariant = Color(0xFFA3A1B3),
    surfaceContainerLowest = Color(0xFF08080C),
    surfaceContainerLow = Color(0xFF121218),
    surfaceContainer = Color(0xFF17171F),
    surfaceContainerHigh = Color(0xFF1E1E28),
    surfaceContainerHighest = Color(0xFF272733),
    outline = Color(0xFF3A3947),
    outlineVariant = Color(0xFF262532),
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF3A0000),
    inverseSurface = Color(0xFFF3F2F8),
    inverseOnSurface = Brand.Ink,
    scrim = Color.Black,
)

private val LightColors = lightColorScheme(
    primary = Brand.RecDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE1E4),
    onPrimaryContainer = Color(0xFF5C0A14),
    secondary = Color(0xFF5B43E0),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE7E2FF),
    onSecondaryContainer = Color(0xFF1E1060),
    tertiary = Color(0xFF0E9F76),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD3F7EA),
    onTertiaryContainer = Color(0xFF00382A),
    background = Brand.Paper,
    onBackground = Color(0xFF14131B),
    surface = Brand.Paper,
    onSurface = Color(0xFF14131B),
    surfaceVariant = Color(0xFFE6E5ED),
    onSurfaceVariant = Color(0xFF5D5B6E),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFF0EFF5),
    surfaceContainerHigh = Color(0xFFE9E8F0),
    surfaceContainerHighest = Color(0xFFE2E1EA),
    outline = Color(0xFFC9C7D6),
    outlineVariant = Color(0xFFE3E2EA),
    error = Color(0xFFD32F45),
    inverseSurface = Color(0xFF1E1E28),
    inverseOnSurface = Color(0xFFF3F2F8),
    scrim = Color.Black,
)

private val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)

/** Inter Display has tighter spacing tuned for large sizes. */
private val InterDisplay = FontFamily(
    Font(R.font.inter_display_bold, FontWeight.Bold),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
)

private val base = Typography()

private fun TextStyle.inter(weight: FontWeight? = null, tracking: Float? = null) = copy(
    fontFamily = Inter,
    fontWeight = weight ?: fontWeight,
    letterSpacing = tracking?.sp ?: letterSpacing,
)

private fun TextStyle.display(tracking: Float) = copy(
    fontFamily = InterDisplay,
    fontWeight = FontWeight.Bold,
    letterSpacing = tracking.sp,
)

private val AppTypography = Typography(
    displayLarge = base.displayLarge.display(-1.2f),
    displayMedium = base.displayMedium.display(-1f),
    displaySmall = base.displaySmall.display(-0.8f),
    headlineLarge = base.headlineLarge.display(-0.8f),
    headlineMedium = base.headlineMedium.display(-0.6f),
    headlineSmall = base.headlineSmall.display(-0.5f),
    titleLarge = base.titleLarge.inter(FontWeight.SemiBold, -0.3f),
    titleMedium = base.titleMedium.inter(FontWeight.SemiBold, -0.1f),
    titleSmall = base.titleSmall.inter(FontWeight.SemiBold, 0f),
    bodyLarge = base.bodyLarge.inter(tracking = 0f),
    bodyMedium = base.bodyMedium.inter(tracking = 0f),
    bodySmall = base.bodySmall.inter(tracking = 0.1f),
    labelLarge = base.labelLarge.inter(FontWeight.SemiBold, 0f),
    labelMedium = base.labelMedium.inter(FontWeight.Medium, 0.1f),
    labelSmall = base.labelSmall.inter(FontWeight.Medium, 0.3f),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

/** Colors Material doesn't have a slot for. */
@Immutable
data class ExtraColors(
    val live: Color,
    val onLive: Color,
    val success: Color,
    val scrim: Brush,
    val isDark: Boolean,
)

val LocalExtraColors = staticCompositionLocalOf {
    ExtraColors(Brand.Rec, Color.White, Brand.Mint, Brush.verticalGradient(listOf(Color.Transparent, Color.Black)), true)
}

/** Small all-caps label used on badges. */
val BadgeText = TextStyle(fontFamily = Inter, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.7.sp)

@Composable
fun TLRecordTheme(mode: ThemeMode = ThemeMode.SYSTEM, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val extra = ExtraColors(
        live = Brand.Rec,
        onLive = Color.White,
        success = if (dark) Brand.Mint else Color(0xFF0E9F76),
        scrim = Brush.verticalGradient(0f to Color.Transparent, 0.45f to Color.Black.copy(alpha = 0.05f), 1f to Color.Black.copy(alpha = 0.82f)),
        isDark = dark,
    )
    CompositionLocalProvider(LocalExtraColors provides extra) {
        MaterialTheme(
            colorScheme = if (dark) DarkColors else LightColors,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}
