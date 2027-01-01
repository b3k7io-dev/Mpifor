package com.bekode.app.ui.components

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.bekode.app.ui.theme.MpiforColors
import kotlinx.coroutines.delay

/**
 * Lightweight native Compose one-shot entry animation (1.8s) faithful to `logo_animated_square.svg`:
 * 1) Frosted video player card appears with filling progress bar + sliding scrub-thumb
 * 2) Player card shrinks/fades while Play arrow glides into final position
 * 3) Four segments of `M` (m-left-stem, m-left-chev, m-right-arm, m-right-stem) assemble smoothly
 * 4) Entire overlay fades & gently scales into Projects.
 *
 * Automatically skips when system animator duration scale == 0 (reduced motion).
 */
@Composable
fun MpiforSplashOverlay(onFinished: () -> Unit) {
    val context = LocalContext.current
    val reducedMotion = remember {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }

    val progress = remember { Animatable(0f) }
    val exitAlpha = remember { Animatable(1f) }
    val exitScale = remember { Animatable(1f) }

    val leftStemPath = remember { PathParser().parsePathString(MpiforLogoPaths.M_LEFT_STEM).toPath() }
    val leftChevPath = remember { PathParser().parsePathString(MpiforLogoPaths.M_LEFT_CHEV).toPath() }
    val rightArmPath = remember { PathParser().parsePathString(MpiforLogoPaths.M_RIGHT_ARM).toPath() }
    val rightStemPath = remember { PathParser().parsePathString(MpiforLogoPaths.M_RIGHT_STEM).toPath() }
    val playArrowPath = remember { PathParser().parsePathString(MpiforLogoPaths.PLAY_ARROW).toPath() }

    LaunchedEffect(Unit) {
        if (reducedMotion) {
            onFinished()
            return@LaunchedEffect
        }
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 1480, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)),
        )
        delay(120)
        exitScale.animateTo(1.04f, animationSpec = tween(220, easing = FastOutSlowInEasing))
        exitAlpha.animateTo(0f, animationSpec = tween(240, easing = FastOutSlowInEasing))
        onFinished()
    }

    val ease = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
    val t = progress.value

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = exitAlpha.value
                scaleX = exitScale.value
                scaleY = exitScale.value
            }
            .background(
                Brush.verticalGradient(
                    colors = listOf(MpiforColors.DeepBase, Color(0xFF071636), MpiforColors.DeepBase),
                )
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(220.dp)) {
            val s = size.width / 1024f
            // Ambient bottom blue radial glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(MpiforColors.AntigravityBlue.copy(alpha = 0.28f), Color.Transparent),
                    center = Offset(size.width * 0.5f, size.height * 0.85f),
                    radius = size.width * 0.65f,
                ),
            )

            scale(scaleX = s, scaleY = s, pivot = Offset.Zero) {
                // Phase 1: minimalist frosted video player card + progress fill + scrub thumb
                val cardAlpha = when {
                    t < 0.14f -> (t / 0.14f)
                    t < 0.44f -> 1f
                    t < 0.66f -> (1f - (t - 0.44f) / 0.22f)
                    else -> 0f
                }.coerceIn(0f, 1f)

                val cardScale = when {
                    t < 0.14f -> 0.94f + 0.06f * ease.transform((t / 0.14f).coerceIn(0f, 1f))
                    t < 0.44f -> 1f
                    else -> 1f - 0.16f * ease.transform(((t - 0.44f) / 0.22f).coerceIn(0f, 1f))
                }

                if (cardAlpha > 0.01f) {
                    scale(scaleX = cardScale, scaleY = cardScale, pivot = Offset(512f, 512f)) {
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.10f * cardAlpha),
                            topLeft = Offset(192f, 324f),
                            size = Size(640f, 376f),
                            cornerRadius = CornerRadius(52f, 52f),
                        )
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.24f * cardAlpha),
                            topLeft = Offset(192f, 324f),
                            size = Size(640f, 376f),
                            cornerRadius = CornerRadius(52f, 52f),
                            style = Stroke(width = 3.5f),
                        )
                        // Track
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.24f * cardAlpha),
                            topLeft = Offset(250f, 654f),
                            size = Size(524f, 10f),
                            cornerRadius = CornerRadius(5f, 5f),
                        )
                        val fillRatio = (0.06f + 0.94f * (t / 0.52f).coerceIn(0f, 1f))
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.92f * cardAlpha),
                            topLeft = Offset(250f, 654f),
                            size = Size(524f * fillRatio, 10f),
                            cornerRadius = CornerRadius(5f, 5f),
                        )
                        val thumbX = 250f + 524f * fillRatio
                        drawCircle(
                            color = Color.White.copy(alpha = cardAlpha),
                            radius = 12f,
                            center = Offset(thumbX, 659f),
                        )
                    }
                }

                // Centered logo coordinate transform (matches SVG: translate(512,512) translate(-518.19,-509.83))
                translate(left = 512f - 518.19f, top = 512f - 509.83f) {
                    // Play arrow glides from player center → logo right slot
                    val playGlide = ease.transform(((t - 0.36f) / 0.36f).coerceIn(0f, 1f))
                    val playAlpha = (t / 0.14f).coerceIn(0f, 1f)
                    val playScale = 0.58f + 0.42f * playGlide
                    val playTx = -192.3f * (1f - playGlide)
                    val playTy = -10f * (1f - playGlide)
                    drawLogoSegment(playArrowPath, playTx, playTy, playScale, playAlpha, Offset(710.5f, 511.6f))

                    // 4 staggered M segments
                    val s1 = ease.transform(((t - 0.42f) / 0.34f).coerceIn(0f, 1f))
                    drawLogoSegment(leftStemPath, -58f * (1f - s1), 48f * (1f - s1), 0.72f + 0.28f * s1, s1, Offset(279f, 555f))

                    val s2 = ease.transform(((t - 0.48f) / 0.34f).coerceIn(0f, 1f))
                    drawLogoSegment(leftChevPath, -40f * (1f - s2), -48f * (1f - s2), 0.74f + 0.26f * s2, s2, Offset(360f, 477f))

                    val s3 = ease.transform(((t - 0.54f) / 0.34f).coerceIn(0f, 1f))
                    drawLogoSegment(rightArmPath, 16f * (1f - s3), -50f * (1f - s3), 0.74f + 0.26f * s3, s3, Offset(519f, 431f))

                    val s4 = ease.transform(((t - 0.60f) / 0.34f).coerceIn(0f, 1f))
                    drawLogoSegment(rightStemPath, 28f * (1f - s4), 48f * (1f - s4), 0.74f + 0.26f * s4, s4, Offset(566f, 555f))
                }
            }
        }
    }
}

private fun DrawScope.drawLogoSegment(
    path: Path,
    tx: Float,
    ty: Float,
    segScale: Float,
    alpha: Float,
    pivot: Offset,
) {
    if (alpha <= 0.01f) return
    translate(left = tx, top = ty) {
        scale(scaleX = segScale, scaleY = segScale, pivot = pivot) {
            drawPath(path = path, color = Color.White.copy(alpha = alpha.coerceIn(0f, 1f)))
        }
    }
}
