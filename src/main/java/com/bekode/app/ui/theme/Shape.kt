package com.bekode.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/**
 * Balanced Antigravity corner-radius scale:
 * - extraSmall: 6.dp (inline code chips, micro badges)
 * - small: 10.dp (compact buttons, inputs, icon tiles)
 * - medium: 14.dp (code blocks, diffs, inline cards)
 * - large: 18.dp (grouped settings cards, dialogs, bubbles)
 * - extraLarge: 24.dp (floating composer pill, bottom sheets)
 */
val HarnessShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)
