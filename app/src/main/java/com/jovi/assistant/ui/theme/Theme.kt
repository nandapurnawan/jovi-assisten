package com.jovi.assistant.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

object JoviColors {
    val PitchBlack = Color(0xFF000000)
    val ObsidianBase = Color(0xFF050508)
    val ObsidianElevated = Color(0xFF0C0E16)
    val GlassFill = Color(0x17FFFFFF)
    val GlassFillStrong = Color(0x24FFFFFF)
    val GlassDarkBackdrop = Color(0xCC0A0D18)
    val GlassBorderSubtle = Color(0x26FFFFFF)
    val ElectricBlue = Color(0xFF3B82F6)
    val NeonViolet = Color(0xFF8B5CF6)
    val CyanAura = Color(0xFF06B6D4)
    val OriginMagenta = Color(0xFFEC4899)
    val DeepIndigoGlow = Color(0xFF1E1B4B)
    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFF94A3B8)
    val TextMuted = Color(0xFF64748B)
    val SuccessEmerald = Color(0xFF10B981)
    val WarningAmber = Color(0xFFF59E0B)
    val ErrorRose = Color(0xFFF43F5E)
    val GlowBorderBrush = Brush.linearGradient(listOf(ElectricBlue.copy(.7f), Color.White.copy(.24f), NeonViolet.copy(.7f)))
    val AmbientOrbBrush = Brush.linearGradient(listOf(CyanAura, ElectricBlue, NeonViolet, OriginMagenta))
}

@Immutable
data class JoviExtendedColors(
    val pitchBlack: Color = JoviColors.PitchBlack,
    val obsidianBase: Color = JoviColors.ObsidianBase,
    val glassFill: Color = JoviColors.GlassFill,
    val glassDarkBackdrop: Color = JoviColors.GlassDarkBackdrop,
    val electricBlue: Color = JoviColors.ElectricBlue,
    val neonViolet: Color = JoviColors.NeonViolet,
    val cyanAura: Color = JoviColors.CyanAura,
    val originMagenta: Color = JoviColors.OriginMagenta,
    val success: Color = JoviColors.SuccessEmerald,
    val warning: Color = JoviColors.WarningAmber,
    val textMuted: Color = JoviColors.TextMuted
)
val LocalJoviColors = staticCompositionLocalOf { JoviExtendedColors() }

private val JoviDarkColorScheme = darkColorScheme(
    primary = JoviColors.ElectricBlue, onPrimary = Color.White,
    primaryContainer = JoviColors.DeepIndigoGlow, onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = JoviColors.NeonViolet, onSecondary = Color.White,
    secondaryContainer = Color(0xFF2E1065), onSecondaryContainer = Color(0xFFEDE9FE),
    tertiary = JoviColors.CyanAura, onTertiary = JoviColors.PitchBlack,
    background = JoviColors.ObsidianBase, onBackground = JoviColors.TextPrimary,
    surface = JoviColors.ObsidianElevated, onSurface = JoviColors.TextPrimary,
    surfaceVariant = Color(0xFF141824), onSurfaceVariant = JoviColors.TextSecondary,
    outline = JoviColors.GlassBorderSubtle, error = JoviColors.ErrorRose, onError = Color.White
)
private val JoviTypography = Typography(
    displaySmall = TextStyle(FontFamily.SansSerif, FontWeight.Bold, 30.sp, lineHeight = 36.sp, letterSpacing = (-.8).sp, color = JoviColors.TextPrimary),
    headlineMedium = TextStyle(FontFamily.SansSerif, FontWeight.SemiBold, 22.sp, lineHeight = 28.sp, color = JoviColors.TextPrimary),
    titleMedium = TextStyle(FontFamily.SansSerif, FontWeight.SemiBold, 16.sp, lineHeight = 22.sp, color = JoviColors.TextPrimary),
    bodyLarge = TextStyle(FontFamily.SansSerif, FontWeight.Normal, 15.sp, lineHeight = 22.sp, color = JoviColors.TextPrimary),
    bodyMedium = TextStyle(FontFamily.SansSerif, FontWeight.Normal, 13.sp, lineHeight = 19.sp, color = JoviColors.TextSecondary),
    labelMedium = TextStyle(FontFamily.SansSerif, FontWeight.Medium, 12.sp, lineHeight = 16.sp, color = JoviColors.TextSecondary),
    labelSmall = TextStyle(FontFamily.SansSerif, FontWeight.SemiBold, 10.sp, lineHeight = 14.sp, color = JoviColors.TextMuted)
)
private val JoviShapes = Shapes(
    small = RoundedCornerShape(14.dp), medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp), extraLarge = RoundedCornerShape(34.dp)
)

@Composable
fun JoviTheme(isTranslucentOverlay: Boolean = false, content: @Composable () -> Unit) {
    val view = LocalView.current
    if (!view.isInEditMode) SideEffect {
        (view.context as? Activity)?.window?.let { window ->
            WindowCompat.setDecorFitsSystemWindows(window, false)
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = false
                isAppearanceLightNavigationBars = false
            }
        }
    }
    CompositionLocalProvider(LocalJoviColors provides JoviExtendedColors()) {
        MaterialTheme(
            colorScheme = if (isTranslucentOverlay) JoviDarkColorScheme.copy(background = Color.Transparent) else JoviDarkColorScheme,
            typography = JoviTypography,
            shapes = JoviShapes,
            content = content
        )
    }
}
