package com.reframe.player.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** A selectable Material 3 theme, defined by one seed colour. */
data class ThemePreset(
    val id: String,
    val label: String,
    val seed: Color,
)

/**
 * Material 3 style tonal palettes generated from a seed colour in OKLCH (a perceptually uniform
 * colour space). Every role is picked from a fixed tone so contrast stays consistent across
 * presets, mirroring how Material Theme Builder derives light/dark schemes from a source colour.
 */
object ThemePresets {
    const val DEFAULT_ID = "ember"
    const val DYNAMIC_ID = "dynamic"

    val presets: List<ThemePreset> = listOf(
        ThemePreset("ember", "Ember", Color(0xFFD63A16)),
        ThemePreset("ocean", "Ocean", Color(0xFF1B6FCB)),
        ThemePreset("lagoon", "Lagoon", Color(0xFF00897B)),
        ThemePreset("forest", "Forest", Color(0xFF3F7A3C)),
        ThemePreset("violet", "Violet", Color(0xFF6C55C4)),
        ThemePreset("berry", "Berry", Color(0xFFB23E6B)),
        ThemePreset("amber", "Amber", Color(0xFFA06B00)),
    )

    fun find(id: String?): ThemePreset = presets.firstOrNull { it.id == id } ?: presets.first()

    fun isKnown(id: String?): Boolean = id == DYNAMIC_ID || presets.any { it.id == id }

    /** Colour shown on the swatch in Settings (the light-theme primary of that preset). */
    fun swatch(id: String): Color = when (id) {
        DYNAMIC_ID -> Color(0xFF8A8F98)
        else -> find(id).let { preset ->
            if (preset.id == DEFAULT_ID) EmberPrimary else schemeFor(preset, dark = false).primary
        }
    }

    fun scheme(id: String?, dark: Boolean): ColorScheme {
        val preset = find(id)
        if (preset.id == DEFAULT_ID) return if (dark) DarkColors else LightColors
        return schemeFor(preset, dark)
    }

    private fun schemeFor(preset: ThemePreset, dark: Boolean): ColorScheme {
        val oklch = Oklch.from(preset.seed)
        val primary = Tonal(oklch.hue, oklch.chroma.coerceIn(0.09f, 0.19f))
        val secondary = Tonal(oklch.hue, (oklch.chroma * 0.34f).coerceIn(0.03f, 0.065f))
        val tertiary = Tonal((oklch.hue + 55f) % 360f, (oklch.chroma * 0.78f).coerceIn(0.06f, 0.15f))
        val neutral = Tonal(oklch.hue, 0.012f)
        val neutralVariant = Tonal(oklch.hue, 0.03f)

        return if (dark) {
            darkColorScheme(
                primary = primary.tone(80f),
                onPrimary = primary.tone(20f),
                primaryContainer = primary.tone(30f),
                onPrimaryContainer = primary.tone(90f),
                secondary = secondary.tone(80f),
                onSecondary = secondary.tone(20f),
                secondaryContainer = secondary.tone(30f),
                onSecondaryContainer = secondary.tone(90f),
                tertiary = tertiary.tone(80f),
                onTertiary = tertiary.tone(20f),
                tertiaryContainer = tertiary.tone(30f),
                onTertiaryContainer = tertiary.tone(90f),
                error = Color(0xFFFFB4AB),
                onError = Color(0xFF690005),
                errorContainer = Color(0xFF93000A),
                onErrorContainer = Color(0xFFFFDAD6),
                background = neutral.tone(6f),
                onBackground = neutral.tone(90f),
                surface = neutral.tone(6f),
                onSurface = neutral.tone(90f),
                surfaceVariant = neutralVariant.tone(30f),
                onSurfaceVariant = neutralVariant.tone(80f),
                surfaceTint = primary.tone(80f),
                inverseSurface = neutral.tone(90f),
                inverseOnSurface = neutral.tone(20f),
                inversePrimary = primary.tone(40f),
                outline = neutralVariant.tone(60f),
                outlineVariant = neutralVariant.tone(30f),
                scrim = Color.Black,
                surfaceBright = neutral.tone(24f),
                surfaceDim = neutral.tone(6f),
                surfaceContainerLowest = neutral.tone(4f),
                surfaceContainerLow = neutral.tone(10f),
                surfaceContainer = neutral.tone(12f),
                surfaceContainerHigh = neutral.tone(17f),
                surfaceContainerHighest = neutral.tone(22f),
            )
        } else {
            lightColorScheme(
                primary = primary.tone(40f),
                onPrimary = Color.White,
                primaryContainer = primary.tone(90f),
                onPrimaryContainer = primary.tone(10f),
                secondary = secondary.tone(40f),
                onSecondary = Color.White,
                secondaryContainer = secondary.tone(90f),
                onSecondaryContainer = secondary.tone(10f),
                tertiary = tertiary.tone(40f),
                onTertiary = Color.White,
                tertiaryContainer = tertiary.tone(90f),
                onTertiaryContainer = tertiary.tone(10f),
                error = Color(0xFFBA1A1A),
                onError = Color.White,
                errorContainer = Color(0xFFFFDAD6),
                onErrorContainer = Color(0xFF410002),
                background = neutral.tone(98f),
                onBackground = neutral.tone(10f),
                surface = neutral.tone(98f),
                onSurface = neutral.tone(10f),
                surfaceVariant = neutralVariant.tone(90f),
                onSurfaceVariant = neutralVariant.tone(30f),
                surfaceTint = primary.tone(40f),
                inverseSurface = neutral.tone(20f),
                inverseOnSurface = neutral.tone(95f),
                inversePrimary = primary.tone(80f),
                outline = neutralVariant.tone(50f),
                outlineVariant = neutralVariant.tone(80f),
                scrim = Color.Black,
                surfaceBright = neutral.tone(98f),
                surfaceDim = neutral.tone(87f),
                surfaceContainerLowest = neutral.tone(100f),
                surfaceContainerLow = neutral.tone(96f),
                surfaceContainer = neutral.tone(94f),
                surfaceContainerHigh = neutral.tone(92f),
                surfaceContainerHighest = neutral.tone(90f),
            )
        }
    }

