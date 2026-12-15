package com.reframe.player.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// "Ember" brand palette: persimmon primary, deep-sea secondary, marigold tertiary on warm paper neutrals.

val EmberPrimary = Color(0xFFD63A16)
val EmberOnPrimary = Color(0xFFFFFFFF)
val EmberPrimaryContainer = Color(0xFFFFDAD0)
val EmberOnPrimaryContainer = Color(0xFF3A0B00)
val EmberSecondary = Color(0xFF006A69)
val EmberOnSecondary = Color(0xFFFFFFFF)
val EmberSecondaryContainer = Color(0xFF9CF2F0)
val EmberOnSecondaryContainer = Color(0xFF002020)
val EmberTertiary = Color(0xFF7A5900)
val EmberOnTertiary = Color(0xFFFFFFFF)
val EmberTertiaryContainer = Color(0xFFFFDEA6)
val EmberOnTertiaryContainer = Color(0xFF271900)

val LightColors = lightColorScheme(
    primary = EmberPrimary,
    onPrimary = EmberOnPrimary,
    primaryContainer = EmberPrimaryContainer,
    onPrimaryContainer = EmberOnPrimaryContainer,
    secondary = EmberSecondary,
    onSecondary = EmberOnSecondary,
    secondaryContainer = EmberSecondaryContainer,
    onSecondaryContainer = EmberOnSecondaryContainer,
    tertiary = EmberTertiary,
    onTertiary = EmberOnTertiary,
    tertiaryContainer = EmberTertiaryContainer,
    onTertiaryContainer = EmberOnTertiaryContainer,
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFFCF8F5),
    onBackground = Color(0xFF1F1B18),
    surface = Color(0xFFFCF8F5),
    onSurface = Color(0xFF1F1B18),
    surfaceVariant = Color(0xFFF1DFD9),
    onSurfaceVariant = Color(0xFF52433F),
    surfaceTint = EmberPrimary,
    inverseSurface = Color(0xFF342F2C),
    inverseOnSurface = Color(0xFFF9EFEA),
    inversePrimary = Color(0xFFFFB5A0),
    outline = Color(0xFF85736E),
    outlineVariant = Color(0xFFD8C2BC),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFFCF8F5),
    surfaceDim = Color(0xFFE0D8D4),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFBF2EE),
    surfaceContainer = Color(0xFFF6ECE7),
    surfaceContainerHigh = Color(0xFFF0E6E1),
    surfaceContainerHighest = Color(0xFFEAE0DB),
)

val DarkColors = darkColorScheme(
    primary = Color(0xFFFFB5A0),
    onPrimary = Color(0xFF5F1600),
    primaryContainer = Color(0xFF8A2508),
    onPrimaryContainer = Color(0xFFFFDAD0),
    secondary = Color(0xFF80D5D3),
    onSecondary = Color(0xFF003737),
    secondaryContainer = Color(0xFF00504F),
    onSecondaryContainer = Color(0xFF9CF2F0),
    tertiary = Color(0xFFF5BD48),
    onTertiary = Color(0xFF412D00),
    tertiaryContainer = Color(0xFF5D4200),
    onTertiaryContainer = Color(0xFFFFDEA6),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF161210),
    onBackground = Color(0xFFECE0DB),
    surface = Color(0xFF161210),
    onSurface = Color(0xFFECE0DB),
    surfaceVariant = Color(0xFF52433F),
    onSurfaceVariant = Color(0xFFD8C2BC),
    surfaceTint = Color(0xFFFFB5A0),
    inverseSurface = Color(0xFFECE0DB),
    inverseOnSurface = Color(0xFF342F2C),
    inversePrimary = Color(0xFFD63A16),
    outline = Color(0xFFA08D87),
    outlineVariant = Color(0xFF52433F),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF3D3835),
    surfaceDim = Color(0xFF161210),
    surfaceContainerLowest = Color(0xFF100D0B),
    surfaceContainerLow = Color(0xFF1F1A18),
    surfaceContainer = Color(0xFF231E1C),
    surfaceContainerHigh = Color(0xFF2E2825),
    surfaceContainerHighest = Color(0xFF39322F),
)
