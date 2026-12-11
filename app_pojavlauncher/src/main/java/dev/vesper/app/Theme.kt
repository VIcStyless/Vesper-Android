package dev.vesper.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Vesper's "Midnight" palette, the same as the desktop app. */
object VesperColors {
    val bg = Color(0xFF0D0E14)
    val surface = Color(0xFF151722)
    val surfaceHigh = Color(0xFF1E2130)
    val border = Color(0x14FFFFFF)
    val text = Color(0xFFECEEF7)
    val muted = Color(0xFFA3A8BF)
    val faint = Color(0xFF6B7089)
    val primary = Color(0xFF7C5CFF)
    val secondary = Color(0xFF3D8BFF)
    val accent = Color(0xFFFFD27A)
    val success = Color(0xFF3ECF8E)
    val danger = Color(0xFFFF5D6C)
    val play = Brush.linearGradient(listOf(primary, secondary))
    val hero = Brush.linearGradient(listOf(Color(0xFF241A4F), Color(0xFF151722)))
}

private val scheme = darkColorScheme(
    primary = VesperColors.primary,
    onPrimary = Color.White,
    secondary = VesperColors.secondary,
    tertiary = VesperColors.accent,
    background = VesperColors.bg,
    onBackground = VesperColors.text,
    surface = VesperColors.surface,
    onSurface = VesperColors.text,
    surfaceVariant = VesperColors.surfaceHigh,
    onSurfaceVariant = VesperColors.muted,
    surfaceContainer = VesperColors.surface,
    surfaceContainerHigh = VesperColors.surfaceHigh,
    surfaceContainerHighest = VesperColors.surfaceHigh,
    error = VesperColors.danger,
    outline = Color(0x33FFFFFF),
    outlineVariant = VesperColors.border,
)

private val type = Typography().let { t ->
    t.copy(
        headlineMedium = t.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
    )
}

@Composable
fun VesperTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = scheme, typography = type, content = content)
