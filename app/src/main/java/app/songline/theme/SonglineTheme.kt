package app.songline.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** The one and only access point for visual properties. No screen may hard-code colors. */
val LocalSongTheme = staticCompositionLocalOf { ThemePresets.ORIGINAL }

private val Sans = FontFamily.SansSerif

val SongTypography = Typography(
    displayLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Black, fontSize = 56.sp, letterSpacing = 1.sp),
    displayMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Black, fontSize = 44.sp),
    headlineLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Black, fontSize = 34.sp, letterSpacing = 0.5.sp),
    headlineMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.ExtraBold, fontSize = 28.sp),
    headlineSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 24.sp),
    titleLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 22.sp),
    titleMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 18.sp),
    titleSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
    bodyLarge = TextStyle(fontFamily = Sans, fontSize = 17.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = Sans, fontSize = 15.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontFamily = Sans, fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 16.sp, letterSpacing = 0.5.sp),
    labelMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 13.sp),
)

private fun buildScheme(t: ThemeSpec): ColorScheme {
    val dark = t.bgC.luminance() < 0.5f
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = t.primaryC,
        onPrimary = t.buttonTextC,
        secondary = t.secondaryC,
        onSecondary = t.textC,
        tertiary = t.accentC,
        background = t.bgC,
        onBackground = t.textC,
        surface = t.cardC,
        onSurface = t.textC,
        surfaceVariant = t.cardC,
        onSurfaceVariant = t.textSecondaryC,
        primaryContainer = t.cardBackC,
        onPrimaryContainer = t.textC,
        outline = t.borderC,
        outlineVariant = t.borderC.copy(alpha = 0.4f),
        surfaceContainerHigh = t.dialogC,
        surfaceContainer = t.cardC,
        surfaceContainerHighest = t.cardC,
    )
}

@Composable
fun SonglineTheme(
    spec: ThemeSpec,
    globalAnimations: Boolean = true,
    content: @Composable () -> Unit,
) {
    val effective = if (globalAnimations) spec else spec.copy(animations = false)
    val scheme = remember(effective) { buildScheme(effective) }
    MaterialTheme(colorScheme = scheme, typography = SongTypography) {
        CompositionLocalProvider(
            LocalSongTheme provides effective,
            LocalContentColor provides effective.textC,
        ) {
            content()
        }
    }
}
