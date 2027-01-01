package com.bekode.app.ui.assets

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.bekode.app.R
import com.bekode.app.core.AssetKind
import com.bekode.app.core.ProjectAsset
import com.bekode.app.ui.components.GlassCard
import com.bekode.app.ui.components.GlassPrimaryButton
import com.bekode.app.ui.components.MpiforLogoBadge
import com.bekode.app.ui.theme.MpiforColors
import com.bekode.app.ui.theme.MpiforMono
import com.bekode.app.ui.theme.MpiforRadii
import com.bekode.app.ui.theme.MpiforSpacing
import java.io.File

@Composable
fun AssetsScreen(
    assets: List<ProjectAsset>,
    onImportMedia: (Uri) -> Unit,
    onDeleteAsset: (ProjectAsset) -> Unit,
    resolveFile: (ProjectAsset) -> File?,
) {
    val context = LocalContext.current
    var filter by remember { mutableStateOf<AssetKind?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onImportMedia(uri)
    }

    val filtered = remember(assets, filter) {
        if (filter == null) assets else assets.filter { it.kind == filter }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = MpiforSpacing.Outer),
    ) {
        Spacer(Modifier.height(MpiforSpacing.ItemGap))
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
                    text = stringResource(R.string.assets_title),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MpiforColors.TextPrimary,
                )
            }
            GlassPrimaryButton(
                text = stringResource(R.string.assets_import_cta),
                leadingIcon = Icons.Rounded.Add,
                onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
            )
        }

        Spacer(Modifier.height(MpiforSpacing.Section))

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChipPill(stringResource(R.string.assets_filter_all), filter == null) { filter = null }
            FilterChipPill(stringResource(R.string.assets_filter_video), filter == AssetKind.VIDEO) { filter = AssetKind.VIDEO }
            FilterChipPill(stringResource(R.string.assets_filter_audio), filter == AssetKind.AUDIO) { filter = AssetKind.AUDIO }
            FilterChipPill(stringResource(R.string.assets_filter_image), filter == AssetKind.IMAGE) { filter = AssetKind.IMAGE }
            FilterChipPill(stringResource(R.string.assets_filter_export), filter == AssetKind.EXPORT) { filter = AssetKind.EXPORT }
        }

        Spacer(Modifier.height(MpiforSpacing.ItemGap))

        if (filtered.isEmpty()) {
            GlassCard(cornerRadius = MpiforRadii.Card, modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = stringResource(R.string.assets_empty_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MpiforColors.TextPrimary,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = stringResource(R.string.assets_empty_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MpiforColors.TextSecondary,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(bottom = 112.dp),
                verticalArrangement = Arrangement.spacedBy(MpiforSpacing.ItemGap),
            ) {
                items(filtered, key = { it.id }) { asset ->
                    val icon = when (asset.kind) {
                        AssetKind.VIDEO -> Icons.Rounded.VideoFile
                        AssetKind.AUDIO -> Icons.Rounded.AudioFile
                        AssetKind.EXPORT -> Icons.Rounded.Movie
                        else -> Icons.Rounded.Image
                    }
                    GlassCard(cornerRadius = MpiforRadii.Card, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(MpiforRadii.Control))
                                    .background(MpiforColors.AntigravityBlue.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = if (asset.kind == AssetKind.EXPORT) MpiforColors.SkyAmbient else MpiforColors.SkyAccent,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = asset.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MpiforColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${asset.kind.name} · ${formatAssetBytes(asset.sizeBytes)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MpiforMono),
                                    color = MpiforColors.TextSecondary,
                                )
                            }
                            if (asset.kind == AssetKind.EXPORT) {
                                IconButton(onClick = {
                                    resolveFile(asset)?.takeIf { it.exists() }?.let { f ->
                                        runCatching {
                                            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
                                            val intent = Intent(Intent.ACTION_SEND).apply {
                                                type = "video/mp4"
                                                putExtra(Intent.EXTRA_STREAM, uri)
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                            context.startActivity(Intent.createChooser(intent, asset.name))
                                        }
                                    }
                                }) {
                                    Icon(Icons.Rounded.Share, stringResource(R.string.action_share), tint = MpiforColors.SkyAccent, modifier = Modifier.size(18.dp))
                                }
                            }
                            IconButton(onClick = { onDeleteAsset(asset) }) {
                                Icon(Icons.Rounded.DeleteOutline, stringResource(R.string.action_delete), tint = MpiforColors.TextMuted, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterChipPill(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .height(40.dp)
            .clip(RoundedCornerShape(MpiforRadii.Pill))
            .background(if (selected) MpiforColors.AntigravityBlue.copy(alpha = 0.24f) else MpiforColors.GlassNested)
            .then(
                if (selected) Modifier.border(0.5.dp, MpiforColors.SelectedHairline, RoundedCornerShape(MpiforRadii.Pill))
                else Modifier
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) MpiforColors.SkyAccent else MpiforColors.TextSecondary,
        )
    }
}

private fun formatAssetBytes(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "${bytes / 1024} KB"
    bytes < 1024L * 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    else -> String.format(java.util.Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
}
