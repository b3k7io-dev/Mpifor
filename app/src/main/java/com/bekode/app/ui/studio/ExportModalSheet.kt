package com.bekode.app.ui.studio

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.bekode.app.R
import com.bekode.app.core.RenderEngineMode
import com.bekode.app.core.RenderPreset
import com.bekode.app.core.RenderProgress
import com.bekode.app.core.VideoProject
import com.bekode.app.engine.CloudRenderTemplates
import com.bekode.app.engine.ProjectBundleType
import com.bekode.app.ui.components.GlassCard
import com.bekode.app.ui.components.GlassPrimaryButton
import com.bekode.app.ui.components.formatTimecode
import com.bekode.app.ui.theme.MpiforColors
import com.bekode.app.ui.theme.MpiforMono
import com.bekode.app.ui.theme.MpiforRadii
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportModalSheet(
    project: VideoProject,
    defaultPreset: RenderPreset,
    renderProgress: RenderProgress,
    hasGitHubPat: Boolean,
    githubRepo: String,
    initialEngineMode: RenderEngineMode = RenderEngineMode.ON_DEVICE,
    initialPreset: RenderPreset? = null,
    initialWithGraphics: Boolean = true,
    suggestedZipName: (VideoProject, ProjectBundleType) -> String,
    onStartExport: (RenderPreset, Boolean, RenderEngineMode) -> Unit,
    onExportProjectZip: (Uri, RenderPreset, Boolean, ProjectBundleType) -> Unit,
    onExportColabNotebook: (Uri, RenderPreset, Boolean) -> Unit,
    onPushGitHubWorkflow: (RenderPreset, Boolean) -> Unit,
    onWorkflowCopied: () -> Unit,
    onCancelExport: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val clipboard = LocalClipboardManager.current
    var withGraphics by remember(initialWithGraphics) { mutableStateOf(initialWithGraphics) }
    var preset by remember(initialPreset, defaultPreset) { mutableStateOf(initialPreset ?: defaultPreset) }
    var engineMode by remember(initialEngineMode) { mutableStateOf(initialEngineMode) }
    var pendingBundleType by remember { mutableStateOf(ProjectBundleType.PROJECT_ONLY) }

    val sourceFile = remember(project.sourceVideoPath) {
        project.sourceVideoPath?.let { File(it) }?.takeIf { it.exists() }
    }

    val saveZipLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            onExportProjectZip(uri, preset, withGraphics, pendingBundleType)
        }
    }

    val saveNotebookLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            onExportColabNotebook(uri, preset, withGraphics)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MpiforColors.StudioNavy,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .animateContentSize(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.export_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MpiforColors.TextPrimary,
                    )
                    Text(
                        text = "${project.name} · ${formatTimecode(project.durationSec, true)}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = MpiforMono),
                        color = MpiforColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MpiforColors.GlassNested),
                ) {
                    Icon(Icons.Rounded.Close, stringResource(R.string.action_close), tint = MpiforColors.TextSecondary)
                }
            }

            // Real project preview frame
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(98.dp)
                    .height(148.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Brush.verticalGradient(listOf(MpiforColors.SurfaceHigh, MpiforColors.DeepBase))),
                contentAlignment = Alignment.Center,
            ) {
                if (sourceFile != null) {
                    AsyncImage(
                        model = sourceFile,
                        contentDescription = project.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Videocam,
                        contentDescription = null,
                        tint = MpiforColors.TextMuted,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }

            // Original / With Graphics segmented pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(MpiforRadii.Pill))
                    .background(MpiforColors.GlassNested)
                    .padding(4.dp),
            ) {
                ExportSegmentButton(
                    text = stringResource(R.string.export_mode_original),
                    icon = Icons.Rounded.Videocam,
                    selected = !withGraphics,
                    modifier = Modifier.weight(1f),
                    onClick = { withGraphics = false },
                )
                ExportSegmentButton(
                    text = stringResource(R.string.export_mode_graphics),
                    icon = Icons.Rounded.AutoAwesome,
                    selected = withGraphics,
                    modifier = Modifier.weight(1f),
                    onClick = { withGraphics = true },
                )
            }

            Text(
                text = stringResource(R.string.export_res_fps),
                style = MaterialTheme.typography.labelLarge,
                color = MpiforColors.TextPrimary,
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    RenderPreset.FULL_HD_30 to stringResource(R.string.export_preset_1080_30),
                    RenderPreset.FULL_HD_60 to stringResource(R.string.export_preset_1080_60),
                    RenderPreset.DRAFT_720 to stringResource(R.string.export_preset_720),
                ).forEach { (p, label) ->
                    val selected = p == preset
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .clip(RoundedCornerShape(MpiforRadii.Control))
                            .background(if (selected) MpiforColors.AntigravityBlue.copy(alpha = 0.24f) else MpiforColors.GlassNested)
                            .then(
                                if (selected) Modifier.border(0.5.dp, MpiforColors.SelectedHairline, RoundedCornerShape(MpiforRadii.Control))
                                else Modifier
                            )
                            .clickable { preset = p },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = MpiforMono),
                            color = if (selected) MpiforColors.SkyAccent else MpiforColors.TextSecondary,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }

            Text(
                text = stringResource(R.string.export_engine_label),
                style = MaterialTheme.typography.labelLarge,
                color = MpiforColors.TextPrimary,
            )
            EngineOptionCard(
                title = stringResource(R.string.export_engine_device),
                subtitle = stringResource(R.string.export_engine_device_desc),
                icon = Icons.Rounded.PhoneAndroid,
                selected = engineMode == RenderEngineMode.ON_DEVICE,
                onClick = { engineMode = RenderEngineMode.ON_DEVICE },
            )
            EngineOptionCard(
                title = stringResource(R.string.export_engine_zip),
                subtitle = stringResource(R.string.export_engine_zip_desc),
                icon = Icons.Rounded.FolderZip,
                selected = engineMode == RenderEngineMode.EXPORT_ZIP,
                onClick = { engineMode = RenderEngineMode.EXPORT_ZIP },
            )
            EngineOptionCard(
                title = stringResource(R.string.export_engine_gh_actions),
                subtitle = stringResource(R.string.export_engine_gh_actions_desc),
                icon = Icons.Rounded.Code,
                selected = engineMode == RenderEngineMode.GITHUB_ACTIONS,
                onClick = { engineMode = RenderEngineMode.GITHUB_ACTIONS },
            )
            EngineOptionCard(
                title = stringResource(R.string.export_engine_colab),
                subtitle = stringResource(R.string.export_engine_colab_desc),
                icon = Icons.Rounded.Science,
                selected = engineMode == RenderEngineMode.GOOGLE_COLAB,
                onClick = { engineMode = RenderEngineMode.GOOGLE_COLAB },
            )
            EngineOptionCard(
                title = stringResource(R.string.export_engine_remote),
                subtitle = stringResource(R.string.export_engine_remote_desc),
                icon = Icons.Rounded.CloudUpload,
                selected = engineMode == RenderEngineMode.REMOTE_PRODUCER,
                onClick = { engineMode = RenderEngineMode.REMOTE_PRODUCER },
            )

            // Context helper card for GitHub Actions / Google Colab
            when (engineMode) {
                RenderEngineMode.GITHUB_ACTIONS -> {
                    GlassCard(cornerRadius = MpiforRadii.Control, nested = true, blurEnabled = false, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = stringResource(R.string.export_gh_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MpiforColors.TextSecondary,
                            )
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SecondaryActionPill(
                                    text = stringResource(R.string.export_gh_copy_yaml),
                                    icon = Icons.Rounded.ContentCopy,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    val yaml = CloudRenderTemplates.generateGitHubActionsWorkflow(project, preset, withGraphics)
                                    clipboard.setText(AnnotatedString(yaml))
                                    onWorkflowCopied()
                                }
                                if (hasGitHubPat && githubRepo.isNotBlank()) {
                                    SecondaryActionPill(
                                        text = stringResource(R.string.export_gh_push_btn),
                                        icon = Icons.Rounded.CloudUpload,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        onPushGitHubWorkflow(preset, withGraphics)
                                    }
                                }
                            }
                            if (!hasGitHubPat || githubRepo.isBlank()) {
                                Text(
                                    text = stringResource(R.string.export_gh_pat_optional),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MpiforColors.TextMuted,
                                )
                            }
                        }
                    }
                }
                RenderEngineMode.GOOGLE_COLAB -> {
                    GlassCard(cornerRadius = MpiforRadii.Control, nested = true, blurEnabled = false, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = stringResource(R.string.export_colab_steps_title),
                                style = MaterialTheme.typography.labelLarge,
                                color = MpiforColors.SkyAccent,
                            )
                            Text(stringResource(R.string.export_colab_step_1), style = MaterialTheme.typography.bodySmall, color = MpiforColors.TextSecondary)
                            Text(stringResource(R.string.export_colab_step_2), style = MaterialTheme.typography.bodySmall, color = MpiforColors.TextSecondary)
                            Text(stringResource(R.string.export_colab_step_3), style = MaterialTheme.typography.bodySmall, color = MpiforColors.TextSecondary)
                            Spacer(Modifier.height(2.dp))
                            SecondaryActionPill(
                                text = stringResource(R.string.export_colab_save_ipynb),
                                icon = Icons.Rounded.Science,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                saveNotebookLauncher.launch("render_mpifor.ipynb")
                            }
                        }
                    }
                }
                else -> Unit
            }

            if (renderProgress.isRunning) {
                GlassCard(cornerRadius = MpiforRadii.Control, nested = true, blurEnabled = false, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LinearProgressIndicator(
                            progress = { (renderProgress.percent / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(MpiforRadii.Pill)),
                            color = MpiforColors.AntigravityBlue,
                            trackColor = MpiforColors.SurfaceHigh,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = renderProgress.statusText.ifBlank {
                                    stringResource(
                                        R.string.export_progress,
                                        renderProgress.currentFrame,
                                        renderProgress.totalFrames,
                                        renderProgress.percent,
                                    )
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MpiforMono),
                                color = MpiforColors.SkyAccent,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            TextButton(onClick = onCancelExport) {
                                Text(stringResource(R.string.action_cancel), color = MpiforColors.Error)
                            }
                        }
                    }
                }
            } else if (renderProgress.error != null) {
                Text(
                    text = stringResource(R.string.export_failed, renderProgress.error),
                    style = MaterialTheme.typography.bodySmall,
                    color = MpiforColors.Error,
                )
            } else if (renderProgress.outputPath != null) {
                Text(
                    text = stringResource(R.string.export_completed, renderProgress.outputPath),
                    style = MaterialTheme.typography.bodySmall,
                    color = MpiforColors.Success,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            val ctaText = when (engineMode) {
                RenderEngineMode.ON_DEVICE -> stringResource(R.string.export_cta)
                RenderEngineMode.EXPORT_ZIP -> stringResource(R.string.export_zip_cta)
                RenderEngineMode.GITHUB_ACTIONS -> stringResource(R.string.export_gh_zip_cta)
                RenderEngineMode.GOOGLE_COLAB -> stringResource(R.string.export_colab_zip_cta)
                RenderEngineMode.REMOTE_PRODUCER -> stringResource(R.string.export_cta)
            }
            val ctaIcon = when (engineMode) {
                RenderEngineMode.EXPORT_ZIP -> Icons.Rounded.FolderZip
                RenderEngineMode.GITHUB_ACTIONS -> Icons.Rounded.Code
                RenderEngineMode.GOOGLE_COLAB -> Icons.Rounded.Science
                else -> Icons.Rounded.Bolt
            }

            GlassPrimaryButton(
                text = ctaText,
                leadingIcon = ctaIcon,
                enabled = !renderProgress.isRunning,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("start_export_button"),
                onClick = {
                    when (engineMode) {
                        RenderEngineMode.EXPORT_ZIP -> {
                            pendingBundleType = ProjectBundleType.PROJECT_ONLY
                            saveZipLauncher.launch(suggestedZipName(project, pendingBundleType))
                        }
                        RenderEngineMode.GITHUB_ACTIONS -> {
                            pendingBundleType = ProjectBundleType.WITH_GITHUB_ACTIONS
                            saveZipLauncher.launch(suggestedZipName(project, pendingBundleType))
                        }
                        RenderEngineMode.GOOGLE_COLAB -> {
                            pendingBundleType = ProjectBundleType.WITH_COLAB
                            saveZipLauncher.launch(suggestedZipName(project, pendingBundleType))
                        }
                        else -> onStartExport(preset, withGraphics, engineMode)
                    }
                },
            )
        }
    }
}

@Composable
private fun SecondaryActionPill(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Row(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(MpiforRadii.Pill))
            .background(MpiforColors.AntigravityBlue.copy(alpha = 0.20f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MpiforColors.SkyAccent, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MpiforColors.SkyAccent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ExportSegmentButton(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Row(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(MpiforRadii.Pill))
            .background(
                if (selected) Brush.horizontalGradient(listOf(MpiforColors.AntigravityBlue, MpiforColors.SkyAccent))
                else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
            )
            .clickable(onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) MpiforColors.DeepBase else MpiforColors.TextSecondary,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) MpiforColors.DeepBase else MpiforColors.TextSecondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun EngineOptionCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
) {
    GlassCard(
        cornerRadius = MpiforRadii.Control,
        nested = true,
        selected = selected,
        blurEnabled = false,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MpiforColors.SkyAccent else MpiforColors.TextMuted,
                modifier = Modifier.size(20.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
                    color = MpiforColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MpiforColors.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (selected) MpiforColors.SkyAccent else MpiforColors.TextMuted,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}
