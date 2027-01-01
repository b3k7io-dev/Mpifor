package com.bekode.app.ui.components

import android.graphics.RuntimeShader
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.PermMedia
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.PermMedia
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.bekode.app.R
import com.bekode.app.ui.theme.MpiforColors
import com.bekode.app.ui.theme.MpiforRadii
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

val LocalHazeState = compositionLocalOf<HazeState?> { null }
val LocalReduceEffects = compositionLocalOf { false }

enum class MainTab(
    val route: String,
    val labelRes: Int,
    val iconOutlined: ImageVector,
    val iconFilled: ImageVector,
) {
    PROJECTS("projects", R.string.nav_projects, Icons.Outlined.Folder, Icons.Rounded.Folder),
    TEMPLATES("templates", R.string.nav_templates, Icons.Outlined.Dashboard, Icons.Rounded.Dashboard),
    ASSETS("assets", R.string.nav_assets, Icons.Outlined.PermMedia, Icons.Rounded.PermMedia),
    SETTINGS("settings", R.string.nav_settings, Icons.Outlined.Settings, Icons.Rounded.Settings),
}

fun shouldReduceMotion(context: android.content.Context, trimMemoryLow: Boolean): Boolean {
    if (trimMemoryLow) return true
    val power = context.getSystemService(PowerManager::class.java)
    if (power?.isPowerSaveMode == true) return true
    val scale = runCatching {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    }.getOrDefault(1f)
    return scale == 0f
}

/**
 * Live soft Antigravity blue ambient gradient backdrop feeding Haze Liquid Glass blur.
 * Slow 16s GPU drift automatically pauses in Power Save Mode, reduced-motion, or low-RAM trim.
 */
@Composable
fun MpiforBackdrop(
    reduceEffects: Boolean = false,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val context = LocalContext.current
    val calmMode = remember(reduceEffects) { shouldReduceMotion(context, reduceEffects) }
    val hazeState = remember { HazeState() }

    val phase = if (!calmMode) {
        val infinite = rememberInfiniteTransition(label = "antigravityDrift")
        val p by infinite.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 16_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "driftPhase",
        )
        p
    } else 0.7f

    CompositionLocalProvider(
        LocalHazeState provides hazeState,
        LocalReduceEffects provides calmMode,
    ) {
        Box(modifier = modifier.fillMaxSize()) {
            // Haze source layer: soft Antigravity blue gradient + 3 breathing radial glows
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .hazeSource(state = hazeState)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(MpiforColors.DeepBase, MpiforColors.StudioNavy, MpiforColors.DeepBase),
                        )
                    )
                    .drawBehind {
                        val w = size.width
                        val h = size.height

                        // Primary upper-right Antigravity blue glow (16% alpha)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(MpiforColors.AntigravityBlue.copy(alpha = 0.17f), Color.Transparent),
                                center = Offset(
                                    x = w * (0.78f + 0.08f * cos(phase)),
                                    y = h * (0.16f + 0.05f * sin(phase)),
                                ),
                                radius = w * 0.92f,
                            ),
                        )
                        // Soft deep cobalt mid-left glow (15% alpha)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(MpiforColors.AntigravityGlow.copy(alpha = 0.16f), Color.Transparent),
                                center = Offset(
                                    x = w * (0.16f + 0.07f * sin(phase * 0.85f)),
                                    y = h * (0.50f + 0.06f * cos(phase * 0.7f)),
                                ),
                                radius = w * 0.86f,
                            ),
                        )
                        // Subtle lower sky-blue atmospheric mist (9% alpha)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(MpiforColors.SkyAmbient.copy(alpha = 0.09f), Color.Transparent),
                                center = Offset(
                                    x = w * (0.52f + 0.09f * cos(phase * 0.6f + 1.4f)),
                                    y = h * (0.86f + 0.04f * sin(phase * 0.6f)),
                                ),
                                radius = w * 0.85f,
                            ),
                        )
                    },
            )
            content()
        }
    }
}

