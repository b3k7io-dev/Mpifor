package com.bekode.app.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The Bekode brand mark: a weightless, forward-leaning "B" built from a tapered
 * ascending keel and two floating airfoil chevrons (`>>`), inspired by modern
 * levitating geometry without copying any third-party arch.
 *
 * Geometry mirrors `res/drawable/ic_launcher_monochrome.xml` scaled to a 24dp viewport.
 * Filled (not stroked), crisp from 14dp status glyphs to 76dp hero emblems.
 */
val PromptMark: ImageVector = ImageVector.Builder(
    name = "PromptMark",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).apply {
    path(fill = SolidColor(Color.Black)) {
        // Left ascending keel
        moveTo(4.0f, 19.8f)
        lineTo(7.4f, 19.8f)
        lineTo(10.4f, 4.2f)
        lineTo(7.0f, 4.2f)
        close()
    }
    path(fill = SolidColor(Color.Black)) {
        // Upper floating airfoil wing
        moveTo(12.2f, 4.2f)
        lineTo(16.8f, 4.2f)
        lineTo(20.6f, 7.7f)
        lineTo(16.2f, 11.2f)
        lineTo(10.85f, 11.2f)
        lineTo(14.8f, 7.7f)
        close()
    }
    path(fill = SolidColor(Color.Black)) {
        // Lower floating airfoil wing
        moveTo(10.55f, 12.8f)
        lineTo(16.0f, 12.8f)
        lineTo(20.4f, 16.3f)
        lineTo(15.6f, 19.8f)
        lineTo(9.2f, 19.8f)
        lineTo(14.4f, 16.3f)
        close()
    }
}.build()

/**
 * Brand tile for Bekode: luminous ice-to-blue gradient mark floating on a deep
 * obsidian rounded tile with a subtle cool hairline edge.
 */
@Composable
fun HarnessMark(
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(size * 0.28f)
    val accent = MaterialTheme.colorScheme.primary
    val bgBrush = Brush.linearGradient(
        colors = listOf(Color(0xFF141B29), Color(0xFF0A0D14)),
        start = Offset.Zero,
        end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY),
    )
    val glyphBrush = Brush.linearGradient(
        colors = listOf(Color(0xFFEAF3FF), Color(0xFF72B4FF), accent),
        start = Offset(0f, 0f),
        end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY),
    )
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(bgBrush, shape)
            .border(1.dp, accent.copy(alpha = 0.28f), shape),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(size * 0.66f)) {
            val sx = this.size.width / 24f
            val sy = this.size.height / 24f
            fun p(vararg pts: Float) = Path().apply {
                moveTo(pts[0] * sx, pts[1] * sy)
                var i = 2
                while (i < pts.size) {
                    lineTo(pts[i] * sx, pts[i + 1] * sy)
                    i += 2
                }
                close()
            }
            drawPath(p(4.0f, 19.8f, 7.4f, 19.8f, 10.4f, 4.2f, 7.0f, 4.2f), brush = glyphBrush)
            drawPath(p(12.2f, 4.2f, 16.8f, 4.2f, 20.6f, 7.7f, 16.2f, 11.2f, 10.85f, 11.2f, 14.8f, 7.7f), brush = glyphBrush)
            drawPath(p(10.55f, 12.8f, 16.0f, 12.8f, 20.4f, 16.3f, 15.6f, 19.8f, 9.2f, 19.8f, 14.4f, 16.3f), brush = glyphBrush)
        }
    }
}
