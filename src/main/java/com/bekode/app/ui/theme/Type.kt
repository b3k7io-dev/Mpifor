package com.bekode.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.bekode.app.R

/**
 * Calm system sans-serif shared across the whole app (no mismatch with ChatAppearance).
 * Kept under the [GoogleSans] symbol for source compatibility across screens.
 */
val GoogleSans: FontFamily = FontFamily.SansSerif

/**
 * Noto Sans Mono for code, paths, diffs, and SHA-256 hashes.
 */
val HarnessMono = FontFamily(Font(R.font.noto_sans_mono_variable))

/**
 * Compact typography scale (Google Antigravity aesthetic):
 * - TopBar / titleSmall: 15.sp Medium
 * - Chat / body: 14–14.5.sp SansSerif
 * - Code / diff: 12.5.sp / 17.sp (applied with [HarnessMono] at call sites)
 * - Metadata / labelSmall: 11.sp
 */
internal val HarnessTypography: Typography = run {
    val base = Typography()
    fun t(
        b: TextStyle,
        weight: FontWeight? = null,
        size: androidx.compose.ui.unit.TextUnit? = null,
        lineHeight: androidx.compose.ui.unit.TextUnit? = null,
        letterSpacing: androidx.compose.ui.unit.TextUnit? = null,
    ) = TextStyle(
        fontFamily = GoogleSans,
        fontWeight = weight ?: b.fontWeight,
        fontSize = size ?: b.fontSize,
        lineHeight = lineHeight ?: b.lineHeight,
        letterSpacing = letterSpacing ?: b.letterSpacing,
    )

    Typography(
        displayLarge = t(base.displayLarge, size = 36.sp, lineHeight = 42.sp, letterSpacing = (-0.25).sp),
        displayMedium = t(base.displayMedium, size = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.2).sp),
        displaySmall = t(base.displaySmall, size = 26.sp, lineHeight = 32.sp, letterSpacing = (-0.2).sp),
        headlineLarge = t(base.headlineLarge, size = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.15).sp),
        headlineMedium = t(base.headlineMedium, size = 20.sp, lineHeight = 26.sp, letterSpacing = (-0.1).sp),
        headlineSmall = t(base.headlineSmall, size = 18.sp, lineHeight = 24.sp, letterSpacing = 0.sp),
        titleLarge = t(base.titleLarge, weight = FontWeight.SemiBold, size = 17.sp, lineHeight = 22.sp, letterSpacing = (-0.1).sp),
        titleMedium = t(base.titleMedium, weight = FontWeight.Medium, size = 15.sp, lineHeight = 20.sp, letterSpacing = 0.sp),
        titleSmall = t(base.titleSmall, weight = FontWeight.Medium, size = 15.sp, lineHeight = 20.sp, letterSpacing = 0.sp),
        bodyLarge = t(base.bodyLarge, size = 14.sp, lineHeight = 19.5.sp, letterSpacing = 0.sp),
        bodyMedium = t(base.bodyMedium, size = 14.sp, lineHeight = 19.5.sp, letterSpacing = 0.sp),
        bodySmall = t(base.bodySmall, size = 12.5.sp, lineHeight = 17.sp, letterSpacing = 0.sp),
        labelLarge = t(base.labelLarge, weight = FontWeight.Medium, size = 13.sp, lineHeight = 18.sp, letterSpacing = 0.sp),
        labelMedium = t(base.labelMedium, weight = FontWeight.Medium, size = 12.sp, lineHeight = 16.sp, letterSpacing = 0.sp),
        labelSmall = t(base.labelSmall, weight = FontWeight.Normal, size = 11.sp, lineHeight = 14.sp, letterSpacing = 0.sp),
        displaySmallEmphasized = t(base.displaySmallEmphasized, weight = FontWeight.SemiBold, size = 26.sp, lineHeight = 32.sp),
        headlineLargeEmphasized = t(base.headlineLargeEmphasized, weight = FontWeight.SemiBold, size = 24.sp, lineHeight = 30.sp),
        headlineMediumEmphasized = t(base.headlineMediumEmphasized, weight = FontWeight.SemiBold, size = 20.sp, lineHeight = 26.sp),
        headlineSmallEmphasized = t(base.headlineSmallEmphasized, weight = FontWeight.SemiBold, size = 18.sp, lineHeight = 24.sp),
        titleLargeEmphasized = t(base.titleLargeEmphasized, weight = FontWeight.SemiBold, size = 17.sp, lineHeight = 22.sp),
        titleMediumEmphasized = t(base.titleMediumEmphasized, weight = FontWeight.SemiBold, size = 15.sp, lineHeight = 20.sp),
        titleSmallEmphasized = t(base.titleSmallEmphasized, weight = FontWeight.SemiBold, size = 15.sp, lineHeight = 20.sp),
        bodyLargeEmphasized = t(base.bodyLargeEmphasized, weight = FontWeight.Medium, size = 14.sp, lineHeight = 19.5.sp),
        bodyMediumEmphasized = t(base.bodyMediumEmphasized, weight = FontWeight.Medium, size = 14.sp, lineHeight = 19.5.sp),
        bodySmallEmphasized = t(base.bodySmallEmphasized, weight = FontWeight.Medium, size = 12.5.sp, lineHeight = 17.sp),
        labelLargeEmphasized = t(base.labelLargeEmphasized, weight = FontWeight.SemiBold, size = 13.sp, lineHeight = 18.sp),
        labelMediumEmphasized = t(base.labelMediumEmphasized, weight = FontWeight.SemiBold, size = 12.sp, lineHeight = 16.sp),
        labelSmallEmphasized = t(base.labelSmallEmphasized, weight = FontWeight.Medium, size = 11.sp, lineHeight = 14.sp),
    )
}