package app.songline.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlinx.serialization.Serializable

object BgEffect {
    const val NONE = 0
    const val NOTES = 1
    const val STARS = 2
    const val EQUALIZER = 3
    const val SPARKS = 4
}

object GradientStyle {
    const val VERTICAL = 0
    const val DIAGONAL = 1
    const val RADIAL = 2
}

/**
 * Single source of truth for every visual property of the app.
 * Colors are stored as ARGB Longs so the spec is trivially serializable (DataStore / Room / backup).
 */
@Serializable
data class ThemeSpec(
    val id: String,
    val name: String,
    // --- colors ---
    val background: Long,
    val backgroundEnd: Long,
    val primary: Long,
    val secondary: Long,
    val button: Long,
    val buttonText: Long,
    val accent: Long,
    val neon: Long,
    val text: Long,
    val cardBackground: Long,
    val cardBack: Long,
    val cardBackEnd: Long,
    val border: Long,
    val navBackground: Long,
    val navSelected: Long,
    val dialogBackground: Long,
    // --- effects ---
    val gradientEnabled: Boolean = true,
    val gradientStyle: Int = GradientStyle.DIAGONAL,
    val glow: Float = 0.7f,
    val shadow: Float = 0.5f,
    val surfaceAlpha: Float = 0.85f,
    val buttonCorner: Int = 28,
    val cardCorner: Int = 24,
    val borderWidth: Float = 1.5f,
    val buttonGradient: Boolean = true,
    val animations: Boolean = true,
    val bgEffect: Int = BgEffect.NOTES,
    val bgEffectIntensity: Float = 0.5f,
    val builtIn: Boolean = false,
) {
    val bgC: Color get() = Color(background)
    val bgEndC: Color get() = Color(backgroundEnd)
    val primaryC: Color get() = Color(primary)
    val secondaryC: Color get() = Color(secondary)
    val buttonC: Color get() = Color(button)
    val buttonTextC: Color get() = Color(buttonText)
    val accentC: Color get() = Color(accent)
    val neonC: Color get() = Color(neon)
    val textC: Color get() = Color(text)
    val textSecondaryC: Color get() = Color(text).copy(alpha = 0.65f)
    val cardC: Color get() = Color(cardBackground)
    val cardBackC: Color get() = Color(cardBack)
    val cardBackEndC: Color get() = Color(cardBackEnd)
    val borderC: Color get() = Color(border)
    val navC: Color get() = Color(navBackground)
    val navSelC: Color get() = Color(navSelected)
    val dialogC: Color get() = Color(dialogBackground)
}

fun Color.toLong(): Long = toArgb().toLong() and 0xFFFFFFFFL