/**
 * Lightweight real Liquid Glass card using Haze hardware blur on Android 12+
 * with soft translucent fallback + faint top specular sheen on older devices.
 * No heavy flat borders: selective 0.5.dp hairline ONLY when [selected] or [focused].
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = MpiforRadii.Card,
    nested: Boolean = false,
    selected: Boolean = false,
    focused: Boolean = false,
    blurEnabled: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    val hazeState = LocalHazeState.current
    val reduceEffects = LocalReduceEffects.current
    val useHaze = blurEnabled && !reduceEffects && hazeState != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val baseFill = if (nested) MpiforColors.GlassNested else MpiforColors.GlassPanel
    val hazeStyle = remember(nested) {
        HazeStyle(
            backgroundColor = if (nested) Color(0x38121C30) else MpiforColors.GlassPanel,
            tint = HazeTint(Color(0x142B7FFF)),
            blurRadius = if (nested) 12.dp else 22.dp,
            noiseFactor = 0.015f,
        )
    }

    Box(
        modifier = modifier
            .then(
                if (!nested) Modifier.shadow(elevation = 10.dp, shape = shape, ambientColor = Color(0x40000818), spotColor = Color(0x40000818))
                else Modifier
            )
            .clip(shape)
            .then(
                if (useHaze) {
                    Modifier.hazeEffect(state = hazeState, style = hazeStyle)
                } else {
                    Modifier.background(baseFill)
                }
            )
            .background(
                Brush.verticalGradient(
                    colors = listOf(MpiforColors.GlassSheenTop, Color.Transparent, Color(0x05000000)),
                )
            )
            .then(
                if (selected || focused) {
                    Modifier.border(
                        width = 0.5.dp,
                        color = if (focused) MpiforColors.FocusedHairline else MpiforColors.SelectedHairline,
                        shape = shape,
                    )
                } else Modifier
            ),
        content = content,
    )
}

/**
 * Press feedback spring modifier (scale 0.97f with unified soft damping).
 */
fun Modifier.mpiforPressScale(interactionSource: MutableInteractionSource): Modifier = composed {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
        label = "pressScale",
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Animated blue gradient running border beam for active AI work.
 * Uses a lightweight AGSL RuntimeShader on Android 13+ (API 33+) and Canvas sweep fallback below.
 */
private const val BORDER_BEAM_AGSL = """
uniform float2 uResolution;
uniform float uTime;
uniform half4 uColorA;
uniform half4 uColorB;

half4 main(float2 fragCoord) {
    float2 center = uResolution * 0.5;
    float2 d = fragCoord - center;
    float angle = atan(d.y, d.x);
    float norm = (angle + 3.14159265) / 6.28318530;
    float wave = fract(norm - uTime);
    float beam = smoothstep(0.62, 0.98, wave) * (1.0 - smoothstep(0.98, 1.0, wave));
    float soft = smoothstep(0.45, 0.95, wave) * 0.45;
    half4 col = mix(uColorA, uColorB, smoothstep(0.6, 1.0, wave));
    float alpha = clamp(beam + soft, 0.0, 1.0);
    return half4(col.rgb * alpha, alpha);
}
"""

fun Modifier.agentBorderBeam(
    active: Boolean,
    cornerRadius: Dp = MpiforRadii.Card,
    strokeWidth: Dp = 1.6.dp,
): Modifier = composed {
    val reduceEffects = LocalReduceEffects.current
    val intensity by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = tween(280),
        label = "beamAlpha",
    )
    if (intensity <= 0.01f) return@composed this

    val t = if (!reduceEffects && active) {
        val infinite = rememberInfiniteTransition(label = "beamLoop")
        val p by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
            label = "beamProgress",
        )
        p
    } else 0.25f

    this.drawWithCache {
        val radiusPx = cornerRadius.toPx()
        val strokePx = strokeWidth.toPx()
        val shader = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(BORDER_BEAM_AGSL) }.getOrNull()
        } else null

        onDrawWithContent {
            drawContent()
            val brush = if (shader != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                shader.setFloatUniform("uResolution", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
                shader.setFloatUniform("uTime", t)
                shader.setColorUniform("uColorA", android.graphics.Color.argb((220 * intensity).toInt(), 43, 127, 255))
                shader.setColorUniform("uColorB", android.graphics.Color.argb((255 * intensity).toInt(), 86, 163, 255))
                ShaderBrush(shader)
            } else {
                Brush.sweepGradient(
                    colorStops = arrayOf(
                        0.0f to Color.Transparent,
                        (0.4f + t * 0.5f).coerceAtMost(0.95f) to MpiforColors.AntigravityBlue.copy(alpha = 0.85f * intensity),
                        (0.55f + t * 0.45f).coerceAtMost(0.99f) to MpiforColors.SkyAccent.copy(alpha = 0.95f * intensity),
                        1.0f to Color.Transparent,
                    ),
                    center = Offset(size.width / 2f, size.height / 2f),
                )
            }
            drawRoundRect(
                brush = brush,
                cornerRadius = CornerRadius(radiusPx, radiusPx),
                style = Stroke(width = strokePx),
            )
        }
    }
}

