package com.bekode.app.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bekode.app.R

object MpiforColors {
    val DeepBase = Color(0xFF060A14)
    val StudioVoid = Color(0xFF070B14)
    val StudioNavy = Color(0xFF0A1630)
    val SurfaceLow = Color(0xFF0D172B)

    // Translucent glass panels (no opaque blocky cards)
    val GlassPanel = Color(0x8C121C30) // rgba(18, 28, 48, 0.55)
    val GlassPanelElevated = Color(0xA6121C30) // rgba(18, 28, 48, 0.65)
    val GlassNested = Color(0x0AFFFFFF) // rgba(255, 255, 255, 0.04)
    val GlassSheenTop = Color(0x1AFFFFFF) // rgba(255, 255, 255, 0.10)
    val SurfaceCardSolid = Color(0xFF121C30)
    val SurfaceHigh = Color(0xFF1A2946)

    // Antigravity blue accent family (no purple/pink)
    val AntigravityBlue = Color(0xFF2B7FFF)
    val AntigravityGlow = Color(0xFF1D4ED8)
    val SkyAccent = Color(0xFF56A3FF)
    val SkyHighlight = Color(0xFF60A5FA)
    val SkyAmbient = Color(0xFF38BDF8)
    val Success = Color(0xFF34D399)
    val Warning = Color(0xFFFBBF24)
    val Error = Color(0xFFF87171)

    val TextPrimary = Color(0xFFEBF2FC)
    val TextSecondary = Color(0xFF9FB0C8)
    val TextMuted = Color(0xFF6E809B)

    // Selective hairline border (0.5.dp ONLY for focused / selected elements)
    val SelectedHairline = Color(0x7356A3FF)
    val FocusedHairline = Color(0x992B7FFF)
    val SubtleDivider = Color(0x1AFFFFFF)
}

object MpiforSpacing {
    val Outer = 16.dp
    val Section = 20.dp
    val CardPad = 16.dp
    val ItemGap = 12.dp
    val Tight = 8.dp
    val Micro = 4.dp
}

object MpiforRadii {
    val Card = 20.dp
    val Control = 14.dp
    val Pill = 999.dp
}

val MpiforSpring = spring<Float>(
    dampingRatio = 0.85f,
    stiffness = Spring.StiffnessMediumLow,
)

val MpiforSans = FontFamily(
    Font(R.font.google_sans_flex_variable, FontWeight.Normal),
    Font(R.font.google_sans_flex_variable, FontWeight.Medium),
    Font(R.font.google_sans_flex_variable, FontWeight.SemiBold),
    Font(R.font.google_sans_flex_variable, FontWeight.Bold),
)

val MpiforMono = FontFamily(
    Font(R.font.noto_sans_mono_variable, FontWeight.Normal),
    Font(R.font.noto_sans_mono_variable, FontWeight.Medium),
)

private val MpiforColorScheme = darkColorScheme(
    primary = MpiforColors.AntigravityBlue,
    onPrimary = MpiforColors.DeepBase,
    primaryContainer = Color(0xFF153E85),
    onPrimaryContainer = MpiforColors.TextPrimary,
    secondary = MpiforColors.SkyAccent,
    onSecondary = MpiforColors.DeepBase,
    secondaryContainer = Color(0xFF192B4D),
    onSecondaryContainer = MpiforColors.TextPrimary,
    tertiary = MpiforColors.SkyAmbient,
    onTertiary = MpiforColors.DeepBase,
    background = MpiforColors.DeepBase,
    onBackground = MpiforColors.TextPrimary,
    surface = MpiforColors.StudioNavy,
    onSurface = MpiforColors.TextPrimary,
    surfaceVariant = MpiforColors.SurfaceCardSolid,
    onSurfaceVariant = MpiforColors.TextSecondary,
    outline = MpiforColors.TextMuted,
    outlineVariant = Color(0x26FFFFFF),
    error = MpiforColors.Error,
    onError = Color(0xFF2B0A0A),
)

val MpiforTypography = Typography(
    displaySmall = TextStyle(fontFamily = MpiforSans, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.3).sp),
    headlineMedium = TextStyle(fontFamily = MpiforSans, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = (-0.2).sp),
    headlineSmall = TextStyle(fontFamily = MpiforSans, fontWeight = FontWeight.SemiBold, fontSize = 19.sp, lineHeight = 24.sp),
    titleLarge = TextStyle(fontFamily = MpiforSans, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 22.sp),
    titleMedium = TextStyle(fontFamily = MpiforSans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = MpiforSans, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 21.sp),
    bodyMedium = TextStyle(fontFamily = MpiforSans, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 19.sp),
    bodySmall = TextStyle(fontFamily = MpiforSans, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontFamily = MpiforSans, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp),
    labelMedium = TextStyle(fontFamily = MpiforSans, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = MpiforSans, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp),
)

val MpiforShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(MpiforRadii.Control),
    large = RoundedCornerShape(MpiforRadii.Card),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun MpiforTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MpiforColorScheme,
        typography = MpiforTypography,
        shapes = MpiforShapes,
        content = content,
    )
}
