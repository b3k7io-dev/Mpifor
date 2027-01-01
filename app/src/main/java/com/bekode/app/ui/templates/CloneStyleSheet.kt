package com.bekode.app.ui.templates

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.bekode.app.R
import com.bekode.app.core.StyleAnalysisState
import com.bekode.app.core.StylePreset
import com.bekode.app.ui.components.GlassCard
import com.bekode.app.ui.components.GlassPrimaryButton
import com.bekode.app.ui.components.ShimmerBox
import com.bekode.app.ui.theme.MpiforColors
import com.bekode.app.ui.theme.MpiforRadii
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CloneStyleSheet(
    analysis: StyleAnalysisState,
    allowWebMedia: Boolean,
    onToggleWebMedia: (Boolean) -> Unit,
    onStartAnalyze: (String, Uri?, Boolean) -> Unit,
    onSaveStyle: (String, StylePreset) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val clipboard = LocalClipboardManager.current
    var urlInput by remember { mutableStateOf("") }
    var pickedVideoUri by remember { mutableStateOf<Uri?>(null) }
    var styleName by remember { mutableStateOf("") }

    LaunchedEffect(analysis.result) {
        analysis.result?.let {
            if (it.name.isNotBlank()) styleName = it.name
        }
    }

    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            pickedVideoUri = uri
            onStartAnalyze("", uri, allowWebMedia)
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
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.clone_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MpiforColors.TextPrimary,
                    )
                    Text(
                        text = stringResource(R.string.clone_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MpiforColors.TextSecondary,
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

            // URL input + Attach video file
            GlassCard(cornerRadius = MpiforRadii.Card, nested = true, blurEnabled = false, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(RoundedCornerShape(MpiforRadii.Pill))
                            .background(MpiforColors.DeepBase)
                            .padding(start = 14.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.Link, null, tint = MpiforColors.SkyAccent, modifier = Modifier.size(18.dp))
                        Box(modifier = Modifier.weight(1f)) {
                            if (urlInput.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.clone_url_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MpiforColors.TextMuted,
                                    maxLines = 1,
                                )
                            }
                            BasicTextField(
                                value = urlInput,
                                onValueChange = { urlInput = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodySmall.copy(color = MpiforColors.TextPrimary),
                                cursorBrush = SolidColor(MpiforColors.SkyAccent),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .height(36.dp)
                                .clip(RoundedCornerShape(MpiforRadii.Pill))
                                .background(MpiforColors.AntigravityBlue.copy(alpha = 0.22f))
                                .clickable {
                                    val pasted = clipboard.getText()?.text.orEmpty()
                                    if (pasted.isNotBlank()) {
                                        urlInput = pasted
                                    }
                                }
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(stringResource(R.string.action_paste), style = MaterialTheme.typography.labelSmall, color = MpiforColors.SkyAccent)
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        HorizontalDivider(modifier = Modifier.weight(1f), color = MpiforColors.SubtleDivider)
                        Text(stringResource(R.string.label_or), style = MaterialTheme.typography.labelSmall, color = MpiforColors.TextMuted)
                        HorizontalDivider(modifier = Modifier.weight(1f), color = MpiforColors.SubtleDivider)
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(RoundedCornerShape(MpiforRadii.Control))
                            .background(MpiforColors.GlassNested)
                            .clickable {
                                videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.UploadFile, null, tint = MpiforColors.SkyAccent, modifier = Modifier.size(18.dp))
                            Text(stringResource(R.string.clone_attach_video), style = MaterialTheme.typography.labelLarge, color = MpiforColors.TextPrimary)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(stringResource(R.string.clone_use_web_media), style = MaterialTheme.typography.labelLarge, color = MpiforColors.TextPrimary)
                            Text(stringResource(R.string.clone_use_web_media_desc), style = MaterialTheme.typography.bodySmall, color = MpiforColors.TextSecondary)
                        }
                        Switch(
                            checked = allowWebMedia,
                            onCheckedChange = onToggleWebMedia,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = MpiforColors.AntigravityBlue,
                                checkedThumbColor = Color.White,
                            ),
                        )
                    }
                }
            }

            if (!analysis.isRunning && urlInput.isNotBlank()) {
                GlassPrimaryButton(
                    text = stringResource(R.string.clone_start_analyze),
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onStartAnalyze(urlInput, pickedVideoUri, allowWebMedia) },
                )
            }

            if (analysis.isRunning) {
                GlassCard(cornerRadius = MpiforRadii.Card, nested = true, blurEnabled = false, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(stringResource(R.string.clone_analyzing), style = MaterialTheme.typography.labelLarge, color = MpiforColors.SkyAccent)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            repeat(4) {
                                ShimmerBox(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(88.dp),
                                    cornerRadius = 12.dp,
                                )
                            }
                        }
                    }
                }
            }

            analysis.error?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = MpiforColors.Error,
                )
            }

            // Real extracted keyframes + palette preview
            val result = analysis.result
            if (result != null) {
                GlassCard(cornerRadius = MpiforRadii.Card, nested = true, blurEnabled = false, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(R.string.clone_preview_title), style = MaterialTheme.typography.titleMedium, color = MpiforColors.TextPrimary)

                        if (analysis.keyframePaths.isNotEmpty()) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                analysis.keyframePaths.take(4).forEach { path ->
                                    AsyncImage(
                                        model = File(path),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(96.dp)
                                            .clip(RoundedCornerShape(12.dp)),
                                    )
                                }
                            }
                        }

                        if (result.paletteHex.isNotEmpty()) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                result.paletteHex.forEach { hex ->
                                    val c = runCatching { Color(android.graphics.Color.parseColor(hex)) }
                                        .getOrDefault(MpiforColors.AntigravityBlue)
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(26.dp)
                                            .clip(RoundedCornerShape(MpiforRadii.Pill))
                                            .background(c)
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = styleName,
                            onValueChange = { styleName = it },
                            label = { Text(stringResource(R.string.clone_style_name)) },
                            singleLine = true,
                            shape = RoundedCornerShape(MpiforRadii.Control),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MpiforColors.AntigravityBlue,
                                unfocusedBorderColor = Color(0x33FFFFFF),
                                focusedTextColor = MpiforColors.TextPrimary,
                                unfocusedTextColor = MpiforColors.TextPrimary,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                GlassPrimaryButton(
                    text = stringResource(R.string.clone_save_cta),
                    leadingIcon = Icons.Rounded.BookmarkAdd,
                    enabled = styleName.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("save_cloned_style_button"),
                    onClick = { onSaveStyle(styleName, result) },
                )
            }
        }
    }
}