/**
 * Lightweight shimmer placeholder for loading preview, transcription, or style analysis.
 */
@Composable
fun ShimmerBox(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = MpiforRadii.Control,
) {
    val reduceEffects = LocalReduceEffects.current
    val shift = if (!reduceEffects) {
        val infinite = rememberInfiniteTransition(label = "shimmer")
        val s by infinite.animateFloat(
            initialValue = -0.5f,
            targetValue = 1.5f,
            animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart),
            label = "shimmerShift",
        )
        s
    } else 0.5f

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0x14FFFFFF),
                        Color(0x2E56A3FF),
                        Color(0x14FFFFFF),
                    ),
                    start = Offset(shift * 600f - 200f, 0f),
                    end = Offset(shift * 600f + 200f, 180f),
                )
            )
    )
}

/**
 * Real white Mpifor brand mark loaded from `logo_final_pack.zip`.
 */
@Composable
fun MpiforLogoBadge(size: Dp = 30.dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_mpifor_logo),
            contentDescription = stringResource(R.string.app_name),
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
fun ModelStatusPill(
    label: String,
    dotColor: Color = MpiforColors.SkyAccent,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(MpiforRadii.Pill)
    val interaction = remember { MutableInteractionSource() }
    GlassCard(
        cornerRadius = MpiforRadii.Pill,
        nested = true,
        selected = false,
        modifier = modifier
            .height(48.dp)
            .mpiforPressScale(interaction)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interaction,
                        indication = null,
                        onClick = onClick,
                    )
                } else Modifier
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth(1f)
                .clip(shape)
                .padding(horizontal = 14.dp)
                .align(Alignment.Center),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MpiforColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun FloatingBottomNav(
    activeTab: MainTab,
    onSelect: (MainTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        GlassCard(
            cornerRadius = MpiforRadii.Pill,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MainTab.entries.forEach { tab ->
                    val selected = tab == activeTab
                    val interaction = remember { MutableInteractionSource() }
                    val bgColor by animateColorAsState(
                        targetValue = if (selected) MpiforColors.AntigravityBlue.copy(alpha = 0.22f) else Color.Transparent,
                        animationSpec = tween(180),
                        label = "navBg",
                    )
                    val contentColor by animateColorAsState(
                        targetValue = if (selected) MpiforColors.SkyAccent else MpiforColors.TextSecondary,
                        animationSpec = tween(180),
                        label = "navContent",
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .mpiforPressScale(interaction)
                            .clip(RoundedCornerShape(MpiforRadii.Pill))
                            .background(bgColor)
                            .then(
                                if (selected) Modifier.border(0.5.dp, MpiforColors.SelectedHairline, RoundedCornerShape(MpiforRadii.Pill))
                                else Modifier
                            )
                            .clickable(
                                interactionSource = interaction,
                                indication = null,
                                onClick = { onSelect(tab) },
                            )
                            .testTag("nav_${tab.route}"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = if (selected) tab.iconFilled else tab.iconOutlined,
                            contentDescription = stringResource(tab.labelRes),
                            tint = contentColor,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = stringResource(tab.labelRes),
                            style = MaterialTheme.typography.labelSmall,
                            color = contentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun GlassPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true,
) {
    val shape = RoundedCornerShape(MpiforRadii.Pill)
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .height(48.dp)
            .mpiforPressScale(interaction)
            .clip(shape)
            .background(
                if (enabled) {
                    Brush.horizontalGradient(listOf(MpiforColors.AntigravityBlue, MpiforColors.SkyAccent))
                } else {
                    Brush.horizontalGradient(listOf(Color(0x28FFFFFF), Color(0x28FFFFFF)))
                }
            )
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = if (enabled) MpiforColors.DeepBase else MpiforColors.TextMuted,
                    modifier = Modifier.size(18.dp),
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = if (enabled) MpiforColors.DeepBase else MpiforColors.TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

fun formatTimecode(seconds: Double, showTenths: Boolean = false): String {
    val safe = seconds.coerceAtLeast(0.0)
    val mins = (safe / 60).toInt()
    val secs = (safe % 60).toInt()
    return if (showTenths) {
        val tenths = ((safe - safe.toInt()) * 10).toInt()
        String.format(Locale.US, "%02d:%02d.%d", mins, secs, tenths)
    } else {
        String.format(Locale.US, "%02d:%02d", mins, secs)
    }
}
