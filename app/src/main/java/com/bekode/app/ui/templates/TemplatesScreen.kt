package com.bekode.app.ui.templates

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bekode.app.R
import com.bekode.app.core.StylePreset
import com.bekode.app.plugins.InstallState
import com.bekode.app.plugins.PluginId
import com.bekode.app.skills.LoadedSkill
import com.bekode.app.skills.SkillSource
import com.bekode.app.ui.components.GlassCard
import com.bekode.app.ui.components.GlassPrimaryButton
import com.bekode.app.ui.components.ModelStatusPill
import com.bekode.app.ui.components.MpiforLogoBadge
import com.bekode.app.ui.theme.MpiforColors
import com.bekode.app.ui.theme.MpiforRadii
import com.bekode.app.ui.theme.MpiforSpacing

@Composable
fun TemplatesScreen(
    styles: List<StylePreset>,
    loadedSkills: List<LoadedSkill>,
    pluginStates: Map<String, InstallState>,
    activeModelLabel: String,
    modelConfigured: Boolean,
    onOpenCloneModal: () -> Unit,
    onApplyStyle: (StylePreset) -> Unit,
    onDeleteStyle: (StylePreset) -> Unit,
    onInstallPlugin: (PluginId) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val builtInSkills = loadedSkills.filter { it.source == SkillSource.BUNDLED }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = MpiforSpacing.Outer),
        contentPadding = PaddingValues(top = 12.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(MpiforSpacing.Section),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MpiforLogoBadge(size = 28.dp)
                    Text(
                        text = stringResource(R.string.nav_templates),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MpiforColors.TextPrimary,
                    )
                }
                ModelStatusPill(
                    label = activeModelLabel,
                    dotColor = if (modelConfigured) MpiforColors.SkyAccent else MpiforColors.Warning,
                    onClick = onOpenSettings,
                )
            }
        }

        // Clone a Style Hero card
        item {
            GlassCard(
                cornerRadius = MpiforRadii.Card,
                selected = true,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(MpiforSpacing.CardPad),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(MpiforColors.AntigravityBlue.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoFixHigh,
                                contentDescription = null,
                                tint = MpiforColors.SkyAccent,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.templates_clone_hero_title),
                                style = MaterialTheme.typography.titleLarge,
                                color = MpiforColors.TextPrimary,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.templates_clone_hero_desc),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MpiforColors.TextSecondary,
                            )
                        }
                    }

                    GlassPrimaryButton(
                        text = stringResource(R.string.templates_clone_cta),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("open_clone_style_button"),
                        onClick = onOpenCloneModal,
                    )
                }
            }
        }

        // Installed / Available Skills & Plugins (honest status from disk)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.templates_skills_section),
                    style = MaterialTheme.typography.titleLarge,
                    color = MpiforColors.TextPrimary,
                )
                GlassCard(
                    cornerRadius = MpiforRadii.Card,
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateContentSize(),
                ) {
                    Column(
                        modifier = Modifier.padding(MpiforSpacing.CardPad),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        PluginId.entries.forEach { plugin ->
                            val state = pluginStates[plugin.id] ?: InstallState.NotInstalled
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "@${plugin.id}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MpiforColors.TextPrimary,
                                    )
                                    Text(
                                        text = plugin.repoLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MpiforColors.TextSecondary,
                                    )
                                }
                                when (state) {
                                    is InstallState.Installed -> Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = stringResource(R.string.plugin_status_installed),
                                        tint = MpiforColors.Success,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    is InstallState.Downloading, InstallState.Extracting -> CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                        color = MpiforColors.SkyAccent,
                                    )
                                    else -> Box(
                                        modifier = Modifier
                                            .height(40.dp)
                                            .clip(RoundedCornerShape(MpiforRadii.Pill))
                                            .background(MpiforColors.AntigravityBlue.copy(alpha = 0.20f))
                                            .clickable { onInstallPlugin(plugin) }
                                            .padding(horizontal = 14.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Download,
                                                contentDescription = null,
                                                tint = MpiforColors.SkyAccent,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Text(
                                                text = stringResource(R.string.plugin_action_install),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MpiforColors.SkyAccent,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        builtInSkills.forEach { sk ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "@${sk.name}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MpiforColors.TextPrimary,
                                    )
                                    if (sk.description.isNotBlank()) {
                                        Text(
                                            text = sk.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MpiforColors.TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                Text(
                                    text = stringResource(R.string.skill_source_bundled),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MpiforColors.SkyAccent,
                                )
                            }
                        }
                    }
                }
            }
        }

        // User-saved styles from skills/user/ + Room
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.templates_my_styles),
                    style = MaterialTheme.typography.titleLarge,
                    color = MpiforColors.TextPrimary,
                )
                Text(
                    text = stringResource(R.string.templates_saved_count, styles.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MpiforColors.TextSecondary,
                )
            }
        }

        if (styles.isEmpty()) {
            item {
                GlassCard(cornerRadius = MpiforRadii.Card, modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = stringResource(R.string.templates_empty_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MpiforColors.TextPrimary,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.templates_empty_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MpiforColors.TextSecondary,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        } else {
            items(styles, key = { it.id }) { style ->
                StylePresetCard(
                    style = style,
                    onApply = { onApplyStyle(style) },
                    onDelete = { onDeleteStyle(style) },
                )
            }
        }
    }
}

@Composable
private fun StylePresetCard(
    style: StylePreset,
    onApply: () -> Unit,
    onDelete: () -> Unit,
) {
    GlassCard(
        cornerRadius = MpiforRadii.Card,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(MpiforSpacing.CardPad),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = style.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MpiforColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (style.subtitle.isNotBlank()) {
                        Text(
                            text = style.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MpiforColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .height(40.dp)
                            .clip(RoundedCornerShape(MpiforRadii.Pill))
                            .background(MpiforColors.AntigravityBlue.copy(alpha = 0.22f))
                            .clickable(onClick = onApply)
                            .padding(horizontal = 16.dp)
                            .testTag("apply_style_${style.id}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.action_apply),
                            style = MaterialTheme.typography.labelLarge,
                            color = MpiforColors.SkyAccent,
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.action_delete),
                            tint = MpiforColors.TextMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            if (style.paletteHex.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(MpiforRadii.Pill)),
                ) {
                    style.paletteHex.forEach { hex ->
                        val parsedColor = runCatching { Color(android.graphics.Color.parseColor(hex)) }
                            .getOrDefault(MpiforColors.AntigravityBlue)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .background(parsedColor)
                        )
                    }
                }
            }
        }
    }
}
