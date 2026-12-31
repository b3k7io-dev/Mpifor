package com.bekode.app.ui.common

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Lightweight, zero-blur "Liquid Glass" visual tokens and modifiers.
 *
 * Uses pure vertical alpha gradients and 1dp specular hairline strokes instead
 * of RenderEffect / offscreen blurs so scrolling stays smooth on entry-level GPUs.
 */
object LiquidGlassTokens {
    val DarkGround = Color(0xFF07080C)
    val DarkGlowUpper = Color(0xFF1A2036)
    val DarkWaveBack = Color(0xFF0F1320)
    val DarkWaveFront = Color(0xFF131726)
    val DarkActiveIndicator = Color(0xFF8DA2FB)
    val LightActiveIndicator = Color(0xFF256BCE)
    val DarkMutedText = Color(0xFF8B92A5)
    val LightMutedText = Color(0xFF5D6678)

    fun activeIndicator(dark: Boolean): Color =
        if (dark) DarkActiveIndicator else LightActiveIndicator

    fun mutedContent(dark: Boolean): Color =
        if (dark) DarkMutedText else LightMutedText

    fun fillBrush(dark: Boolean, elevated: Boolean = false): Brush =
        if (dark) {
            if (elevated) {
                Brush.verticalGradient(
                    listOf(Color(0xD8212738), Color(0xE6131722))
                )
            } else {
                Brush.verticalGradient(
                    listOf(Color(0xA31B2030), Color(0xB80F131C))
                )
            }
        } else {
            if (elevated) {
                Brush.verticalGradient(
                    listOf(Color(0xF5FFFFFF), Color(0xF2EEF2F9))
                )
            } else {
                Brush.verticalGradient(
                    listOf(Color(0xDCFFFFFF), Color(0xD4F0F4FA))
                )
            }
        }

    fun activePillBrush(dark: Boolean): Brush =
        if (dark) {
            Brush.verticalGradient(
                listOf(Color(0x28FFFFFF), Color(0x10FFFFFF))
            )
        } else {
            Brush.verticalGradient(
                listOf(Color(0xFFFFFFFF), Color(0xFFE7ECF6))
            )
        }

    fun borderBrush(dark: Boolean, strong: Boolean = false): Brush =
        if (dark) {
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = if (strong) 0.24f else 0.16f),
                    Color.White.copy(alpha = if (strong) 0.09f else 0.05f),
                )
            )
        } else {
            Brush.verticalGradient(
                listOf(
                    Color.Black.copy(alpha = if (strong) 0.13f else 0.09f),
                    Color.Black.copy(alpha = if (strong) 0.06f else 0.04f),
                )
            )
        }
}

@Composable
fun isLiquidDarkTheme(): Boolean = MaterialTheme.colorScheme.background.luminance() < 0.5f

/**
 * Applies a crisp translucent glass fill + 1dp specular hairline rim with zero GPU blur.
 */
@Composable
fun Modifier.liquidGlass(
    shape: Shape,
    elevated: Boolean = false,
    strongBorder: Boolean = false,
    borderWidth: Dp = 1.dp,
): Modifier {
    val dark = isLiquidDarkTheme()
    return this
        .clip(shape)
        .background(LiquidGlassTokens.fillBrush(dark, elevated), shape)
        .border(borderWidth, LiquidGlassTokens.borderBrush(dark, strongBorder), shape)
}

/**
 * Deep midnight obsidian backdrop with soft silk-indigo waves matching the Bekode Liquid Glass style.
 * Drawn in a single lightweight pass with no offscreen compositing.
 */