    /** A tonal palette: fixed hue and chroma, sampled at Material tone steps (0 = black, 100 = white). */
    private class Tonal(private val hue: Float, private val chroma: Float) {
        fun tone(tone: Float): Color {
            val lightness = (tone / 100f).coerceIn(0f, 1f)
            var c = chroma
            var rgb = Oklch.toLinearRgb(lightness, c, hue)
            while (!inGamut(rgb) && c > 0.001f) {
                c -= 0.004f
                rgb = Oklch.toLinearRgb(lightness, c, hue)
            }
            return Color(
                red = linearToSrgb(rgb[0].coerceIn(0f, 1f)),
                green = linearToSrgb(rgb[1].coerceIn(0f, 1f)),
                blue = linearToSrgb(rgb[2].coerceIn(0f, 1f)),
                alpha = 1f,
            )
        }

        private fun inGamut(rgb: FloatArray): Boolean =
            rgb[0] in -0.0005f..1.0005f && rgb[1] in -0.0005f..1.0005f && rgb[2] in -0.0005f..1.0005f
    }

    private object Oklch {
        data class Value(val lightness: Float, val chroma: Float, val hue: Float)

        fun from(color: Color): Value {
            val r = srgbToLinear(color.red)
            val g = srgbToLinear(color.green)
            val b = srgbToLinear(color.blue)
            val l = 0.4122214708f * r + 0.5363325363f * g + 0.0514459929f * b
            val m = 0.2119034982f * r + 0.6806995451f * g + 0.1073969566f * b
            val s = 0.0883024619f * r + 0.2817188376f * g + 0.6299787005f * b
            val l_ = cbrt(l.toDouble()).toFloat()
            val m_ = cbrt(m.toDouble()).toFloat()
            val s_ = cbrt(s.toDouble()).toFloat()
            val L = 0.2104542553f * l_ + 0.7936177850f * m_ - 0.0040720468f * s_
            val a = 1.9779984951f * l_ - 2.4285922050f * m_ + 0.4505937099f * s_
            val bb = 0.0259040371f * l_ + 0.7827717662f * m_ - 0.8086757660f * s_
            val chroma = sqrt(a * a + bb * bb)
            val hue = ((Math.toDegrees(kotlin.math.atan2(bb, a).toDouble()) + 360.0) % 360.0).toFloat()
            return Value(L, chroma, hue)
        }

        fun toLinearRgb(lightness: Float, chroma: Float, hueDegrees: Float): FloatArray {
            val rad = Math.toRadians(hueDegrees.toDouble())
            val a = (chroma * cos(rad)).toFloat()
            val b = (chroma * sin(rad)).toFloat()
            val l_ = lightness + 0.3963377774f * a + 0.2158037573f * b
            val m_ = lightness - 0.1055613458f * a - 0.0638541728f * b
            val s_ = lightness - 0.0894841775f * a - 1.2914855480f * b
            val l = l_ * l_ * l_
            val m = m_ * m_ * m_
            val s = s_ * s_ * s_
            return floatArrayOf(
                4.0767416621f * l - 3.3077115913f * m + 0.2309699292f * s,
                -1.2684380046f * l + 2.6097574011f * m - 0.3413193965f * s,
                -0.0041960863f * l - 0.7034186147f * m + 1.7076147010f * s,
            )
        }

        private fun srgbToLinear(c: Float): Float =
            if (c <= 0.04045f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)
    }

    private fun linearToSrgb(c: Float): Float =
        if (c <= 0.0031308f) c * 12.92f else 1.055f * c.toDouble().pow(1.0 / 2.4).toFloat() - 0.055f
}
