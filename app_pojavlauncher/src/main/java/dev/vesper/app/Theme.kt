package dev.vesper.app

import android.content.Context
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Colors of one experience. */
data class Palette(
    val light: Boolean,
    val bg: Color, val surface: Color, val surfaceHigh: Color, val border: Color,
    val text: Color, val muted: Color, val faint: Color,
    val primary: Color, val secondary: Color, val accent: Color, val success: Color, val danger: Color,
    val heroFrom: Color, val heroTo: Color, val onPrimary: Color = Color.White,
)

/** How an experience lets you move around the app. */
enum class NavStyle { BOTTOM_BAR, RAIL, TOP_TABS, HOTBAR }

/**
 * Vesper's experiences on Android. Like on desktop, each one is its own application frame
 * (navigation, home composition, shapes, type) over the same instances, mods and settings.
 */
enum class Experience(val label: String, val tagline: String, val nav: NavStyle, val palette: Palette, val corner: Int, val font: FontFamily) {
    NEXUS(
        "Nexus", "A gaming library: big covers on shelves and a hero for your last game.", NavStyle.BOTTOM_BAR,
        Palette(false, Color(0xFF07080D), Color(0xFF121522), Color(0xFF1A1E30), Color(0x14FFFFFF), Color(0xFFECEEF7), Color(0xFFA3A8BF), Color(0xFF6B7089),
            Color(0xFF6D7DFF), Color(0xFF38BDF8), Color(0xFFFBBF24), Color(0xFF3ECF8E), Color(0xFFFF5D6C), Color(0xFF26215C), Color(0xFF0D0F17)),
        20, FontFamily.SansSerif,
    ),
    COMMAND(
        "Command", "A control center: side rail, live device panels and dense tables.", NavStyle.RAIL,
        Palette(false, Color(0xFF0A0D10), Color(0xFF11161B), Color(0xFF18202A), Color(0x1F78C8FF), Color(0xFFD7E6F0), Color(0xFF8EA4B4), Color(0xFF5A6F7E),
            Color(0xFF2DD4BF), Color(0xFF38BDF8), Color(0xFFF59E0B), Color(0xFF34D399), Color(0xFFF87171), Color(0xFF0F2A2A), Color(0xFF0A0D10), Color(0xFF04110F)),
        6, FontFamily.Monospace,
    ),
    ATELIER(
        "Atelier", "Editorial and calm: tabs on top, serif type, lots of space.", NavStyle.TOP_TABS,
        Palette(true, Color(0xFFF6F3EE), Color(0xFFFFFDF9), Color(0xFFF0EBE3), Color(0x17281E14), Color(0xFF1F1B16), Color(0xFF6B6258), Color(0xFFA1978B),
            Color(0xFF1F1B16), Color(0xFF8A5A2B), Color(0xFFB4532A), Color(0xFF2F7D55), Color(0xFFB4342A), Color(0xFFEDE6DA), Color(0xFFF6F3EE), Color(0xFFF6F3EE)),
        4, FontFamily.Serif,
    ),
    VOXEL(
        "Voxel", "Minecraft-inspired: a hotbar, inventory slots and block surfaces.", NavStyle.HOTBAR,
        Palette(false, Color(0xFF1B1A17), Color(0xFF2C2A25), Color(0xFF38352F), Color(0xFF0E0D0B), Color(0xFFF2EFE6), Color(0xFFC2BCAC), Color(0xFF8C8576),
            Color(0xFF5FA73A), Color(0xFF4AA3D8), Color(0xFFF2C94C), Color(0xFF5FA73A), Color(0xFFD9483B), Color(0xFF2E3A22), Color(0xFF1B1A17), Color(0xFF0D1A07)),
        0, FontFamily.Monospace,
    );

