package com.bekode.app.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bekode.app.R
import com.bekode.app.asr.TinyAsrPackInfo
import com.bekode.app.core.AppLanguage
import com.bekode.app.core.RenderPreset
import com.bekode.app.data.AppSettings
import com.bekode.app.llm.ProviderType
import com.bekode.app.plugins.InstallState
import com.bekode.app.plugins.PluginId
import com.bekode.app.plugins.TinyAsrDownloadSpec
import com.bekode.app.skills.LoadedSkill
import com.bekode.app.skills.SkillSource
import com.bekode.app.ui.KeyCheckState
import com.bekode.app.ui.components.GlassCard
import com.bekode.app.ui.components.ModelStatusPill
import com.bekode.app.ui.components.MpiforLogoBadge
import com.bekode.app.ui.theme.MpiforColors
import com.bekode.app.ui.theme.MpiforMono
import com.bekode.app.ui.theme.MpiforRadii
import com.bekode.app.ui.theme.MpiforSpacing
import java.util.Locale

@Composable
fun SettingsScreen(
    settings: AppSettings,
    hasApiKey: Boolean,
    maskedKey: String,
    keyCheckState: KeyCheckState,
    tinyAsrPacks: List<TinyAsrPackInfo>,
    tinyAsrCatalog: List<TinyAsrDownloadSpec>,
    tinyAsrModelStates: Map<String, InstallState>,
    pluginStates: Map<String, InstallState>,
    loadedSkills: List<LoadedSkill>,
    cacheSizeFormatted: String,
    freeSpaceFormatted: String,
    hasGitHubPat: Boolean,
    formatBytes: (Long) -> String,
    onSaveProvider: (ProviderType, String, String, String?) -> Unit,
    onTestKey: () -> Unit,
    onModelFallback: (Boolean) -> Unit,
    onVisionPermission: (Boolean) -> Unit,
    onAllowWebMedia: (Boolean) -> Unit,
    onSelectTinyAsrLang: (String) -> Unit,
    onAutoDetectLid: (Boolean) -> Unit,
    onVadThreshold: (Float) -> Unit,
    onImportTinyAsrPack: (Uri) -> Unit,
    onDownloadTinyAsrModel: (TinyAsrDownloadSpec) -> Unit,
    onPauseTinyAsrDownload: (TinyAsrDownloadSpec) -> Unit,
    onCancelTinyAsrDownload: (TinyAsrDownloadSpec) -> Unit,
    onDeleteTinyAsrModel: (TinyAsrDownloadSpec) -> Unit,
    onInstallPlugin: (PluginId) -> Unit,
    onPausePluginDownload: (PluginId) -> Unit,
    onCancelPluginDownload: (PluginId) -> Unit,
    onUninstallPlugin: (PluginId) -> Unit,
    onImportSkill: (Uri) -> Unit,
    onRenderPreset: (RenderPreset) -> Unit,
    onPreviewQuality: (String) -> Unit,
    onLowRamSafeMode: (Boolean) -> Unit,
    onExternalServerUrl: (String) -> Unit,
    onSaveGitHubConfig: (String, String, String?) -> Unit,
    onClearCache: () -> Unit,
    onSetLanguage: (AppLanguage) -> Unit,
) {
    val activeType = ProviderType.entries.firstOrNull { it.id == settings.activeProviderId } ?: ProviderType.GEMINI
    var selectedType by remember(settings.activeProviderId) { mutableStateOf(activeType) }
    var modelInput by remember(settings.activeModelId) { mutableStateOf(settings.activeModelId.ifBlank { activeType.defaultModel }) }
    var baseUrlInput by remember(settings.activeBaseUrl) { mutableStateOf(settings.activeBaseUrl.ifBlank { activeType.defaultBaseUrl }) }
    var apiKeyInput by remember { mutableStateOf("") }
    var serverInput by remember(settings.externalProducerUrl) { mutableStateOf(settings.externalProducerUrl) }
    var githubRepoInput by remember(settings.githubRepo) { mutableStateOf(settings.githubRepo) }
    var githubBranchInput by remember(settings.githubBranch) { mutableStateOf(settings.githubBranch) }
    var githubPatInput by remember { mutableStateOf("") }
    var showKeyEditor by remember { mutableStateOf(false) }

    val packPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onImportTinyAsrPack(uri)
    }
    val skillPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onImportSkill(uri)
    }

    val modelConfigured = settings.activeModelId.isNotBlank() && hasApiKey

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
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MpiforColors.TextPrimary,
                    )
                }
                ModelStatusPill(
                    label = stringResource(if (modelConfigured) R.string.status_byok_ready else R.string.status_not_configured),
                    dotColor = if (modelConfigured) MpiforColors.Success else MpiforColors.Warning,
                )
            }
        }

        // 1. BYOK AI Provider & Model
        item {
            GlassCard(
                cornerRadius = MpiforRadii.Card,
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(),
            ) {
                Column(modifier = Modifier.padding(MpiforSpacing.CardPad), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(R.string.settings_byok_title), style = MaterialTheme.typography.titleMedium, color = MpiforColors.TextPrimary)
                        val statusRes = when (keyCheckState) {
                            KeyCheckState.Connected -> R.string.status_connected
                            KeyCheckState.Testing -> R.string.status_testing
                            is KeyCheckState.Failed -> R.string.status_check_failed
                            KeyCheckState.Idle -> if (modelConfigured) R.string.status_key_saved else R.string.status_not_configured
                        }
                        val statusColor = when (keyCheckState) {
                            KeyCheckState.Connected -> MpiforColors.Success
                            is KeyCheckState.Failed -> MpiforColors.Error
                            KeyCheckState.Testing -> MpiforColors.SkyAccent
                            KeyCheckState.Idle -> if (modelConfigured) MpiforColors.SkyAccent else MpiforColors.Warning
                        }
                        Text(
                            text = stringResource(statusRes),
                            style = MaterialTheme.typography.labelMedium,
                            color = statusColor,
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showKeyEditor = !showKeyEditor }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = settings.activeModelId.ifBlank { stringResource(R.string.status_no_model_selected) },
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (settings.activeModelId.isNotBlank()) MpiforColors.TextPrimary else MpiforColors.TextMuted,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (maskedKey.isNotBlank()) maskedKey else stringResource(R.string.settings_configure),
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MpiforMono),
                            color = if (maskedKey.isNotBlank()) MpiforColors.TextSecondary else MpiforColors.SkyAccent,
                        )
                    }

                    if (keyCheckState is KeyCheckState.Failed) {
                        Text(
                            text = keyCheckState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MpiforColors.Error,
                        )
                    }

                    if (showKeyEditor) {
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ProviderType.entries.forEach { t ->
                                val active = t == selectedType
                                Box(
                                    modifier = Modifier
                                        .height(36.dp)
                                        .clip(RoundedCornerShape(MpiforRadii.Pill))
                                        .background(if (active) MpiforColors.AntigravityBlue.copy(alpha = 0.24f) else MpiforColors.GlassNested)
                                        .then(
                                            if (active) Modifier.border(0.5.dp, MpiforColors.SelectedHairline, RoundedCornerShape(MpiforRadii.Pill))
                                            else Modifier
                                        )
                                        .clickable {
                                            selectedType = t
                                            modelInput = t.defaultModel
                                            baseUrlInput = t.defaultBaseUrl
                                        }
                                        .padding(horizontal = 12.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(t.displayName, style = MaterialTheme.typography.labelSmall, color = if (active) MpiforColors.SkyAccent else MpiforColors.TextSecondary)
                                }
                            }
                        }

                        DarkOutlinedField(modelInput, { modelInput = it }, stringResource(R.string.settings_model_label))
                        DarkOutlinedField(baseUrlInput, { baseUrlInput = it }, stringResource(R.string.settings_base_url_label))
                        OutlinedTextField(
                            value = apiKeyInput,
                            onValueChange = { apiKeyInput = it },
                            label = { Text(stringResource(R.string.settings_api_key_label)) },
                            placeholder = { Text(stringResource(R.string.settings_api_key_hint)) },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            shape = RoundedCornerShape(MpiforRadii.Control),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MpiforColors.AntigravityBlue,
                                unfocusedBorderColor = Color(0x33FFFFFF),
                                focusedTextColor = MpiforColors.TextPrimary,
                                unfocusedTextColor = MpiforColors.TextPrimary,
                            ),
                            modifier = Modifier.fillMaxWidth().testTag("byok_api_key_input"),
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PillActionButton(stringResource(R.string.action_save), primary = true) {
                                onSaveProvider(selectedType, modelInput, baseUrlInput, apiKeyInput.takeIf { it.isNotBlank() })
                                apiKeyInput = ""
                                showKeyEditor = false
                            }
                            PillActionButton(stringResource(R.string.settings_test_key), primary = false, onClick = onTestKey)
                        }
                    }

                    HorizontalDivider(color = MpiforColors.SubtleDivider)
                    SettingsToggleRow(stringResource(R.string.settings_fallback_toggle), settings.modelFallback, onModelFallback)
                    SettingsToggleRow(stringResource(R.string.settings_vision_toggle), settings.visionFramePermission, onVisionPermission)
                }
            }
        }

        // 2. Real On-Demand GitHub Plugins & Skills (NO pre-baked Active badges!)
        item {
            GlassCard(
                cornerRadius = MpiforRadii.Card,
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(),
            ) {
                Column(modifier = Modifier.padding(MpiforSpacing.CardPad), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(R.string.settings_plugins_title), style = MaterialTheme.typography.titleMedium, color = MpiforColors.TextPrimary)
                        PillActionButton(stringResource(R.string.settings_import_skill), primary = false) {
                            skillPicker.launch(arrayOf("text/*", "application/octet-stream"))
                        }
                    }

                    Text(
                        text = stringResource(R.string.settings_free_space, freeSpaceFormatted),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MpiforMono),
                        color = MpiforColors.TextSecondary,
                    )

                    PluginId.entries.forEach { plugin ->
                        val state = pluginStates[plugin.id] ?: InstallState.NotInstalled
                        DownloadableItemRow(
                            title = plugin.displayName,
                            subtitle = plugin.repoLabel,
                            state = state,
                            formatBytes = formatBytes,
                            onInstall = { onInstallPlugin(plugin) },
                            onPause = { onPausePluginDownload(plugin) },
                            onCancel = { onCancelPluginDownload(plugin) },
                            onUninstall = { onUninstallPlugin(plugin) },
                        )
                    }

                    val userSkills = loadedSkills.filter { it.source == SkillSource.USER }
                    if (userSkills.isNotEmpty()) {
                        HorizontalDivider(color = MpiforColors.SubtleDivider)
                        userSkills.forEach { sk ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("@${sk.name}", style = MaterialTheme.typography.bodyMedium, color = MpiforColors.TextPrimary)
                                Text(stringResource(R.string.skill_source_user), style = MaterialTheme.typography.labelSmall, color = MpiforColors.SkyAccent)
                            }
                        }
                    }
                }
            }
        }

        // 3. TinyASR Offline Speech Packs (real disk presence + download/import/delete)
        item {
            GlassCard(
                cornerRadius = MpiforRadii.Card,
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(),
            ) {
                Column(modifier = Modifier.padding(MpiforSpacing.CardPad), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(R.string.settings_tinyasr_title), style = MaterialTheme.typography.titleMedium, color = MpiforColors.TextPrimary)
                        PillActionButton(stringResource(R.string.settings_tinyasr_import), primary = false) {
                            packPicker.launch(arrayOf("*/*"))
                        }
                    }

                    // Active language selector
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        tinyAsrPacks.forEach { pack ->
                            val selected = settings.tinyAsrLanguage == pack.code
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(MpiforRadii.Pill))
                                    .background(if (selected) MpiforColors.AntigravityBlue.copy(alpha = 0.24f) else MpiforColors.GlassNested)
                                    .then(
                                        if (selected) Modifier.border(0.5.dp, MpiforColors.SelectedHairline, RoundedCornerShape(MpiforRadii.Pill))
                                        else Modifier
                                    )
                                    .clickable { onSelectTinyAsrLang(pack.code) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = pack.label,
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = MpiforMono),
                                    color = if (selected) MpiforColors.SkyAccent else MpiforColors.TextSecondary,
                                    maxLines = 1,
                                )
                            }
                        }
                    }

                    tinyAsrCatalog.forEach { spec ->
                        val state = tinyAsrModelStates[spec.key] ?: InstallState.NotInstalled
                        DownloadableItemRow(
                            title = spec.label,
                            subtitle = spec.filename,
                            state = state,
                            formatBytes = formatBytes,
                            onInstall = { onDownloadTinyAsrModel(spec) },
                            onPause = { onPauseTinyAsrDownload(spec) },
                            onCancel = { onCancelTinyAsrDownload(spec) },
                            onUninstall = { onDeleteTinyAsrModel(spec) },
                        )
                    }

                    SettingsToggleRow(stringResource(R.string.settings_tinyasr_lid), settings.autoDetectTinyLid, onAutoDetectLid)

                    Column {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(stringResource(R.string.settings_tinyasr_vad), style = MaterialTheme.typography.bodyMedium, color = MpiforColors.TextPrimary)
                            Text(String.format(Locale.US, "%.2fs", settings.sileroVadThreshold), style = MaterialTheme.typography.labelLarge.copy(fontFamily = MpiforMono), color = MpiforColors.SkyAccent)
                        }
                        Slider(
                            value = settings.sileroVadThreshold,
                            onValueChange = onVadThreshold,
                            valueRange = 0.1f..0.95f,
                            colors = SliderDefaults.colors(
                                thumbColor = MpiforColors.SkyAccent,
                                activeTrackColor = MpiforColors.AntigravityBlue,
                                inactiveTrackColor = MpiforColors.SurfaceHigh,
                            ),
                        )
                    }

                    Text(stringResource(R.string.settings_tinyasr_note), style = MaterialTheme.typography.bodySmall, color = MpiforColors.TextMuted)
                }
            }
        }

        // 4. Web Media toggle
        item {
            GlassCard(cornerRadius = MpiforRadii.Card, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(MpiforSpacing.CardPad),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(stringResource(R.string.settings_web_media_title), style = MaterialTheme.typography.titleMedium, color = MpiforColors.TextPrimary)
                        Spacer(Modifier.height(2.dp))
                        Text(stringResource(R.string.settings_web_media_desc), style = MaterialTheme.typography.bodySmall, color = MpiforColors.TextSecondary)
                    }
                    Switch(
                        checked = settings.allowWebMedia,
                        onCheckedChange = onAllowWebMedia,
                        colors = SwitchDefaults.colors(checkedTrackColor = MpiforColors.AntigravityBlue, checkedThumbColor = Color.White),
                        modifier = Modifier.testTag("settings_web_media_switch"),
                    )
                }
            }
        }

        // 5. Render & Export + Real Cache
        item {
            GlassCard(cornerRadius = MpiforRadii.Card, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(MpiforSpacing.CardPad), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.settings_render_title), style = MaterialTheme.typography.titleMedium, color = MpiforColors.TextPrimary)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.settings_default_res), style = MaterialTheme.typography.bodyMedium, color = MpiforColors.TextSecondary)
                        Text(
                            text = settings.defaultRenderPreset.displayLabel,
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = MpiforMono),
                            color = MpiforColors.SkyAccent,
                            modifier = Modifier.clickable {
                                val next = when (settings.defaultRenderPreset) {
                                    RenderPreset.FULL_HD_30 -> RenderPreset.FULL_HD_60
                                    RenderPreset.FULL_HD_60 -> RenderPreset.DRAFT_720
                                    RenderPreset.DRAFT_720 -> RenderPreset.FULL_HD_30
                                }
                                onRenderPreset(next)
                            },
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.settings_preview_quality), style = MaterialTheme.typography.bodyMedium, color = MpiforColors.TextSecondary)
                        Text(
                            text = settings.previewQuality,
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = MpiforMono),
                            color = MpiforColors.TextPrimary,
                            modifier = Modifier.clickable {
                                onPreviewQuality(if (settings.previewQuality == "720p") "540p" else "720p")
                            },
                        )
                    }
                    SettingsToggleRow(stringResource(R.string.settings_low_ram_mode), settings.lowRamSafeMode, onLowRamSafeMode)
                    DarkOutlinedField(serverInput, {
                        serverInput = it
                        onExternalServerUrl(it)
                    }, stringResource(R.string.settings_external_server))

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.settings_cache_label), style = MaterialTheme.typography.bodyMedium, color = MpiforColors.TextSecondary)
                        PillActionButton(stringResource(R.string.settings_cache_clear, cacheSizeFormatted), primary = false, onClick = onClearCache)
                    }
                }
            }
        }

        // 5b. Optional GitHub Actions push target (PAT encrypted via Android Keystore)
        item {
            GlassCard(cornerRadius = MpiforRadii.Card, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(MpiforSpacing.CardPad), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(R.string.settings_github_title), style = MaterialTheme.typography.titleMedium, color = MpiforColors.TextPrimary)
                        Text(
                            text = stringResource(if (hasGitHubPat) R.string.status_key_saved else R.string.settings_github_optional),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (hasGitHubPat) MpiforColors.Success else MpiforColors.TextMuted,
                        )
                    }
                    Text(
                        text = stringResource(R.string.settings_github_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MpiforColors.TextSecondary,
                    )
                    DarkOutlinedField(githubRepoInput, { githubRepoInput = it }, stringResource(R.string.settings_github_repo_label))
                    DarkOutlinedField(githubBranchInput, { githubBranchInput = it }, stringResource(R.string.settings_github_branch_label))
                    OutlinedTextField(
                        value = githubPatInput,
                        onValueChange = { githubPatInput = it },
                        label = { Text(stringResource(R.string.settings_github_pat_label)) },
                        visualTransformation = PasswordVisualTransformation(),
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
                    PillActionButton(stringResource(R.string.action_save), primary = true) {
                        onSaveGitHubConfig(githubRepoInput, githubBranchInput, githubPatInput.takeIf { it.isNotBlank() })
                        githubPatInput = ""
                    }
                }
            }
        }

        // 6. Language switcher (System / English / Русский)
        item {
            GlassCard(cornerRadius = MpiforRadii.Card, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(MpiforSpacing.CardPad), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.settings_language_title), style = MaterialTheme.typography.titleMedium, color = MpiforColors.TextPrimary)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            AppLanguage.SYSTEM to R.string.settings_lang_system,
                            AppLanguage.EN to R.string.settings_lang_en,
                            AppLanguage.RU to R.string.settings_lang_ru,
                        ).forEach { (lang, labelRes) ->
                            val selected = settings.language == lang
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(MpiforRadii.Pill))
                                    .background(if (selected) MpiforColors.AntigravityBlue.copy(alpha = 0.24f) else MpiforColors.GlassNested)
                                    .then(
                                        if (selected) Modifier.border(0.5.dp, MpiforColors.SelectedHairline, RoundedCornerShape(MpiforRadii.Pill))
                                        else Modifier
                                    )
                                    .clickable { onSetLanguage(lang) }
                                    .testTag("lang_${lang.code}"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(labelRes),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) MpiforColors.SkyAccent else MpiforColors.TextSecondary,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadableItemRow(
    title: String,
    subtitle: String,
    state: InstallState,
    formatBytes: (Long) -> String,
    onInstall: () -> Unit,
    onPause: () -> Unit,
    onCancel: () -> Unit,
    onUninstall: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(MpiforRadii.Control))
            .background(MpiforColors.GlassNested)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = MpiforColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.bodySmall.copy(fontFamily = MpiforMono), color = MpiforColors.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            when (state) {
                InstallState.NotInstalled -> PillActionButton(stringResource(R.string.plugin_action_install), primary = true, onClick = onInstall)
                is InstallState.Downloading -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PillActionButton(stringResource(R.string.plugin_action_pause), primary = false, onClick = onPause)
                    PillActionButton(stringResource(R.string.action_cancel), primary = false, onClick = onCancel)
                }
                is InstallState.Paused -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PillActionButton(stringResource(R.string.plugin_action_resume), primary = true, onClick = onInstall)
                    PillActionButton(stringResource(R.string.action_cancel), primary = false, onClick = onCancel)
                }
                InstallState.Extracting -> Text(stringResource(R.string.plugin_status_extracting), style = MaterialTheme.typography.labelSmall, color = MpiforColors.SkyAccent)
                is InstallState.Installed -> PillActionButton(stringResource(R.string.plugin_action_uninstall), primary = false, onClick = onUninstall)
                is InstallState.Error -> PillActionButton(stringResource(R.string.plugin_action_retry), primary = true, onClick = onInstall)
            }
        }

        when (state) {
            InstallState.NotInstalled -> Text(
                text = stringResource(R.string.plugin_status_not_installed),
                style = MaterialTheme.typography.labelSmall,
                color = MpiforColors.TextMuted,
            )
            is InstallState.Downloading -> {
                if (state.totalBytes > 0L) {
                    LinearProgressIndicator(
                        progress = { (state.percent / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(MpiforRadii.Pill)),
                        color = MpiforColors.AntigravityBlue,
                        trackColor = MpiforColors.SurfaceHigh,
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(MpiforRadii.Pill)),
                        color = MpiforColors.AntigravityBlue,
                        trackColor = MpiforColors.SurfaceHigh,
                    )
                }
                val base = if (state.totalBytes > 0L) {
                    stringResource(R.string.plugin_status_downloading_total, state.percent, formatBytes(state.downloadedBytes), formatBytes(state.totalBytes))
                } else {
                    stringResource(R.string.plugin_status_downloading, formatBytes(state.downloadedBytes))
                }
                val label = if (state.bytesPerSec > 0L) "$base · ${formatBytes(state.bytesPerSec)}/s" else base
                Text(label, style = MaterialTheme.typography.labelSmall.copy(fontFamily = MpiforMono), color = MpiforColors.SkyAccent)
            }
            is InstallState.Paused -> {
                val progress = if (state.totalBytes > 0L) (state.downloadedBytes.toFloat() / state.totalBytes).coerceIn(0f, 1f) else 0f
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(MpiforRadii.Pill)),
                    color = MpiforColors.Warning,
                    trackColor = MpiforColors.SurfaceHigh,
                )
                Text(
                    text = stringResource(R.string.plugin_status_paused, formatBytes(state.downloadedBytes)),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MpiforMono),
                    color = MpiforColors.Warning,
                )
            }
            InstallState.Extracting -> {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(MpiforRadii.Pill)),
                    color = MpiforColors.SkyAccent,
                    trackColor = MpiforColors.SurfaceHigh,
                )
            }
            is InstallState.Installed -> Text(
                text = stringResource(R.string.plugin_status_installed_meta, formatBytes(state.sizeBytes), state.fileCount),
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MpiforMono),
                color = MpiforColors.Success,
            )
            is InstallState.Error -> Text(
                text = state.message,
                style = MaterialTheme.typography.labelSmall,
                color = MpiforColors.Error,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SettingsToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MpiforColors.TextPrimary, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = MpiforColors.AntigravityBlue, checkedThumbColor = Color.White),
        )
    }
}

@Composable
private fun DarkOutlinedField(value: String, onChange: (String) -> Unit, label: String) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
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

@Composable
private fun PillActionButton(label: String, primary: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .height(36.dp)
            .clip(RoundedCornerShape(MpiforRadii.Pill))
            .background(if (primary) MpiforColors.AntigravityBlue else MpiforColors.AntigravityBlue.copy(alpha = 0.18f))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = if (primary) MpiforColors.DeepBase else MpiforColors.SkyAccent,
            maxLines = 1,
        )
    }
}
