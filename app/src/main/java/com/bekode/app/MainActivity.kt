package com.bekode.app

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bekode.app.ui.MpiforViewModel
import com.bekode.app.ui.assets.AssetsScreen
import com.bekode.app.ui.components.FloatingBottomNav
import com.bekode.app.ui.components.MainTab
import com.bekode.app.ui.components.MpiforBackdrop
import com.bekode.app.ui.components.MpiforSplashOverlay
import com.bekode.app.ui.projects.ProjectsScreen
import com.bekode.app.ui.settings.SettingsScreen
import com.bekode.app.ui.studio.ExportModalSheet
import com.bekode.app.ui.studio.StudioScreen
import com.bekode.app.ui.templates.CloneStyleSheet
import com.bekode.app.ui.templates.TemplatesScreen
import com.bekode.app.ui.theme.MpiforTheme

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            MpiforTheme {
                MpiforRootApp()
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun MpiforRootApp(vm: MpiforViewModel = viewModel()) {
    val settings by vm.settings.collectAsState()
    val projects by vm.projects.collectAsState()
    val styles by vm.styles.collectAsState()
    val allAssets by vm.allAssets.collectAsState()
    val activeProjectId by vm.activeProjectId.collectAsState()
    val chatMessages by vm.chatMessages.collectAsState()
    val agentState by vm.agentState.collectAsState()
    val compositionHtml by vm.compositionHtml.collectAsState()
    val previewReloadVersion by vm.previewReloadVersion.collectAsState()
    val lintIssues by vm.lintIssues.collectAsState()
    val transcript by vm.transcript.collectAsState()
    val isTranscribing by vm.isTranscribing.collectAsState()
    val waveformBars by vm.waveformBars.collectAsState()
    val currentTimeSec by vm.currentTimeSec.collectAsState()
    val isPlaying by vm.isPlaying.collectAsState()
    val activeSkills by vm.activeSkills.collectAsState()
    val loadedSkills by vm.loadedSkills.collectAsState()
    val pluginStates by vm.pluginStates.collectAsState()
    val tinyAsrModelStates by vm.tinyAsrModelStates.collectAsState()
    val tinyAsrPacks by vm.tinyAsrPacks.collectAsState()
    val renderProgress by vm.renderProgress.collectAsState()
    val styleAnalysis by vm.styleAnalysis.collectAsState()
    val cacheSize by vm.cacheSizeFormatted.collectAsState()
    val freeSpace by vm.freeSpaceFormatted.collectAsState()
    val keyCheckState by vm.keyCheckState.collectAsState()
    val keyVersion by vm.keyVersion.collectAsState()
    val reduceEffects by vm.reduceEffects.collectAsState()
    val toastMsg by vm.toastMessage.collectAsState()
    val pendingCloudRender by vm.pendingCloudRender.collectAsState()
    val isInspectingPreview by vm.isInspectingPreview.collectAsState()
    val exportLaunchConfig by vm.exportLaunchConfig.collectAsState()

    var activeTab by remember { mutableStateOf(MainTab.PROJECTS) }
    var showCloneModal by remember { mutableStateOf(false) }
    var splashDone by rememberSaveable { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(toastMsg) {
        toastMsg?.let {
            snackbarHostState.showSnackbar(it)
            vm.consumeToast()
        }
    }

    val activeProject = remember(projects, activeProjectId) {
        projects.firstOrNull { it.id == activeProjectId }
    }
    val hasApiKey = remember(settings.activeProviderId, keyVersion) {
        vm.hasKey(settings.activeProviderId)
    }
    val hasGitHubPat = remember(keyVersion) { vm.hasGitHubPat() }
    val exportProject = remember(projects, exportLaunchConfig) {
        exportLaunchConfig?.let { cfg -> projects.firstOrNull { it.id == cfg.projectId } }
    }
    val modelSelected = settings.activeModelId.isNotBlank()
    val activeModelLabel = if (modelSelected) {
        settings.activeModelId.substringAfterLast('/')
    } else {
        stringResource(R.string.status_no_model_selected)
    }

    MpiforBackdrop(reduceEffects = reduceEffects) {
        SharedTransitionLayout {
            AnimatedContent(
                targetState = activeProject,
                transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(200)) },
                label = "projectStudioTransition",
            ) { project ->
                if (project != null) {
                    val activeStyleName = styles.firstOrNull { it.id == project.activeStyleId }?.name
                    StudioScreen(
                        project = project,
                        messages = chatMessages,
                        agentState = agentState,
                        compositionHtml = compositionHtml,
                        previewReloadVersion = previewReloadVersion,
                        lintIssues = lintIssues,
                        transcript = transcript,
                        isTranscribing = isTranscribing,
                        waveformBars = waveformBars,
                        currentTimeSec = currentTimeSec,
                        isPlaying = isPlaying,
                        scenes = vm.scenesForProject(project.durationSec),
                        activeSkills = activeSkills,
                        pluginStates = pluginStates,
                        allowWebMedia = settings.allowWebMedia,
                        hasApiKey = hasApiKey,
                        modelSelected = modelSelected,
                        previewQuality = settings.previewQuality,
                        activeStyleName = activeStyleName,
                        isInspectingPreview = isInspectingPreview,
                        pendingCloudRender = pendingCloudRender,
                        sharedTransitionScope = this@SharedTransitionLayout,
                        animatedVisibilityScope = this@AnimatedContent,
                        onBack = { vm.closeStudio() },
                        onTogglePlay = { vm.togglePlayback(project.durationSec) },
                        onSeek = { vm.seekTo(it, project.durationSec) },
                        onOpenExport = { vm.openExportSheet(project.id) },
                        onToggleSkill = vm::toggleSkillChip,
                        onInstallPlugin = vm::installPlugin,
                        onToggleWebMedia = vm::setAllowWebMedia,
                        onSendPrompt = vm::sendAgentPrompt,
                        onStopAgent = vm::stopAgent,
                        onSaveCode = vm::saveAndReloadCode,
                        onUndoLastEdit = vm::undoLastEdit,
                        onTranscribe = vm::runTranscriptionOnActiveProject,
                        onCaptureFrame = vm::captureCurrentFrame,
                        onResolveCloudRender = vm::resolveCloudRenderApproval,
                        onImportMedia = { uri -> vm.importAsset(uri, project.id) },
                        onBindFrameCapture = { hook -> vm.frameCaptureHook = hook },
                    )
                } else {
                    Box(modifier = Modifier.fillMaxSize()) {
                        AnimatedContent(
                            targetState = activeTab,
                            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                            label = "tabSwitch",
                        ) { tab ->
                            when (tab) {
                                MainTab.PROJECTS -> ProjectsScreen(
                                    projects = projects,
                                    activeModelLabel = activeModelLabel,
                                    modelConfigured = modelSelected && hasApiKey,
                                    sharedTransitionScope = this@SharedTransitionLayout,
                                    animatedVisibilityScope = this@AnimatedContent,
                                    onOpenProject = { vm.openProject(it) },
                                    onExportProject = { proj -> vm.openExportSheet(proj.id) },
                                    onCreateProject = { name, mode, uri ->
                                        vm.createProject(name, mode, uri) { newId -> vm.openProject(newId) }
                                    },
                                    onDeleteProject = vm::deleteProject,
                                    onOpenSettings = { activeTab = MainTab.SETTINGS },
                                )
                                MainTab.TEMPLATES -> TemplatesScreen(
                                    styles = styles,
                                    loadedSkills = loadedSkills,
                                    pluginStates = pluginStates,
                                    activeModelLabel = activeModelLabel,
                                    modelConfigured = modelSelected && hasApiKey,
                                    onOpenCloneModal = {
                                        vm.resetStyleAnalysis()
                                        showCloneModal = true
                                    },
                                    onApplyStyle = vm::applyStyleToActiveProject,
                                    onDeleteStyle = vm::deleteStyle,
                                    onInstallPlugin = vm::installPlugin,
                                    onOpenSettings = { activeTab = MainTab.SETTINGS },
                                )
                                MainTab.ASSETS -> AssetsScreen(
                                    assets = allAssets,
                                    onImportMedia = { uri -> vm.importAsset(uri) },
                                    onDeleteAsset = vm::deleteAsset,
                                    resolveFile = { a -> vm.projectFile(a.projectId, a.relativePath) },
                                )
                                MainTab.SETTINGS -> SettingsScreen(
                                    settings = settings,
                                    hasApiKey = hasApiKey,
                                    maskedKey = vm.maskedKey(settings.activeProviderId),
                                    keyCheckState = keyCheckState,
                                    tinyAsrPacks = tinyAsrPacks,
                                    tinyAsrCatalog = vm.tinyAsrCatalog,
                                    tinyAsrModelStates = tinyAsrModelStates,
                                    pluginStates = pluginStates,
                                    loadedSkills = loadedSkills,
                                    cacheSizeFormatted = cacheSize,
                                    freeSpaceFormatted = freeSpace,
                                    hasGitHubPat = hasGitHubPat,
                                    formatBytes = vm::formatBytes,
                                    onSaveProvider = vm::saveProviderConfig,
                                    onTestKey = vm::testActiveKey,
                                    onModelFallback = vm::setModelFallback,
                                    onVisionPermission = vm::setVisionPermission,
                                    onAllowWebMedia = vm::setAllowWebMedia,
                                    onSelectTinyAsrLang = vm::setTinyAsrLanguage,
                                    onAutoDetectLid = vm::setAutoDetectTinyLid,
                                    onVadThreshold = vm::setSileroVadThreshold,
                                    onImportTinyAsrPack = vm::importTinyAsrPack,
                                    onDownloadTinyAsrModel = vm::downloadTinyAsrModel,
                                    onPauseTinyAsrDownload = vm::pauseTinyAsrDownload,
                                    onCancelTinyAsrDownload = vm::cancelTinyAsrDownload,
                                    onDeleteTinyAsrModel = vm::deleteTinyAsrModel,
                                    onInstallPlugin = vm::installPlugin,
                                    onPausePluginDownload = vm::pausePluginDownload,
                                    onCancelPluginDownload = vm::cancelPluginDownload,
                                    onUninstallPlugin = vm::uninstallPlugin,
                                    onImportSkill = vm::importSkill,
                                    onRenderPreset = vm::setRenderPreset,
                                    onPreviewQuality = vm::setPreviewQuality,
                                    onLowRamSafeMode = vm::setLowRamSafeMode,
                                    onExternalServerUrl = vm::setExternalProducerUrl,
                                    onSaveGitHubConfig = vm::saveGitHubConfig,
                                    onClearCache = vm::clearCache,
                                    onSetLanguage = vm::setLanguage,
                                )
                            }
                        }

                        FloatingBottomNav(
                            activeTab = activeTab,
                            onSelect = { activeTab = it },
                            modifier = Modifier.align(Alignment.BottomCenter),
                        )
                    }
                }
            }
        }

        if (showCloneModal) {
            CloneStyleSheet(
                analysis = styleAnalysis,
                allowWebMedia = settings.allowWebMedia,
                onToggleWebMedia = vm::setAllowWebMedia,
                onStartAnalyze = vm::startStyleAnalysis,
                onSaveStyle = { name, preset ->
                    vm.saveClonedStyle(name, preset)
                    showCloneModal = false
                },
                onDismiss = { showCloneModal = false },
            )
        }

        val launchCfg = exportLaunchConfig
        if (exportProject != null && launchCfg != null) {
            val copiedMsg = stringResource(R.string.export_gh_yaml_copied)
            ExportModalSheet(
                project = exportProject,
                defaultPreset = settings.defaultRenderPreset,
                renderProgress = renderProgress,
                hasGitHubPat = hasGitHubPat,
                githubRepo = settings.githubRepo,
                initialEngineMode = launchCfg.initialMode,
                initialPreset = launchCfg.initialPreset,
                initialWithGraphics = launchCfg.initialWithGraphics,
                suggestedZipName = vm::suggestedZipName,
                onStartExport = vm::startExport,
                onExportProjectZip = { uri, preset, withGfx, type ->
                    vm.exportProjectZipBundle(uri, exportProject, preset, withGfx, type)
                },
                onExportColabNotebook = { uri, preset, withGfx ->
                    vm.exportColabNotebook(uri, exportProject, preset, withGfx)
                },
                onPushGitHubWorkflow = { preset, withGfx ->
                    vm.pushGitHubWorkflow(exportProject, preset, withGfx)
                },
                onWorkflowCopied = { vm.showToast(copiedMsg) },
                onCancelExport = vm::cancelExport,
                onDismiss = { vm.dismissExportSheet() },
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 84.dp),
        )

        if (!splashDone) {
            MpiforSplashOverlay(onFinished = { splashDone = true })
        }
    }
}
