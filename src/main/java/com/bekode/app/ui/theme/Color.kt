package com.bekode.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Google Antigravity-inspired palettes:
 * - Dark (primary): crisp cool obsidian surfaces (#0A0B0E / #12141A / #171A22) with
 *   subtle cool hairline borders (#232732 / #323846) and Antigravity blue (#3B8CEC).
 * - Light: clean cool paper (#F7F8FA / #FFFFFF / #EEF1F6) with deeper blue (#256BCE).
 */
internal val LightColors = lightColorScheme(
    primary = Color(0xFF256BCE),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDCEAFE),
    onPrimaryContainer = Color(0xFF0C2342),
    secondary = Color(0xFF566070),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE9EDF3),
    onSecondaryContainer = Color(0xFF14171D),
    tertiary = Color(0xFF4A7EC7),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFE4EEFC),
    onTertiaryContainer = Color(0xFF112645),
    error = Color(0xFFC53D3A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFBE5E4),
    onErrorContainer = Color(0xFF5E1715),
    background = Color(0xFFF7F8FA),
    onBackground = Color(0xFF121419),
    surface = Color(0xFFF7F8FA),
    onSurface = Color(0xFF121419),
    surfaceVariant = Color(0xFFEBEEF3),
    onSurfaceVariant = Color(0xFF566070),
    outline = Color(0xFFCBD2DD),
    outlineVariant = Color(0xFFE0E5EC),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF2F4F8),
    surfaceContainer = Color(0xFFEBEEF3),
    surfaceContainerHigh = Color(0xFFE2E6EE),
    surfaceContainerHighest = Color(0xFFD8DEE8),
    inverseSurface = Color(0xFF171A22),
    inverseOnSurface = Color(0xFFF1F4F9),
    inversePrimary = Color(0xFF6AA7F5),
    scrim = Color(0xFF000000),
)

internal val DarkColors = darkColorScheme(
    primary = Color(0xFF3B8CEC),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF162944),
    onPrimaryContainer = Color(0xFFDCEAFE),
    secondary = Color(0xFF8B92A5),
    onSecondary = Color(0xFF07080C),
    secondaryContainer = Color(0xFF1D2232),
    onSecondaryContainer = Color(0xFFEDF0F7),
    tertiary = Color(0xFF8DA2FB),
    onTertiary = Color(0xFF0B1430),
    tertiaryContainer = Color(0xFF182240),
    onTertiaryContainer = Color(0xFFE0E7FF),
    error = Color(0xFFE0645E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFF3B1E1D),
    onErrorContainer = Color(0xFFFAD3D0),
    background = Color(0xFF07080C),
    onBackground = Color(0xFFEDF0F7),
    surface = Color(0xFF07080C),
    onSurface = Color(0xFFEDF0F7),
    surfaceVariant = Color(0xFF151923),
    onSurfaceVariant = Color(0xFF8B92A5),
    outline = Color(0xFF30374A),
    outlineVariant = Color(0xFF222736),
    surfaceContainerLowest = Color(0xFF050609),
    surfaceContainerLow = Color(0xFF0F1219),
    surfaceContainer = Color(0xFF151923),
    surfaceContainerHigh = Color(0xFF1C212E),
    surfaceContainerHighest = Color(0xFF242A3A),
    inverseSurface = Color(0xFFEDF0F7),
    inverseOnSurface = Color(0xFF07080C),
    inversePrimary = Color(0xFF256BCE),
    scrim = Color(0xFF000000),
)

/** AMOLED variant keeping cool obsidian hairline outlines and Antigravity blue accent. */
internal fun ColorScheme.amoledSurfaces(): ColorScheme = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceVariant = Color(0xFF10131B),
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF090B10),
    surfaceContainer = Color(0xFF10131B),
    surfaceContainerHigh = Color(0xFF171B26),
    surfaceContainerHighest = Color(0xFF202534),
    outlineVariant = Color(0xFF212635),
)

/** Semantic status hues tuned for the Antigravity dark / light palettes. */
class StatusColors(val success: Color, val warning: Color)

internal val StatusLight = StatusColors(
    success = Color(0xFF1F7A4C),
    warning = Color(0xFFB36B14),
)

internal val StatusDark = StatusColors(
    success = Color(0xFF4CC38A),
    warning = Color(0xFFE5A44D),
)

val LocalStatusColors = staticCompositionLocalOf { StatusDark }
