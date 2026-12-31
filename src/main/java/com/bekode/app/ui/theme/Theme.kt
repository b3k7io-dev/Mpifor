package com.bekode.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.bekode.app.data.ThemeMode
import com.bekode.app.data.ProgressBarStyle
import com.bekode.app.data.ThemePalette

val LocalProgressBarStyle = staticCompositionLocalOf { ProgressBarStyle.FLAT }

/** Chat density, line spacing and side margin from Appearance settings. */
val LocalChatLayout = androidx.compose.runtime.compositionLocalOf { com.bekode.app.data.ChatLayoutStyle() }

/**
 * App theme: Google Antigravity-inspired obsidian dark (#0A0B0E) and cool paper
 * light (#F7F8FA) palettes with Antigravity blue (#3B8CEC) accent and balanced radii.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HarnessTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    dynamicColor: Boolean = false,
    progressBarStyle: ProgressBarStyle = ProgressBarStyle.FLAT,
    colorPalette: ThemePalette = ThemePalette.BLUE,
    customPalette: com.bekode.app.data.CustomThemePalette? = null,
    canvasSeed: Long? = null,
    glassEnabled: Boolean = false,
    liquidGlass: Boolean = false,
    glassTransparency: Float = .5f,
    motionBlurEnabled: Boolean = false,
    motionBlurIntensity: Float = .5f,
    chatLayout: com.bekode.app.data.ChatLayoutStyle = com.bekode.app.data.ChatLayoutStyle(),
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.AMOLED -> true
    }
    val context = LocalContext.current
    val personal = remember(customPalette, canvasSeed, dark) {
        when {
            canvasSeed != null -> canvasColorScheme(canvasSeed, dark)
            customPalette != null -> customPalette.colorScheme(dark)
            else -> null
        }
    }
    val base = when {
        personal != null -> personal
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        else -> colorPalette.colorScheme(dark)
    }
    // AMOLED blacks out the surface roles but keeps the accent roles, so a
    // wallpaper-derived primary survives the switch to true black.
    val colorScheme = if (themeMode == ThemeMode.AMOLED) base.amoledSurfaces() else base
    val glass = HarnessGlassStyle(HarnessGlassMode.resolve(
        glassEnabled && com.bekode.app.data.FeatureAvailability.HARNESS_GLASS,
        liquidGlass, Build.VERSION.SDK_INT), colorScheme.surface, glassTransparency)

    // System bar icon colour follows the app's own theme instead of the phone's
    // system dark mode that enableEdgeToEdge() detects once at startup. Without
    // this, a dark app on a light-mode phone drew dark status bar icons on a dark
    // surface (the battery icon looked like it disappeared) until a chat screen
    // happened to toggle the flag and then restored the stale value on exit.
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(dark, view) {
        val window = generateSequence(view.context) { (it as? android.content.ContextWrapper)?.baseContext }
            .filterIsInstance<android.app.Activity>().firstOrNull()?.window
        val controller = window?.let { androidx.core.view.WindowCompat.getInsetsController(it, view) }
        controller?.isAppearanceLightStatusBars = !dark
        controller?.isAppearanceLightNavigationBars = !dark
        onDispose { }
    }

    CompositionLocalProvider(
        LocalStatusColors provides (if (dark) StatusDark else StatusLight),
        LocalProgressBarStyle provides progressBarStyle,
        LocalChatLayout provides chatLayout,
        LocalMotionBlur provides MotionBlurStyle(motionBlurEnabled, motionBlurIntensity),
    ) {
        MaterialTheme(
            colorScheme = if (glass.mode == HarnessGlassMode.OFF) colorScheme else colorScheme.copy(
                background = androidx.compose.ui.graphics.Color.Transparent,
                surface = androidx.compose.ui.graphics.Color.Transparent,
            ),
            typography = HarnessTypography,
            shapes = HarnessShapes,
            motionScheme = MotionScheme.standard(),
            content = { HarnessGlassRoot(glass, content) },
        )
    }
}
