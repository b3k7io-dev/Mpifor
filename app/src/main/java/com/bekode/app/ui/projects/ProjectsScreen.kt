package com.bekode.app.ui.projects

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.bekode.app.R
import com.bekode.app.core.ProjectMode
import com.bekode.app.core.VideoProject
import com.bekode.app.ui.components.GlassCard
import com.bekode.app.ui.components.GlassPrimaryButton
import com.bekode.app.ui.components.ModelStatusPill
import com.bekode.app.ui.components.MpiforLogoBadge
import com.bekode.app.ui.components.formatTimecode
import com.bekode.app.ui.components.mpiforPressScale
import com.bekode.app.ui.theme.MpiforColors
import com.bekode.app.ui.theme.MpiforMono
import com.bekode.app.ui.theme.MpiforRadii
import com.bekode.app.ui.theme.MpiforSpacing
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class)
@Composable
fun ProjectsScreen(
    projects: List<VideoProject>,
    activeModelLabel: String,
    modelConfigured: Boolean,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onOpenProject: (String) -> Unit,
    onExportProject: (VideoProject) -> Unit,
    onCreateProject: (String, ProjectMode, Uri?) -> Unit,
    onDeleteProject: (String) -> Unit,
    onOpenSettings: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var searchFocused by remember { mutableStateOf(false) }
    var showNewDialog by remember { mutableStateOf(false) }

    val filtered = remember(projects, query) {
        if (query.isBlank()) projects
        else projects.filter { it.name.contains(query, ignoreCase = true) || it.mode.name.contains(query, ignoreCase = true) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = MpiforSpacing.Outer),
    ) {
        Spacer(Modifier.height(MpiforSpacing.ItemGap))
        // Brand bar: real white logo mark + honest active model pill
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
                    text = stringResource(R.string.app_name),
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

        Spacer(Modifier.height(MpiforSpacing.Section))

        // Search glass pill + primary + New CTA
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MpiforSpacing.ItemGap),
        ) {
            GlassCard(
                cornerRadius = MpiforRadii.Pill,
                nested = true,
                focused = searchFocused,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MpiforColors.TextMuted,
                        modifier = Modifier.size(18.dp),
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(
                                text = stringResource(R.string.projects_search_hint),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MpiforColors.TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = MpiforColors.TextPrimary),
                            cursorBrush = SolidColor(MpiforColors.SkyAccent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { searchFocused = it.isFocused }
                                .testTag("projects_search_input"),
                        )
                    }
                }
            }

            GlassPrimaryButton(
                text = stringResource(R.string.action_new),
                leadingIcon = Icons.Rounded.Add,
                onClick = { showNewDialog = true },
                modifier = Modifier.testTag("new_project_button"),
            )
        }

        Spacer(Modifier.height(MpiforSpacing.Section))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.projects_title),
                style = MaterialTheme.typography.titleLarge,
                color = MpiforColors.TextPrimary,
            )
            if (projects.isNotEmpty()) {
                Text(
                    text = filtered.size.toString(),
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MpiforMono),
                    color = MpiforColors.TextSecondary,
                )
            }
        }

        Spacer(Modifier.height(MpiforSpacing.ItemGap))

        AnimatedContent(
            targetState = filtered.isEmpty(),
            transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
            label = "projectsEmptyToggle",
        ) { isEmpty ->
            if (isEmpty) {
                GlassCard(
                    cornerRadius = MpiforRadii.Card,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(MpiforColors.AntigravityBlue.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MovieCreation,
                                contentDescription = null,
                                tint = MpiforColors.SkyAccent,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = stringResource(R.string.projects_empty_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MpiforColors.TextPrimary,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.projects_empty_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MpiforColors.TextSecondary,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(20.dp))
                        GlassPrimaryButton(
                            text = stringResource(R.string.action_new_project),
                            leadingIcon = Icons.Rounded.Add,
                            onClick = { showNewDialog = true },
                        )
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    verticalArrangement = Arrangement.spacedBy(MpiforSpacing.ItemGap),
                    horizontalArrangement = Arrangement.spacedBy(MpiforSpacing.ItemGap),
                    contentPadding = PaddingValues(bottom = 112.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(filtered, key = { it.id }) { project ->
                        ProjectGridCard(
                            project = project,
                            sharedTransitionScope = sharedTransitionScope,
                            animatedVisibilityScope = animatedVisibilityScope,
                            onClick = { onOpenProject(project.id) },
                            onExport = { onExportProject(project) },
                            onDelete = { onDeleteProject(project.id) },
                        )
                    }
                }
            }
        }
    }

    if (showNewDialog) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var projectName by remember { mutableStateOf("") }
        var selectedMode by remember { mutableStateOf(ProjectMode.HYPERFRAMES) }
        var pickedVideo by remember { mutableStateOf<Uri?>(null) }

        val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) pickedVideo = uri
        }

        ModalBottomSheet(
            onDismissRequest = { showNewDialog = false },
            sheetState = sheetState,
            containerColor = MpiforColors.StudioNavy,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.new_project_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MpiforColors.TextPrimary,
                    )
                    IconButton(onClick = { showNewDialog = false }) {
                        Icon(Icons.Rounded.Close, stringResource(R.string.action_close), tint = MpiforColors.TextSecondary)
                    }
                }

                OutlinedTextField(
                    value = projectName,
                    onValueChange = { projectName = it },
                    label = { Text(stringResource(R.string.new_project_name_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(MpiforRadii.Control),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MpiforColors.AntigravityBlue,
                        unfocusedBorderColor = Color(0x33FFFFFF),
                        focusedTextColor = MpiforColors.TextPrimary,
                        unfocusedTextColor = MpiforColors.TextPrimary,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_project_name_input"),
                )

                Text(
                    text = stringResource(R.string.new_project_mode_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = MpiforColors.TextSecondary,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf(ProjectMode.HYPERFRAMES, ProjectMode.STICKMAN, ProjectMode.SHORTS).forEach { mode ->
                        val active = mode == selectedMode
                        val label = when (mode) {
                            ProjectMode.STICKMAN -> stringResource(R.string.mode_stickman)
                            ProjectMode.HYPERFRAMES -> stringResource(R.string.mode_hyperframes)
                            else -> stringResource(R.string.mode_shorts)
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(MpiforRadii.Control))
                                .background(if (active) MpiforColors.AntigravityBlue.copy(alpha = 0.24f) else MpiforColors.GlassNested)
                                .then(
                                    if (active) Modifier.border(0.5.dp, MpiforColors.SelectedHairline, RoundedCornerShape(MpiforRadii.Control))
                                    else Modifier
                                )
                                .clickable { selectedMode = mode },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) MpiforColors.SkyAccent else MpiforColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                GlassCard(
                    cornerRadius = MpiforRadii.Control,
                    nested = true,
                    blurEnabled = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clickable {
                            videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                        },
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VideoFile,
                            contentDescription = null,
                            tint = if (pickedVideo != null) MpiforColors.Success else MpiforColors.SkyAccent,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.size(8.dp))
                        Text(
                            text = if (pickedVideo != null) stringResource(R.string.new_project_video_attached) else stringResource(R.string.new_project_import_video),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (pickedVideo != null) MpiforColors.Success else MpiforColors.TextPrimary,
                        )
                    }
                }

                GlassPrimaryButton(
                    text = stringResource(R.string.action_new_project),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("confirm_create_project"),
                    onClick = {
                        onCreateProject(projectName, selectedMode, pickedVideo)
                        showNewDialog = false
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun ProjectGridCard(
    project: VideoProject,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onClick: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit,
) {
    val modeLabel = when (project.mode) {
        ProjectMode.STICKMAN -> stringResource(R.string.mode_stickman)
        ProjectMode.HYPERFRAMES -> stringResource(R.string.mode_hyperframes)
        ProjectMode.SHORTS -> stringResource(R.string.mode_shorts)
        ProjectMode.CAPTIONS -> stringResource(R.string.mode_captions)
    }
    val interaction = remember { MutableInteractionSource() }
    val sourceFile = remember(project.sourceVideoPath) {
        project.sourceVideoPath?.let { File(it) }?.takeIf { it.exists() }
    }

    with(sharedTransitionScope) {
        GlassCard(
            cornerRadius = MpiforRadii.Card,
            modifier = Modifier
                .sharedElement(
                    state = rememberSharedContentState(key = "project_preview_${project.id}"),
                    animatedVisibilityScope = animatedVisibilityScope,
                )
                .fillMaxWidth()
                .aspectRatio(0.66f)
                .mpiforPressScale(interaction)
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = onClick,
                )
                .testTag("project_card_${project.id}"),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (sourceFile != null) {
                    AsyncImage(
                        model = sourceFile,
                        contentDescription = project.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(MpiforColors.StudioNavy, MpiforColors.DeepBase),
                                )
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MovieCreation,
                            contentDescription = null,
                            tint = MpiforColors.SkyAccent.copy(alpha = 0.35f),
                            modifier = Modifier.size(36.dp),
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(104.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color(0xCC060A14), Color(0xEB060A14))
                            )
                        )
                )

                if (project.durationSec > 0.0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                            .clip(RoundedCornerShape(MpiforRadii.Pill))
                            .background(Color(0x99060A14))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = formatTimecode(project.durationSec),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MpiforMono, fontSize = 11.sp),
                            color = MpiforColors.TextPrimary,
                        )
                    }
                }

                IconButton(
                    onClick = onExport,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(4.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Color(0x99060A14)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderZip,
                            contentDescription = stringResource(R.string.action_export),
                            tint = MpiforColors.SkyAccent,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(start = 12.dp, bottom = 8.dp, end = 2.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = project.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MpiforColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(MpiforRadii.Pill))
                                .background(MpiforColors.AntigravityBlue.copy(alpha = 0.22f))
                                .padding(horizontal = 10.dp, vertical = 3.dp),
                        ) {
                            Text(
                                text = modeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MpiforColors.SkyAccent,
                                maxLines = 1,
                            )
                        }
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
        }
    }
}