    companion object {
        private const val PREFS = "vesper_ui"
        private const val KEY = "experience"

        /** The experience in use; reading it inside composition recomposes on change. */
        var current by mutableStateOf(NEXUS)
            private set

        fun load(ctx: Context) {
            val saved = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
            current = entries.firstOrNull { it.name == saved } ?: NEXUS
        }

        fun select(ctx: Context, e: Experience) {
            current = e
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, e.name).apply()
        }
    }
}

/** The active experience's colors, for code that predates experiences. */
object VesperColors {
    private val p get() = Experience.current.palette
    val bg get() = p.bg
    val surface get() = p.surface
    val surfaceHigh get() = p.surfaceHigh
    val border get() = p.border
    val text get() = p.text
    val muted get() = p.muted
    val faint get() = p.faint
    val primary get() = p.primary
    val secondary get() = p.secondary
    val accent get() = p.accent
    val success get() = p.success
    val danger get() = p.danger
    val play get() = if (Experience.current == Experience.VOXEL) Brush.verticalGradient(listOf(p.primary, p.primary.copy(alpha = 0.85f))) else Brush.linearGradient(listOf(p.primary, p.secondary))
    val hero get() = Brush.linearGradient(listOf(p.heroFrom, p.heroTo))
}

/** Card/button shape of the active experience (cut corners for Command, square for Voxel). */
fun experienceShape(e: Experience = Experience.current) = when (e) {
    Experience.COMMAND -> CutCornerShape(topEnd = 10.dp)
    else -> RoundedCornerShape(e.corner.dp)
}

@Composable
fun VesperTheme(content: @Composable () -> Unit) {
    val e = Experience.current
    val p = e.palette
    val scheme = if (p.light) lightColorScheme(
        primary = p.primary, onPrimary = p.onPrimary, secondary = p.secondary, tertiary = p.accent, background = p.bg, onBackground = p.text,
        surface = p.surface, onSurface = p.text, surfaceVariant = p.surfaceHigh, onSurfaceVariant = p.muted, surfaceContainer = p.surface,
        surfaceContainerHigh = p.surfaceHigh, surfaceContainerHighest = p.surfaceHigh, error = p.danger, outline = p.faint, outlineVariant = p.border,
    ) else darkColorScheme(
        primary = p.primary, onPrimary = p.onPrimary, secondary = p.secondary, tertiary = p.accent, background = p.bg, onBackground = p.text,
        surface = p.surface, onSurface = p.text, surfaceVariant = p.surfaceHigh, onSurfaceVariant = p.muted, surfaceContainer = p.surface,
        surfaceContainerHigh = p.surfaceHigh, surfaceContainerHighest = p.surfaceHigh, error = p.danger, outline = Color(0x33FFFFFF), outlineVariant = p.border,
    )
    val base = Typography()
    fun TextStyle.f() = copy(fontFamily = e.font)
    val type = base.copy(
        displaySmall = base.displaySmall.f().copy(fontWeight = if (e == Experience.ATELIER) FontWeight.Normal else FontWeight.Bold),
        headlineMedium = base.headlineMedium.f().copy(fontWeight = if (e == Experience.ATELIER) FontWeight.Normal else FontWeight.Bold, letterSpacing = (-0.5).sp),
        titleLarge = base.titleLarge.f().copy(fontWeight = FontWeight.SemiBold),
        titleMedium = base.titleMedium.f().copy(fontWeight = FontWeight.SemiBold),
        titleSmall = base.titleSmall.f(),
        bodyLarge = base.bodyLarge.f(), bodyMedium = base.bodyMedium.f(), bodySmall = base.bodySmall.f(),
        labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 15.sp, fontFamily = e.font),
        labelMedium = base.labelMedium.f(), labelSmall = base.labelSmall.f(),
    )
    val c = e.corner.dp
    val shapes = Shapes(RoundedCornerShape(c / 2), RoundedCornerShape(c), RoundedCornerShape(c), RoundedCornerShape(c), RoundedCornerShape(c))
    MaterialTheme(colorScheme = scheme, typography = type, shapes = shapes, content = content)
}