@Composable
fun Modifier.liquidAmbientBackdrop(): Modifier {
    val dark = isLiquidDarkTheme()
    val scheme = MaterialTheme.colorScheme
    val bgColor = scheme.background
    return this.drawWithCache {
        val w = size.width
        val h = size.height
        if (dark) {
            val upperGlow = Brush.radialGradient(
                colors = listOf(LiquidGlassTokens.DarkGlowUpper.copy(alpha = 0.78f), Color.Transparent),
                center = Offset(w * 0.78f, h * 0.08f),
                radius = (w * 1.1f).coerceAtLeast(1f),
            )
            val upperWave = Path().apply {
                moveTo(0f, h * 0.22f)
                cubicTo(w * 0.28f, h * 0.10f, w * 0.55f, h * 0.34f, w, h * 0.24f)
                lineTo(w, h * 0.58f)
                cubicTo(w * 0.62f, h * 0.50f, w * 0.30f, h * 0.72f, 0f, h * 0.62f)
                close()
            }
            val upperWaveBrush = Brush.verticalGradient(
                colors = listOf(
                    LiquidGlassTokens.DarkWaveBack.copy(alpha = 0.68f),
                    LiquidGlassTokens.DarkGround.copy(alpha = 0.05f),
                ),
                startY = h * 0.12f,
                endY = h * 0.72f,
            )
            val lowerWave = Path().apply {
                moveTo(0f, h * 0.54f)
                cubicTo(w * 0.32f, h * 0.44f, w * 0.62f, h * 0.68f, w, h * 0.56f)
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            val lowerWaveBrush = Brush.verticalGradient(
                colors = listOf(
                    LiquidGlassTokens.DarkWaveFront.copy(alpha = 0.62f),
                    LiquidGlassTokens.DarkGround,
                ),
                startY = h * 0.44f,
                endY = h,
            )
            val bottomGlow = Brush.radialGradient(
                colors = listOf(Color(0xFF1A2238).copy(alpha = 0.42f), Color.Transparent),
                center = Offset(w * 0.5f, h * 0.96f),
                radius = (w * 0.78f).coerceAtLeast(1f),
            )
            onDrawBehind {
                drawRect(LiquidGlassTokens.DarkGround)
                drawRect(brush = upperGlow)
                drawPath(path = upperWave, brush = upperWaveBrush)
                drawPath(path = lowerWave, brush = lowerWaveBrush)
                drawRect(brush = bottomGlow)
            }
        } else {
            val upperGlow = Brush.radialGradient(
                colors = listOf(Color(0xFFDCE8FA).copy(alpha = 0.55f), Color.Transparent),
                center = Offset(w * 0.8f, h * 0.08f),
                radius = (w * 1.1f).coerceAtLeast(1f),
            )
            val wave = Path().apply {
                moveTo(0f, h * 0.58f)
                cubicTo(w * 0.35f, h * 0.48f, w * 0.65f, h * 0.72f, w, h * 0.60f)
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            val waveBrush = Brush.verticalGradient(
                colors = listOf(Color(0xFFE7EEF9).copy(alpha = 0.65f), bgColor),
                startY = h * 0.48f,
                endY = h,
            )
            onDrawBehind {
                drawRect(bgColor)
                drawRect(brush = upperGlow)
                drawPath(path = wave, brush = waveBrush)
            }
        }
    }
}

/**
 * Crisp short centered indicator bar under active tabs and floating nav items.
 */
@Composable
fun GlassActiveUnderline(
    visible: Boolean,
    modifier: Modifier = Modifier,
    width: Dp = 28.dp,
    height: Dp = 2.5.dp,
) {
    val dark = isLiquidDarkTheme()
    val color = LiquidGlassTokens.activeIndicator(dark)
    val progress by animateFloatAsState(if (visible) 1f else 0f, tween(200), label = "glass underline")
    Box(
        modifier
            .width(width)
            .height(height)
            .graphicsLayer {
                alpha = progress
                scaleX = 0.4f + 0.6f * progress
            }
            .background(color, CircleShape),
    )
}

/**
 * Draws the exact Bekode geometric "B" mark scaled into a target box inside a Canvas DrawScope.
 */
internal fun DrawScope.drawBekodeMark(
    topLeft: Offset,
    boxSize: Size,
    brush: Brush,
) {
    val sx = boxSize.width / 24f
    val sy = boxSize.height / 24f
    fun makePath(vararg pts: Float) = Path().apply {
        moveTo(topLeft.x + pts[0] * sx, topLeft.y + pts[1] * sy)
        var i = 2
        while (i < pts.size) {
            lineTo(topLeft.x + pts[i] * sx, topLeft.y + pts[i + 1] * sy)
            i += 2
        }
        close()
    }
    drawPath(makePath(4.0f, 19.8f, 7.4f, 19.8f, 10.4f, 4.2f, 7.0f, 4.2f), brush = brush)
    drawPath(makePath(12.2f, 4.2f, 16.8f, 4.2f, 20.6f, 7.7f, 16.2f, 11.2f, 10.85f, 11.2f, 14.8f, 7.7f), brush = brush)
    drawPath(makePath(10.55f, 12.8f, 16.0f, 12.8f, 20.4f, 16.3f, 15.6f, 19.8f, 9.2f, 19.8f, 14.4f, 16.3f), brush = brush)
}

/**
 * Translucent frosted glass folder emblem with an orbital ring and embedded Bekode "B" mark,
 * used as the calm empty state on the sidebar/home view.
 */
@Composable
fun GlassEmptyFolderMark(
    modifier: Modifier = Modifier,
    size: Dp = 156.dp,
) {
    val dark = isLiquidDarkTheme()
    val strokeTop = if (dark) Color.White.copy(alpha = 0.28f) else Color(0xFF4C5D7A).copy(alpha = 0.30f)
    val strokeBottom = if (dark) Color(0xFF7B90C4).copy(alpha = 0.22f) else Color(0xFF3B8CEC).copy(alpha = 0.18f)
    val fillTop = if (dark) Color(0xFF283047).copy(alpha = 0.42f) else Color(0xFFDCE6F7).copy(alpha = 0.60f)
    val fillBottom = if (dark) Color(0xFF0E121D).copy(alpha = 0.62f) else Color(0xFFF3F6FC).copy(alpha = 0.72f)
    val backTab = if (dark) Color(0xFF1E2436).copy(alpha = 0.46f) else Color(0xFFD2DDF2).copy(alpha = 0.56f)
    val orbitColor = if (dark) Color(0xFF6B7BA6).copy(alpha = 0.36f) else Color(0xFF537FC4).copy(alpha = 0.26f)
    val markBrush = if (dark) {
        Brush.verticalGradient(listOf(Color(0xFF8C97B2).copy(alpha = 0.75f), Color(0xFF5F6A86).copy(alpha = 0.58f)))
    } else {
        Brush.verticalGradient(listOf(Color(0xFF4A6FA5).copy(alpha = 0.72f), Color(0xFF256BCE).copy(alpha = 0.52f)))
    }

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height

        // Back half of the tilted orbital ring.
        rotate(degrees = -18f, pivot = Offset(w * 0.5f, h * 0.52f)) {
            drawOval(
                brush = Brush.horizontalGradient(
                    listOf(orbitColor.copy(alpha = 0.08f), orbitColor, orbitColor.copy(alpha = 0.24f))
                ),
                topLeft = Offset(w * 0.04f, h * 0.34f),
                size = Size(w * 0.92f, h * 0.36f),
                style = Stroke(width = 1.2.dp.toPx()),
            )
            // Soft halo fill inside the ellipse.
            drawOval(
                brush = Brush.radialGradient(
                    listOf(orbitColor.copy(alpha = 0.14f), Color.Transparent),
                    center = Offset(w * 0.5f, h * 0.52f),
                    radius = w * 0.46f,
                ),
                topLeft = Offset(w * 0.04f, h * 0.34f),
                size = Size(w * 0.92f, h * 0.36f),
            )
        }

        // Folder rear sheet with tab.
        val backPath = Path().apply {
            val l = w * 0.23f
            val r = w * 0.73f
            val t = h * 0.27f
            val b = h * 0.74f
            val cr = w * 0.055f
            moveTo(l, t + cr)
            quadraticTo(l, t, l + cr, t)
            lineTo(l + w * 0.14f, t)
            lineTo(l + w * 0.20f, t + h * 0.06f)
            lineTo(r - cr, t + h * 0.06f)
            quadraticTo(r, t + h * 0.06f, r, t + h * 0.06f + cr)
            lineTo(r, b - cr)
            quadraticTo(r, b, r - cr, b)
            lineTo(l + cr, b)
            quadraticTo(l, b, l, b - cr)
            close()
        }
        drawPath(backPath, color = backTab)
        drawPath(
            backPath,
            brush = Brush.verticalGradient(listOf(strokeTop.copy(alpha = 0.7f), strokeBottom.copy(alpha = 0.4f))),
            style = Stroke(width = 1.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )

        // Front translucent glass folder plate, slightly tilted forward for depth.
        val frontPath = Path().apply {
            val l = w * 0.25f
            val r = w * 0.78f
            val t = h * 0.36f
            val b = h * 0.77f
            val cr = w * 0.06f
            moveTo(l, t + cr)
            quadraticTo(l, t, l + cr, t)
            lineTo(r - cr, t + h * 0.025f)
            quadraticTo(r, t + h * 0.025f, r, t + h * 0.025f + cr)
            lineTo(r, b - cr)
            quadraticTo(r, b, r - cr, b)
            lineTo(l + cr, b - h * 0.025f)
            quadraticTo(l, b - h * 0.025f, l, b - h * 0.025f - cr)
            close()
        }
        drawPath(
            frontPath,
            brush = Brush.verticalGradient(listOf(fillTop, fillBottom), startY = h * 0.36f, endY = h * 0.78f),
        )
        drawPath(
            frontPath,
            brush = Brush.linearGradient(
                listOf(strokeTop, strokeBottom),
                start = Offset(w * 0.25f, h * 0.36f),
                end = Offset(w * 0.78f, h * 0.77f),
            ),
            style = Stroke(width = 1.25.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )

        // Embedded Bekode "B" mark centered inside the frosted front sheet.
        val markSize = Size(w * 0.22f, h * 0.22f)
        drawBekodeMark(
            topLeft = Offset(w * 0.415f, h * 0.46f),
            boxSize = markSize,
            brush = markBrush,
        )
    }
}
