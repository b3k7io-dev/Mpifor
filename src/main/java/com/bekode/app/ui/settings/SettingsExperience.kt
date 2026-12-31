package com.bekode.app.ui.settings

import androidx.annotation.StringRes
import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.bekode.app.ui.theme.expressiveSpatialSpec
import com.bekode.app.ui.theme.expressiveDefaultSpatialSpec
import com.bekode.app.ui.theme.expressiveEffectsSpec

@Composable
internal fun SettingsFeatureRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit,
    expanded: Boolean? = null, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val stateLabel = stringResource(if (expanded == true) com.bekode.app.R.string.settings_disclosure_expanded else com.bekode.app.R.string.settings_disclosure_collapsed)
    val rotation by animateFloatAsState(if (expanded == true) 180f else 0f, androidx.compose.animation.core.tween(150), label = "Settings disclosure")
    Surface(onClick = onClick, interactionSource = interaction, color = MaterialTheme.colorScheme.surfaceContainer,
        border = settingsPanelBorder(),
        shape = RoundedCornerShape(SettingsOuterCorner), modifier = modifier.fillMaxWidth()
            .semantics { if (expanded != null) stateDescription = stateLabel }) {
        Row(Modifier.heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SettingsIconBadge(icon, SettingsTone.PRIMARY, 32.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(title, style = MaterialTheme.typography.bodyMedium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(if (expanded == null) Icons.Rounded.ChevronRight else Icons.Rounded.ExpandMore, null,
                Modifier.size(18.dp).graphicsLayer { rotationZ = rotation }, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun SettingsDisclosure(icon: ImageVector, title: String, subtitle: String, anchors: Set<Int> = emptySet(),
    initiallyExpanded: Boolean = false, forceExpanded: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    var expanded by rememberSaveable(title) { mutableStateOf(initiallyExpanded) }
    val highlight = LocalSettingsHighlight.current
    val revealed = settingsRevealed(title)
    LaunchedEffect(highlight, forceExpanded, revealed) { if (forceExpanded || revealed || highlight in anchors) expanded = true }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SettingsAnchor(title) { SettingsFeatureRow(icon, title, subtitle, { expanded = !expanded }, expanded) }
        AnimatedVisibility(expanded, enter = fadeIn(expressiveEffectsSpec()) + expandVertically(expressiveDefaultSpatialSpec()),
            exit = fadeOut(expressiveEffectsSpec()) + shrinkVertically(expressiveSpatialSpec())) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
        }
    }
}

@Composable
internal fun SettingsGroupHeading(@StringRes title: Int) {
    SettingsSectionLabel(stringResource(title), Modifier.settingsAnchor(title))
}
