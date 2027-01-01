package com.bekode.app.ui

import android.app.Application
import android.net.Uri
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.bekode.app.AgentService
import com.bekode.app.HarnessApp
import com.bekode.app.R
import com.bekode.app.RuntimeNotifier
import com.bekode.app.agent.AgentLiveState
import com.bekode.app.asr.TinyAsrPackInfo
import com.bekode.app.core.AppLanguage
import com.bekode.app.core.AssetKind
import com.bekode.app.core.CloudRenderRequest
import com.bekode.app.core.CompositionLintIssue
import com.bekode.app.core.ExportLaunchConfig
import com.bekode.app.core.ProjectAsset
import com.bekode.app.core.ProjectMode
import com.bekode.app.core.RenderEngineMode
import com.bekode.app.core.RenderPreset
import com.bekode.app.core.RenderProgress
import com.bekode.app.core.Role
import com.bekode.app.core.StyleAnalysisState
import com.bekode.app.core.StylePreset
import com.bekode.app.core.TimelineScene
import com.bekode.app.core.ToolCodeChange
import com.bekode.app.core.TranscriptResult
import com.bekode.app.core.VideoProject
import com.bekode.app.data.AppSettings
import com.bekode.app.data.db.AssetEntity
import com.bekode.app.data.db.ProjectEntity
import com.bekode.app.data.db.SessionEntity
import com.bekode.app.data.db.StyleEntity
import com.bekode.app.data.db.TranscriptEntity
import com.bekode.app.engine.HyperFramesLinter
import com.bekode.app.engine.MediaPipeline
import com.bekode.app.engine.ProjectBundleType
import com.bekode.app.llm.ByokClient
import com.bekode.app.llm.ProviderConfig
import com.bekode.app.llm.ProviderType
import com.bekode.app.plugins.InstallState
import com.bekode.app.plugins.PluginId
import com.bekode.app.plugins.TinyAsrDownloadSpec
import com.bekode.app.skills.LoadedSkill
import com.bekode.app.tools.CloudRenderToolOutcome
import com.bekode.app.tools.VideoToolCallbacks
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Request
import java.io.File
import java.net.URLEncoder
import java.util.UUID

data class StudioMessageUi(
    val id: String,
    val role: Role,
    val text: String,
    val toolName: String? = null,
    val isError: Boolean = false,
    val thinking: String = "",
    val codeChanges: List<ToolCodeChange> = emptyList(),
    val thumbnailPaths: List<String> = emptyList(),
)

sealed interface KeyCheckState {
    data object Idle : KeyCheckState
    data object Testing : KeyCheckState
    data object Connected : KeyCheckState
    data class Failed(val message: String) : KeyCheckState
}

class MpiforViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as HarnessApp
    private val container = app.container
    private val dao = container.dao
    private val storage = container.storage
    private val pluginManager = container.pluginManager
    private val json = Json { ignoreUnknownKeys = true }

    private val httpClient = container.httpClient

    val settings: StateFlow<AppSettings> = container.settings.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val projects: StateFlow<List<VideoProject>> = dao.projectsFlow()
        .map { list -> list.map { it.toDomain() } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val styles: StateFlow<List<StylePreset>> = dao.stylesFlow()
        .map { list -> list.map { it.toDomain() } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val allAssets: StateFlow<List<ProjectAsset>> = dao.allAssetsFlow()
        .map { list -> list.map { it.toDomain() } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val pluginStates: StateFlow<Map<String, InstallState>> = pluginManager.pluginStates
    val tinyAsrModelStates: StateFlow<Map<String, InstallState>> = pluginManager.modelStates
    val tinyAsrCatalog: List<TinyAsrDownloadSpec> = pluginManager.tinyAsrCatalog
    val reduceEffects: StateFlow<Boolean> = container.reduceEffects

    private val _activeProjectId = MutableStateFlow<String?>(null)
    val activeProjectId: StateFlow<String?> = _activeProjectId.asStateFlow()

    private val _activeSessionId = MutableStateFlow<String?>(null)

    private val _chatMessages = MutableStateFlow<List<StudioMessageUi>>(emptyList())
    val chatMessages: StateFlow<List<StudioMessageUi>> = _chatMessages.asStateFlow()

    private val _agentState = MutableStateFlow(AgentLiveState())
    val agentState: StateFlow<AgentLiveState> = _agentState.asStateFlow()

    private val _compositionHtml = MutableStateFlow("")
    val compositionHtml: StateFlow<String> = _compositionHtml.asStateFlow()

    private val _previewReloadVersion = MutableStateFlow(0)
    val previewReloadVersion: StateFlow<Int> = _previewReloadVersion.asStateFlow()

    private val _lintIssues = MutableStateFlow<List<CompositionLintIssue>>(emptyList())
    val lintIssues: StateFlow<List<CompositionLintIssue>> = _lintIssues.asStateFlow()

    private val _transcript = MutableStateFlow<TranscriptResult?>(null)
    val transcript: StateFlow<TranscriptResult?> = _transcript.asStateFlow()

    private val _isTranscribing = MutableStateFlow(false)
    val isTranscribing: StateFlow<Boolean> = _isTranscribing.asStateFlow()

    private val _waveformBars = MutableStateFlow<List<Float>>(emptyList())
    val waveformBars: StateFlow<List<Float>> = _waveformBars.asStateFlow()

    private val _currentTimeSec = MutableStateFlow(0.0)
    val currentTimeSec: StateFlow<Double> = _currentTimeSec.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _activeSkills = MutableStateFlow<Set<String>>(emptySet())
    val activeSkills: StateFlow<Set<String>> = _activeSkills.asStateFlow()

    private val _loadedSkills = MutableStateFlow<List<LoadedSkill>>(emptyList())
    val loadedSkills: StateFlow<List<LoadedSkill>> = _loadedSkills.asStateFlow()

    private val _tinyAsrPacks = MutableStateFlow<List<TinyAsrPackInfo>>(emptyList())
    val tinyAsrPacks: StateFlow<List<TinyAsrPackInfo>> = _tinyAsrPacks.asStateFlow()

    private val _renderProgress = MutableStateFlow(RenderProgress())
    val renderProgress: StateFlow<RenderProgress> = _renderProgress.asStateFlow()

    private val _styleAnalysis = MutableStateFlow(StyleAnalysisState())
    val styleAnalysis: StateFlow<StyleAnalysisState> = _styleAnalysis.asStateFlow()

    private val _cacheSizeFormatted = MutableStateFlow("0 B")
    val cacheSizeFormatted: StateFlow<String> = _cacheSizeFormatted.asStateFlow()

    private val _freeSpaceFormatted = MutableStateFlow("")
    val freeSpaceFormatted: StateFlow<String> = _freeSpaceFormatted.asStateFlow()

    private val _lastCapturedFrame = MutableStateFlow<String?>(null)
    val lastCapturedFrame: StateFlow<String?> = _lastCapturedFrame.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _keyCheckState = MutableStateFlow<KeyCheckState>(KeyCheckState.Idle)
    val keyCheckState: StateFlow<KeyCheckState> = _keyCheckState.asStateFlow()

    private val _keyVersion = MutableStateFlow(0)
    val keyVersion: StateFlow<Int> = _keyVersion.asStateFlow()

    private val _pendingCloudRender = MutableStateFlow<CloudRenderRequest?>(null)
    val pendingCloudRender: StateFlow<CloudRenderRequest?> = _pendingCloudRender.asStateFlow()

    private val _isInspectingPreview = MutableStateFlow(false)
    val isInspectingPreview: StateFlow<Boolean> = _isInspectingPreview.asStateFlow()

    private val _exportLaunchConfig = MutableStateFlow<ExportLaunchConfig?>(null)
    val exportLaunchConfig: StateFlow<ExportLaunchConfig?> = _exportLaunchConfig.asStateFlow()

    private var cloudRenderDeferred: CompletableDeferred<Boolean>? = null

    private var messageCollectJob: Job? = null
    private var transcriptCollectJob: Job? = null
    private var playbackJob: Job? = null
    private var agentJob: Job? = null
    private var exportJob: Job? = null

    var frameCaptureHook: (suspend (Double) -> File?)? = null

    init {
        refreshSystemInfo()
    }

    fun refreshSystemInfo() {
        viewModelScope.launch {
            val (skills, packs, cacheBytes, freeBytes) = withContext(Dispatchers.IO) {
                pluginManager.refreshFromDisk()
                Quad(
                    container.skillStore.loadAllSkills(),
                    container.tinyAsr.availablePacks(),
                    storage.cacheSizeBytes(),
                    pluginManager.freeSpaceBytes(),
                )
            }
            _loadedSkills.value = skills
            _tinyAsrPacks.value = packs
            _cacheSizeFormatted.value = storage.formatBytes(cacheBytes)
            _freeSpaceFormatted.value = storage.formatBytes(freeBytes)
        }
    }

    fun formatBytes(bytes: Long): String = storage.formatBytes(bytes)

    fun installPlugin(plugin: PluginId) {
        pluginManager.installPlugin(plugin) { ok ->
            refreshSystemInfo()
            if (ok) {
                _activeSkills.value = _activeSkills.value + plugin.id
            }
        }
    }

    fun pausePluginDownload(plugin: PluginId) {
        pluginManager.pausePluginDownload(plugin)
    }

    fun cancelPluginDownload(plugin: PluginId) {
        pluginManager.cancelPluginDownload(plugin)
    }

    fun uninstallPlugin(plugin: PluginId) {
        pluginManager.uninstallPlugin(plugin)
        _activeSkills.value = _activeSkills.value - plugin.id
        refreshSystemInfo()
    }

    fun downloadTinyAsrModel(spec: TinyAsrDownloadSpec) {
        pluginManager.downloadTinyAsrModel(spec) {
            refreshSystemInfo()
        }
    }

    fun pauseTinyAsrDownload(spec: TinyAsrDownloadSpec) {
        pluginManager.pauseTinyAsrDownload(spec)
    }

    fun cancelTinyAsrDownload(spec: TinyAsrDownloadSpec) {
        pluginManager.cancelTinyAsrDownload(spec)
    }

    fun deleteTinyAsrModel(spec: TinyAsrDownloadSpec) {
        pluginManager.deleteTinyAsrModel(spec)
        refreshSystemInfo()
    }

    fun suggestedZipName(project: VideoProject, bundleType: ProjectBundleType): String =
        container.projectExporter.suggestedFilename(project, bundleType)

    fun exportProjectZipBundle(
        destUri: Uri,
        project: VideoProject,
        preset: RenderPreset,
        withGraphics: Boolean,
        bundleType: ProjectBundleType,
    ) {
        exportJob?.cancel()
        exportJob = viewModelScope.launch {
            _renderProgress.value = RenderProgress(isRunning = true, percent = 0, statusText = app.getString(R.string.export_zip_running))
            val tr = _transcript.value.takeIf { _activeProjectId.value == project.id } ?: withContext(Dispatchers.IO) {
                dao.latestTranscript(project.id)?.let { row ->
                    val words = runCatching {
                        json.decodeFromString<List<com.bekode.app.core.TranscriptWord>>(row.wordsJson)
                    }.getOrDefault(emptyList())
                    TranscriptResult(row.language, row.durationSec, row.fullText, words, row.engine)
                }
            }
            val res = container.projectExporter.writeProjectZipToUri(
                destUri = destUri,
                project = project,
                preset = preset,
                withGraphics = withGraphics,
                bundleType = bundleType,
                latestTranscript = tr,
                onProgress = { pct, fileName ->
                    val label = if (fileName.isNotBlank()) "$pct% · ${fileName.substringAfterLast('/')}" else "$pct%"
                    _renderProgress.value = RenderProgress(isRunning = true, percent = pct, statusText = label)
                },
            )
            res.fold(
                onSuccess = { out ->
                    val msg = app.getString(R.string.export_zip_done, out.fileCount, storage.formatBytes(out.totalBytesWritten))
                    _renderProgress.value = RenderProgress(isRunning = false, percent = 100, outputPath = msg)
                    showToast(msg)
                },
                onFailure = { e ->
                    _renderProgress.value = RenderProgress(isRunning = false, error = e.message ?: "ZIP export failed")
                },
            )
        }
    }

    fun exportColabNotebook(
        destUri: Uri,
        project: VideoProject,
        preset: RenderPreset,
        withGraphics: Boolean,
    ) {
        viewModelScope.launch {
            val res = container.projectExporter.writeColabNotebookToUri(destUri, project, preset, withGraphics)
            res.fold(
                onSuccess = { showToast(app.getString(R.string.export_colab_saved)) },
                onFailure = { showToast(it.message ?: "Notebook export failed") },
            )
        }
    }

    fun pushGitHubWorkflow(project: VideoProject, preset: RenderPreset, withGraphics: Boolean) {
        viewModelScope.launch {
            val s = settings.value
            val pat = container.keyStore.getApiKey(GITHUB_PAT_KEY_ID)
            if (pat.isBlank() || s.githubRepo.isBlank()) {
                showToast(app.getString(R.string.export_gh_pat_optional))
                return@launch
            }
            _renderProgress.value = RenderProgress(isRunning = true, percent = 40, statusText = app.getString(R.string.export_gh_pushing))
            val res = container.projectExporter.pushWorkflowToGitHub(pat, s.githubRepo, s.githubBranch, project, preset, withGraphics)
            res.fold(
                onSuccess = { url ->
                    _renderProgress.value = RenderProgress(isRunning = false, percent = 100, outputPath = url)
                    showToast(app.getString(R.string.export_gh_pushed))
                },
                onFailure = { e ->
                    _renderProgress.value = RenderProgress(isRunning = false, error = e.message ?: "GitHub push failed")
                },
            )
        }
    }

    fun saveGitHubConfig(repo: String, branch: String, rawPat: String?) {
        viewModelScope.launch {
            container.settings.setGitHubTarget(repo, branch)
            if (rawPat != null) {
                container.keyStore.saveApiKey(GITHUB_PAT_KEY_ID, rawPat)
            }
            _keyVersion.value++
            showToast(app.getString(R.string.status_key_saved))
        }
    }

    fun hasGitHubPat(): Boolean = container.keyStore.hasKey(GITHUB_PAT_KEY_ID)

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

    fun consumeToast() {
        _toastMessage.value = null
    }

    fun showToast(msg: String) {
        _toastMessage.value = msg
    }

    fun openProject(projectId: String) {
        _activeProjectId.value = projectId
        _isPlaying.value = false
        _currentTimeSec.value = 0.0
        _waveformBars.value = emptyList()
        playbackJob?.cancel()
        viewModelScope.launch {
            val (html, issues, proj, bars) = withContext(Dispatchers.IO) {
                val file = storage.ensureStarterComposition(projectId)
                val h = file.readText(Charsets.UTF_8)
                val i = HyperFramesLinter.lint(h, storage, projectId)
                val p = dao.project(projectId)?.toDomain()
                val srcFile = p?.sourceVideoPath?.let { File(it) }?.takeIf { it.exists() }
                val b = MediaPipeline.computeWaveformBars(srcFile, 24)
                Quad(h, i, p, b)
            }
            _compositionHtml.value = html
            _lintIssues.value = issues
            _previewReloadVersion.value++
            _waveformBars.value = bars

            var session = dao.sessionForProject(projectId)
            if (session == null) {
                session = SessionEntity(
                    id = "sess_$projectId",
                    projectId = projectId,
                    title = proj?.name ?: "Studio",
                    createdAt = System.currentTimeMillis(),
                    updatedAt = System.currentTimeMillis(),
                )
                dao.upsertSession(session)
            }
            _activeSessionId.value = session.id

            messageCollectJob?.cancel()
            messageCollectJob = launch {
                dao.messagesFlow(session.id).collect { rows ->
                    _chatMessages.value = rows.map { row ->
                        val changes = if (row.role == Role.TOOL.name) {
                            runCatching { json.decodeFromString<List<ToolCodeChange>>(row.toolCallsJson) }.getOrDefault(emptyList())
                        } else emptyList()
                        val thumbs = runCatching {
                            json.decodeFromString<List<String>>(row.imagesJson)
                        }.getOrDefault(emptyList())
                        StudioMessageUi(
                            id = row.id,
                            role = Role.entries.firstOrNull { it.name == row.role } ?: Role.ASSISTANT,
                            text = row.text,
                            toolName = row.toolName,
                            isError = row.isError,
                            thinking = row.thinking,
                            codeChanges = changes,
                            thumbnailPaths = thumbs,
                        )
                    }
                }
            }

            transcriptCollectJob?.cancel()
            transcriptCollectJob = launch {
                dao.latestTranscriptFlow(projectId).collect { tr ->
                    _transcript.value = tr?.let {
                        val words = runCatching {
                            json.decodeFromString<List<com.bekode.app.core.TranscriptWord>>(it.wordsJson)
                        }.getOrDefault(emptyList())
                        TranscriptResult(it.language, it.durationSec, it.fullText, words, it.engine)
                    }
                }
            }
        }
    }

    fun closeStudio() {
        resolveCloudRenderApproval(false)
        _isInspectingPreview.value = false
        _isPlaying.value = false
        playbackJob?.cancel()
        _activeProjectId.value = null
    }

    fun openExportSheet(
        projectId: String,
        initialMode: RenderEngineMode = RenderEngineMode.ON_DEVICE,
        initialPreset: RenderPreset? = null,
        initialWithGraphics: Boolean = true,
    ) {
        resetRenderProgress()
        _exportLaunchConfig.value = ExportLaunchConfig(projectId, initialMode, initialPreset, initialWithGraphics)
    }

    fun dismissExportSheet() {
        _exportLaunchConfig.value = null
    }

    fun resolveCloudRenderApproval(approved: Boolean) {
        cloudRenderDeferred?.complete(approved)
        cloudRenderDeferred = null
        _pendingCloudRender.value = null
    }

    fun createProject(name: String, mode: ProjectMode, videoUri: Uri?, onCreated: (String) -> Unit) {
        viewModelScope.launch {
            val id = "proj_${UUID.randomUUID().toString().take(8)}"
            var srcPath: String? = null
            var duration = 0.0
            var width = 1080
            var height = 1920
            if (videoUri != null) {
                val imported = withContext(Dispatchers.IO) {
                    runCatching { storage.importUriToProject(id, videoUri, "assets") }.getOrNull()
                }
                if (imported != null) {
                    srcPath = imported.absolutePath
                    val probe = runCatching { MediaPipeline.probeMedia(imported) }.getOrNull()
                    if (probe != null) {
                        if (probe.durationSec > 0.0) duration = probe.durationSec
                        if (probe.width > 0 && probe.height > 0) {
                            width = probe.width
                            height = probe.height
                        }
                    }
                    dao.upsertAsset(
                        AssetEntity(
                            id = UUID.randomUUID().toString(),
                            projectId = id,
                            name = imported.name,
                            relativePath = "assets/${imported.name}",
                            kind = AssetKind.VIDEO.name,
                            sizeBytes = imported.length(),
                            durationMs = (duration * 1000).toLong(),
                            createdAt = System.currentTimeMillis(),
                        )
                    )
                }
            }
            val now = System.currentTimeMillis()
            val safeName = name.trim().ifBlank { app.getString(R.string.new_project_default_name) }
            dao.upsertProject(
                ProjectEntity(
                    id = id,
                    name = safeName,
                    mode = mode.name,
                    durationSec = duration,
                    width = width,
                    height = height,
                    fps = 30,
                    sourceVideoPath = srcPath,
                    compositionPath = "compositions/index.html",
                    activeStyleId = null,
                    coverKey = mode.name.lowercase(),
                    createdAt = now,
                    updatedAt = now,
                )
            )
            storage.ensureStarterComposition(id)
            onCreated(id)
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            val entity = dao.project(projectId) ?: return@launch
            dao.deleteProject(entity)
            withContext(Dispatchers.IO) { storage.deleteProjectFolder(projectId) }
            if (_activeProjectId.value == projectId) _activeProjectId.value = null
        }
    }

    fun togglePlayback(durationSec: Double) {
        if (durationSec <= 0.0) return
        if (_isPlaying.value) {
            _isPlaying.value = false
            playbackJob?.cancel()
            return
        }
        _isPlaying.value = true
        playbackJob?.cancel()
        playbackJob = viewModelScope.launch {
            val stepMs = 33L
            while (_isPlaying.value) {
                delay(stepMs)
                val next = _currentTimeSec.value + (stepMs / 1000.0)
                _currentTimeSec.value = if (next >= durationSec) 0.0 else next
            }
        }
    }

    fun seekTo(sec: Double, maxSec: Double) {
        if (maxSec <= 0.0) {
            _currentTimeSec.value = 0.0
            return
        }
        _currentTimeSec.value = sec.coerceIn(0.0, maxSec)
    }

    /**
     * Derives timeline markers strictly from real duration / transcript segments.
     * Returns an empty list when no video or composition duration is present.
     */
    fun scenesForProject(durationSec: Double): List<TimelineScene> {
        if (durationSec <= 0.0) return emptyList()
        val tr = _transcript.value
        if (tr != null && tr.words.isNotEmpty()) {
            val chunkCount = 3.coerceAtMost(tr.words.size)
            val chunkSize = (tr.words.size + chunkCount - 1) / chunkCount
            return tr.words.chunked(chunkSize).mapIndexedNotNull { idx, words ->
                val start = words.firstOrNull()?.start ?: return@mapIndexedNotNull null
                val end = words.lastOrNull()?.end ?: durationSec
                val snippet = words.take(2).joinToString(" ") { it.word }
                TimelineScene("tr_$idx", snippet, start, end, isAccent = idx == 1)
            }
        }
        return emptyList()
    }

    fun toggleSkillChip(tag: String) {
        val plugin = PluginId.entries.firstOrNull { it.id == tag }
        if (plugin != null && !pluginManager.isPluginInstalled(plugin)) {
            installPlugin(plugin)
            return
        }
        _activeSkills.value = _activeSkills.value.toMutableSet().apply {
            if (contains(tag)) remove(tag) else add(tag)
        }
    }

    fun saveAndReloadCode(newHtml: String) {
        val pid = _activeProjectId.value ?: return
        viewModelScope.launch {
            val issues = withContext(Dispatchers.IO) {
                storage.writeProjectText(pid, "compositions/index.html", newHtml)
                HyperFramesLinter.lint(newHtml, storage, pid)
            }
            _compositionHtml.value = newHtml
            _lintIssues.value = issues
            HyperFramesLinter.extractDurationSec(newHtml)?.let { dur ->
                if (dur > 0.0) dao.setProjectDuration(pid, dur, System.currentTimeMillis())
            }
            _previewReloadVersion.value++
        }
    }

    fun undoLastEdit() {
        val pid = _activeProjectId.value ?: return
        viewModelScope.launch {
            val cp = dao.latestCheckpoint(pid) ?: return@launch
            val restoredHtml = withContext(Dispatchers.IO) {
                if (cp.existedBefore) {
                    storage.writeProjectText(pid, cp.relPath, cp.contentBefore)
                } else {
                    runCatching { storage.resolveSafe(pid, cp.relPath).delete() }
                }
                if (cp.relPath.endsWith(".html")) {
                    runCatching { storage.readProjectText(pid, "compositions/index.html") }.getOrDefault("")
                } else null
            }
            dao.deleteCheckpoint(cp.id)
            if (restoredHtml != null) {
                _compositionHtml.value = restoredHtml
                _lintIssues.value = withContext(Dispatchers.IO) { HyperFramesLinter.lint(restoredHtml, storage, pid) }
                _previewReloadVersion.value++
            }
            showToast(app.getString(R.string.toast_reverted, cp.relPath))
        }
    }

    fun captureCurrentFrame() {
        viewModelScope.launch {
            val file = frameCaptureHook?.invoke(_currentTimeSec.value)
            if (file != null) {
                _lastCapturedFrame.value = file.absolutePath
                showToast(app.getString(R.string.toast_captured, file.name))
            }
        }
    }

    fun sendAgentPrompt(text: String) {
        val pid = _activeProjectId.value ?: return
        val sid = _activeSessionId.value ?: return
        val trimmed = text.trim()
        if (trimmed.isEmpty() || _agentState.value.isRunning) return

        agentJob?.cancel()
        agentJob = viewModelScope.launch {
            val proj = dao.project(pid)?.toDomain() ?: return@launch
            val curSettings = settings.value
            val activeGoal = if (trimmed.startsWith("/goal ")) {
                val g = trimmed.removePrefix("/goal ").trim()
                dao.setSessionGoal(sid, g, System.currentTimeMillis())
                g
            } else dao.sessionForProject(pid)?.activeGoal

            AgentService.start(app, app.getString(R.string.studio_agent_idle), null, "agent")
            RuntimeNotifier.registerCancel("agent") { stopAgent() }

            val callbacks = VideoToolCallbacks(
                onPreviewReload = {
                    val fresh = withContext(Dispatchers.IO) {
                        runCatching { storage.readProjectText(pid, "compositions/index.html") }.getOrDefault(_compositionHtml.value)
                    }
                    _compositionHtml.value = fresh
                    _lintIssues.value = withContext(Dispatchers.IO) { HyperFramesLinter.lint(fresh, storage, pid) }
                    _previewReloadVersion.value++
                },
                onCaptureFrame = { t ->
                    _currentTimeSec.value = t
                    frameCaptureHook?.invoke(t)
                },
                onTriggerExport = { preset ->
                    val out = withContext(Dispatchers.IO) { storage.resolveSafe(pid, "exports/${proj.id}_${preset.id}.mp4") }
                    container.exporter.exportCompositionToMp4(
                        compositionHtml = _compositionHtml.value,
                        compositionId = HyperFramesLinter.extractCompositionId(_compositionHtml.value) ?: proj.id,
                        durationSec = proj.durationSec,
                        preset = preset,
                        sourceVideoFile = proj.sourceVideoPath?.let { File(it) },
                        withGraphics = true,
                        outputFile = out,
                        lowRamSafeMode = curSettings.lowRamSafeMode,
                        onProgress = { _renderProgress.value = it },
                    )
                },
                onCheckCloudRenderStatus = {
                    val s = settings.value
                    mapOf(
                        "github_actions_configured" to (container.keyStore.hasKey(GITHUB_PAT_KEY_ID) && s.githubRepo.isNotBlank()).toString(),
                        "github_repo" to s.githubRepo,
                        "github_branch" to s.githubBranch.ifBlank { "main" },
                        "remote_producer_configured" to s.externalProducerUrl.isNotBlank().toString(),
                        "remote_producer_url" to s.externalProducerUrl,
                        "google_colab_available" to "true",
                        "export_zip_available" to "true",
                    )
                },
                onRequestCloudRender = { request ->
                    // Always pause and ask explicit user permission before executing any cloud render or push
                    val deferred = CompletableDeferred<Boolean>()
                    cloudRenderDeferred?.complete(false)
                    cloudRenderDeferred = deferred
                    _pendingCloudRender.value = request
                    val approved = try {
                        deferred.await()
                    } finally {
                        if (cloudRenderDeferred === deferred) {
                            cloudRenderDeferred = null
                            _pendingCloudRender.value = null
                        }
                    }
                    if (!approved) {
                        CloudRenderToolOutcome(
                            approved = false,
                            status = "USER_DENIED",
                            message = app.getString(R.string.cloud_approval_denied_msg),
                        )
                    } else {
                        val s = settings.value
                        when (request.target) {
                            RenderEngineMode.GITHUB_ACTIONS -> {
                                val pat = container.keyStore.getApiKey(GITHUB_PAT_KEY_ID)
                                if (pat.isNotBlank() && s.githubRepo.isNotBlank()) {
                                    _renderProgress.value = RenderProgress(isRunning = true, percent = 40, statusText = app.getString(R.string.export_gh_pushing))
                                    val pushRes = container.projectExporter.pushWorkflowToGitHub(pat, s.githubRepo, s.githubBranch, proj, request.preset, request.withGraphics)
                                    pushRes.fold(
                                        onSuccess = { url ->
                                            _renderProgress.value = RenderProgress(isRunning = false, percent = 100, outputPath = url)
                                            showToast(app.getString(R.string.export_gh_pushed))
                                            CloudRenderToolOutcome(true, "PUSHED", "Workflow pushed to GitHub.", url)
                                        },
                                        onFailure = { e ->
                                            _renderProgress.value = RenderProgress(isRunning = false, error = e.message ?: "GitHub push failed")
                                            CloudRenderToolOutcome(true, "FAILED", e.message ?: "GitHub push failed")
                                        },
                                    )
                                } else {
                                    openExportSheet(proj.id, RenderEngineMode.GITHUB_ACTIONS, request.preset, request.withGraphics)
                                    CloudRenderToolOutcome(true, "OPENED_EXPORT_SHEET", "GitHub PAT/repo not set; opened ZIP + workflow export modal for user.")
                                }
                            }
                            RenderEngineMode.REMOTE_PRODUCER -> {
                                if (s.externalProducerUrl.isBlank()) {
                                    showToast(app.getString(R.string.toast_remote_url_missing))
                                    CloudRenderToolOutcome(true, "MISSING_URL", app.getString(R.string.toast_remote_url_missing))
                                } else {
                                    _renderProgress.value = RenderProgress(true, statusText = app.getString(R.string.export_submitting), percent = 15)
                                    val res = container.exporter.submitRemoteRender(s.externalProducerUrl, _compositionHtml.value, request.preset)
                                    res.fold(
                                        onSuccess = { url ->
                                            _renderProgress.value = RenderProgress(false, percent = 100, outputPath = url)
                                            CloudRenderToolOutcome(true, "SUBMITTED", "Remote render submitted.", url)
                                        },
                                        onFailure = { e ->
                                            _renderProgress.value = RenderProgress(false, error = e.message ?: "Remote render failed")
                                            CloudRenderToolOutcome(true, "FAILED", e.message ?: "Remote render failed")
                                        },
                                    )
                                }
                            }
                            RenderEngineMode.GOOGLE_COLAB -> {
                                openExportSheet(proj.id, RenderEngineMode.GOOGLE_COLAB, request.preset, request.withGraphics)
                                CloudRenderToolOutcome(true, "OPENED_COLAB_EXPORT", "Opened Google Colab (.ipynb + ZIP) export modal for user.")
                            }
                            RenderEngineMode.EXPORT_ZIP -> {
                                openExportSheet(proj.id, RenderEngineMode.EXPORT_ZIP, request.preset, request.withGraphics)
                                CloudRenderToolOutcome(true, "OPENED_ZIP_EXPORT", "Opened Project ZIP export modal for user.")
                            }
                            RenderEngineMode.ON_DEVICE -> {
                                openExportSheet(proj.id, RenderEngineMode.ON_DEVICE, request.preset, request.withGraphics)
                                CloudRenderToolOutcome(true, "OPENED_EXPORT", "Opened Export modal for user.")
                            }
                        }
                    }
                },
                onInspectingPreview = { inspecting ->
                    _isInspectingPreview.value = inspecting
                },
            )

            val err = container.agentEngine.runTurn(
                project = proj,
                sessionId = sid,
                userText = trimmed,
                activeSkillTags = _activeSkills.value,
                settings = curSettings,
                activeGoal = activeGoal,
                callbacks = callbacks,
                onState = { _agentState.value = it },
            )
            _isInspectingPreview.value = false
            resolveCloudRenderApproval(false)
            AgentService.stop(app, "agent")
            when (err) {
                "MODEL_NOT_CONFIGURED" -> showToast(app.getString(R.string.toast_model_not_selected))
                "API_KEY_MISSING" -> showToast(app.getString(R.string.toast_api_key_missing))
                null -> Unit
                else -> showToast(err)
            }
        }
    }

    fun stopAgent() {
        resolveCloudRenderApproval(false)
        _isInspectingPreview.value = false
        agentJob?.cancel()
        _agentState.value = AgentLiveState(isRunning = false)
        AgentService.stop(app, "agent")
    }

    fun runTranscriptionOnActiveProject() {
        val pid = _activeProjectId.value ?: return
        if (_isTranscribing.value) return
        viewModelScope.launch {
            val proj = dao.project(pid)?.toDomain() ?: return@launch
            val srcFile = proj.sourceVideoPath?.let { File(it) }
                ?: storage.listProjectFiles(pid, "assets").firstOrNull {
                    it.extension.lowercase() in setOf("mp4", "m4a", "wav", "mp3", "mov")
                }
            if (srcFile == null || !srcFile.exists()) {
                showToast(app.getString(R.string.toast_attach_media_for_asr))
                return@launch
            }
            _isTranscribing.value = true
            try {
                val s = settings.value
                val res = container.tinyAsr.transcribeFile(srcFile, s.tinyAsrLanguage, s.autoDetectTinyLid, s.sileroVadThreshold)
                res.fold(
                    onSuccess = { tr ->
                        dao.upsertTranscript(
                            TranscriptEntity(
                                id = UUID.randomUUID().toString(),
                                projectId = pid,
                                language = tr.language,
                                durationSec = tr.durationSec,
                                fullText = tr.text,
                                wordsJson = json.encodeToString(tr.words),
                                engine = tr.engine,
                                createdAt = System.currentTimeMillis(),
                            )
                        )
                        storage.writeProjectText(pid, "transcripts/latest.json", json.encodeToString(tr))
                        showToast(app.getString(R.string.toast_asr_done, tr.words.size))
                    },
                    onFailure = { showToast(it.message ?: app.getString(R.string.toast_asr_unavailable)) },
                )
            } finally {
                _isTranscribing.value = false
            }
        }
    }

    fun startExport(
        preset: RenderPreset,
        withGraphics: Boolean,
        engineMode: RenderEngineMode,
    ) {
        val pid = _activeProjectId.value ?: return
        exportJob?.cancel()
        exportJob = viewModelScope.launch {
            val proj = dao.project(pid)?.toDomain() ?: return@launch
            val curSettings = settings.value
            if (engineMode == RenderEngineMode.REMOTE_PRODUCER) {
                if (curSettings.externalProducerUrl.isBlank()) {
                    _renderProgress.value = RenderProgress(false, error = app.getString(R.string.toast_remote_url_missing))
                    return@launch
                }
                _renderProgress.value = RenderProgress(true, statusText = app.getString(R.string.export_submitting), percent = 15)
                val res = container.exporter.submitRemoteRender(curSettings.externalProducerUrl, _compositionHtml.value, preset)
                res.fold(
                    onSuccess = { _renderProgress.value = RenderProgress(false, percent = 100, outputPath = it) },
                    onFailure = { _renderProgress.value = RenderProgress(false, error = it.message ?: "Remote render failed") },
                )
                return@launch
            }

            if (proj.durationSec <= 0.0 && proj.sourceVideoPath == null) {
                _renderProgress.value = RenderProgress(false, error = app.getString(R.string.toast_export_empty))
                return@launch
            }

            val fileName = "${proj.id}_${preset.id}_${System.currentTimeMillis() % 10000}.mp4"
            val outFile = withContext(Dispatchers.IO) { storage.resolveSafe(pid, "exports/$fileName") }
            AgentService.start(app, app.getString(R.string.export_cta), 0, "export")
            RuntimeNotifier.registerCancel("export") { cancelExport() }

            val compId = HyperFramesLinter.extractCompositionId(_compositionHtml.value) ?: "main"
            val res = container.exporter.exportCompositionToMp4(
                compositionHtml = _compositionHtml.value,
                compositionId = compId,
                durationSec = proj.durationSec.coerceIn(1.0, 60.0),
                preset = preset,
                sourceVideoFile = proj.sourceVideoPath?.let { File(it) },
                withGraphics = withGraphics,
                outputFile = outFile,
                lowRamSafeMode = curSettings.lowRamSafeMode,
                onProgress = { p ->
                    _renderProgress.value = p
                    RuntimeNotifier.update("${p.percent}%", p.percent, "export")
                },
            )
            AgentService.stop(app, "export")
            res.onSuccess { file ->
                dao.upsertAsset(
                    AssetEntity(
                        id = UUID.randomUUID().toString(),
                        projectId = pid,
                        name = file.name,
                        relativePath = "exports/${file.name}",
                        kind = AssetKind.EXPORT.name,
                        sizeBytes = file.length(),
                        durationMs = (proj.durationSec * 1000).toLong(),
                        createdAt = System.currentTimeMillis(),
                    )
                )
                refreshSystemInfo()
            }
        }
    }

    fun cancelExport() {
        exportJob?.cancel()
        exportJob = null
        _renderProgress.value = RenderProgress(isRunning = false)
        AgentService.stop(app, "export")
    }

    fun resetRenderProgress() {
        _renderProgress.value = RenderProgress()
    }

    fun applyStyleToActiveProject(style: StylePreset) {
        val targetId = _activeProjectId.value ?: projects.value.firstOrNull()?.id ?: run {
            showToast(app.getString(R.string.projects_empty_title))
            return
        }
        viewModelScope.launch {
            dao.setProjectStyle(targetId, style.id, System.currentTimeMillis())
            val updated = withContext(Dispatchers.IO) {
                val html = runCatching { storage.readProjectText(targetId, "compositions/index.html") }.getOrDefault("")
                if (html.isNotBlank() && style.paletteHex.size >= 4) {
                    val u = html
                        .replace(Regex("--mp-primary:\\s*#[0-9a-fA-F]{6}"), "--mp-primary: ${style.paletteHex[1]}")
                        .replace(Regex("--mp-sky:\\s*#[0-9a-fA-F]{6}"), "--mp-sky: ${style.paletteHex[2]}")
                        .replace(Regex("--mp-cyan:\\s*#[0-9a-fA-F]{6}"), "--mp-cyan: ${style.paletteHex[3]}")
                    storage.writeProjectText(targetId, "compositions/index.html", u)
                    u
                } else null
            }
            if (updated != null && _activeProjectId.value == targetId) {
                _compositionHtml.value = updated
                _previewReloadVersion.value++
            }
            showToast(app.getString(R.string.toast_style_applied, style.name))
        }
    }

    fun deleteStyle(style: StylePreset) {
        viewModelScope.launch {
            dao.deleteStyle(style.id)
            withContext(Dispatchers.IO) {
                style.skillPath?.let { path ->
                    runCatching {
                        val root = storage.userSkillsRoot.canonicalFile
                        val parent = File(path).canonicalFile.parentFile
                        if (parent != null && parent.path.startsWith(root.path + File.separator)) {
                            parent.deleteRecursively()
                        }
                    }
                }
            }
            refreshSystemInfo()
        }
    }

    /**
     * Real local keyframe extraction + palette sampling, or real noembed metadata fetch when URL + allowWebMedia.
     * No fake delays or invented defaults.
     */
    fun startStyleAnalysis(sourceUrl: String, localVideoUri: Uri?, allowWebMedia: Boolean) {
        viewModelScope.launch {
            val trimmedUrl = sourceUrl.trim()
            if (localVideoUri == null && trimmedUrl.isBlank()) {
                _styleAnalysis.value = StyleAnalysisState(error = app.getString(R.string.clone_error_empty))
                return@launch
            }
            if (localVideoUri == null && !allowWebMedia) {
                _styleAnalysis.value = StyleAnalysisState(error = app.getString(R.string.clone_error_web_disabled))
                return@launch
            }

            _styleAnalysis.value = StyleAnalysisState(isRunning = true, completedSteps = 0, currentStepIndex = 0, sourceRef = trimmedUrl)

            if (localVideoUri != null) {
                val tmp = File(storage.framesCacheDir, "style_ref_${System.currentTimeMillis()}.mp4")
                val analyzed = runCatching {
                    withContext(Dispatchers.IO) {
                        app.contentResolver.openInputStream(localVideoUri)?.use { input ->
                            tmp.outputStream().use { out -> input.copyTo(out) }
                        } ?: error("Unable to open video")
                        MediaPipeline.analyzeLocalKeyframes(tmp, 4)
                    }
                }.also { tmp.delete() }

                analyzed.fold(
                    onSuccess = { res ->
                        val savedPaths = withContext(Dispatchers.IO) {
                            res.keyframeJpegs.mapIndexed { idx, bytes ->
                                val f = File(storage.framesCacheDir, "kf_${System.currentTimeMillis()}_$idx.jpg")
                                f.writeBytes(bytes)
                                f.absolutePath
                            }
                        }
                        val preset = StylePreset(
                            id = "style_${UUID.randomUUID().toString().take(8)}",
                            name = "",
                            subtitle = if (res.estimatedCutSec > 0.0) "${res.estimatedCutSec}s" else "",
                            paletteHex = res.paletteHex,
                            typography = "",
                            captionStyle = "",
                            pacingLabel = if (res.estimatedCutSec > 0.0) "${res.estimatedCutSec}s" else "",
                            motionTag = "",
                            avgCutSec = res.estimatedCutSec,
                            matchScore = 0,
                            isUserCreated = true,
                        )
                        _styleAnalysis.value = StyleAnalysisState(
                            isRunning = false,
                            completedSteps = 5,
                            currentStepIndex = -1,
                            sourceRef = trimmedUrl,
                            keyframePaths = savedPaths,
                            result = preset,
                        )
                    },
                    onFailure = { e ->
                        _styleAnalysis.value = StyleAnalysisState(
                            isRunning = false,
                            sourceRef = trimmedUrl,
                            error = e.message ?: app.getString(R.string.clone_error_failed),
                        )
                    },
                )
            } else {
                val titleRes = withContext(Dispatchers.IO) {
                    runCatching {
                        val req = Request.Builder()
                            .url("https://noembed.com/embed?url=${URLEncoder.encode(trimmedUrl, "UTF-8")}")
                            .header("User-Agent", "MpiforAndroid/1.0")
                            .build()
                        httpClient.newCall(req).execute().use { resp ->
                            if (!resp.isSuccessful) error("HTTP ${resp.code}")
                            val body = resp.body?.string().orEmpty()
                            val titleMatch = Regex("\"title\"\\s*:\\s*\"([^\"]+)\"").find(body)?.groupValues?.get(1)
                            titleMatch.orEmpty()
                        }
                    }
                }
                titleRes.fold(
                    onSuccess = { title ->
                        val preset = StylePreset(
                            id = "style_${UUID.randomUUID().toString().take(8)}",
                            name = title.take(40),
                            subtitle = trimmedUrl,
                            paletteHex = emptyList(),
                            typography = "",
                            captionStyle = "",
                            pacingLabel = "",
                            motionTag = "",
                            avgCutSec = 0.0,
                            matchScore = 0,
                            isUserCreated = true,
                        )
                        _styleAnalysis.value = StyleAnalysisState(
                            isRunning = false,
                            completedSteps = 5,
                            currentStepIndex = -1,
                            sourceRef = trimmedUrl,
                            result = preset,
                        )
                    },
                    onFailure = { e ->
                        _styleAnalysis.value = StyleAnalysisState(
                            isRunning = false,
                            sourceRef = trimmedUrl,
                            error = e.message ?: app.getString(R.string.clone_error_failed),
                        )
                    },
                )
            }
        }
    }

    fun resetStyleAnalysis() {
        _styleAnalysis.value = StyleAnalysisState()
    }

    fun saveClonedStyle(customName: String, preset: StylePreset) {
        viewModelScope.launch {
            val finalName = customName.trim()
            if (finalName.isBlank()) return@launch
            val slug = finalName.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifBlank { "style-${System.currentTimeMillis() % 10000}" }
            val skillMd = buildString {
                appendLine("---")
                appendLine("name: $slug")
                appendLine("description: User style \"$finalName\"")
                appendLine("category: style")
                appendLine("---")
                appendLine("# $finalName")
                if (preset.paletteHex.isNotEmpty()) appendLine("- Palette: ${preset.paletteHex.joinToString(", ")}")
                if (preset.pacingLabel.isNotBlank()) appendLine("- Pacing: ${preset.pacingLabel}")
            }
            val skillFile = withContext(Dispatchers.IO) {
                container.skillStore.saveUserSkill(slug, skillMd)
            }
            dao.upsertStyle(
                StyleEntity(
                    id = preset.id,
                    name = finalName,
                    subtitle = preset.subtitle,
                    paletteJson = json.encodeToString(preset.paletteHex),
                    typography = preset.typography,
                    captionStyle = preset.captionStyle,
                    pacingLabel = preset.pacingLabel,
                    motionTag = preset.motionTag,
                    energyTag = preset.energyTag,
                    avgCutSec = preset.avgCutSec,
                    matchScore = preset.matchScore,
                    skillPath = skillFile.absolutePath,
                    isUserCreated = true,
                    createdAt = System.currentTimeMillis(),
                )
            )
            refreshSystemInfo()
            _styleAnalysis.value = StyleAnalysisState()
            showToast(app.getString(R.string.toast_style_saved, finalName))
        }
    }

    fun importAsset(uri: Uri, targetProjectId: String? = null) {
        viewModelScope.launch {
            val pid = targetProjectId ?: _activeProjectId.value ?: projects.value.firstOrNull()?.id ?: run {
                showToast(app.getString(R.string.projects_empty_title))
                return@launch
            }
            val file = withContext(Dispatchers.IO) {
                runCatching { storage.importUriToProject(pid, uri, "assets") }.getOrNull()
            } ?: return@launch
            val ext = file.extension.lowercase()
            val kind = when (ext) {
                "mp4", "mov", "webm", "mkv" -> AssetKind.VIDEO
                "mp3", "m4a", "wav", "ogg" -> AssetKind.AUDIO
                "svg" -> AssetKind.SVG
                "ttf", "otf", "woff2" -> AssetKind.FONT
                else -> AssetKind.IMAGE
            }
            var durMs = 0L
            if (kind == AssetKind.VIDEO) {
                dao.setProjectSourceVideo(pid, file.absolutePath, System.currentTimeMillis())
                val probe = runCatching { MediaPipeline.probeMedia(file) }.getOrNull()
                if (probe != null && probe.durationSec > 0.0) {
                    durMs = (probe.durationSec * 1000).toLong()
                    dao.setProjectDuration(pid, probe.durationSec, System.currentTimeMillis())
                }
            }
            dao.upsertAsset(
                AssetEntity(
                    id = UUID.randomUUID().toString(),
                    projectId = pid,
                    name = file.name,
                    relativePath = "assets/${file.name}",
                    kind = kind.name,
                    sizeBytes = file.length(),
                    durationMs = durMs,
                    createdAt = System.currentTimeMillis(),
                )
            )
            if (_activeProjectId.value == pid) {
                _waveformBars.value = MediaPipeline.computeWaveformBars(file, 24)
            }
            refreshSystemInfo()
        }
    }

    fun deleteAsset(asset: ProjectAsset) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                runCatching { storage.resolveSafe(asset.projectId, asset.relativePath).delete() }
            }
            dao.deleteAsset(asset.id)
            refreshSystemInfo()
        }
    }

    // Settings Actions
    fun setLanguage(lang: AppLanguage) {
        viewModelScope.launch {
            container.settings.setLanguage(lang)
            val locales = when (lang) {
                AppLanguage.SYSTEM -> LocaleListCompat.getEmptyLocaleList()
                AppLanguage.EN -> LocaleListCompat.forLanguageTags("en")
                AppLanguage.RU -> LocaleListCompat.forLanguageTags("ru")
            }
            AppCompatDelegate.setApplicationLocales(locales)
        }
    }

    fun saveProviderConfig(type: ProviderType, model: String, baseUrl: String, rawApiKey: String?) {
        viewModelScope.launch {
            container.settings.setActiveProvider(
                type.id,
                model.trim().ifBlank { type.defaultModel },
                baseUrl.trim().ifBlank { type.defaultBaseUrl },
            )
            if (rawApiKey != null) {
                container.keyStore.saveApiKey(type.id, rawApiKey)
            }
            _keyCheckState.value = KeyCheckState.Idle
            _keyVersion.value++
        }
    }

    fun hasKey(providerId: String): Boolean = providerId.isNotBlank() && container.keyStore.hasKey(providerId)
    fun maskedKey(providerId: String): String = if (providerId.isBlank()) "" else container.keyStore.maskedKey(providerId)

    fun testActiveKey() {
        viewModelScope.launch {
            val s = settings.value
            val type = ProviderType.entries.firstOrNull { it.id == s.activeProviderId }
            if (type == null || s.activeModelId.isBlank()) {
                _keyCheckState.value = KeyCheckState.Failed(app.getString(R.string.toast_model_not_selected))
                return@launch
            }
            _keyCheckState.value = KeyCheckState.Testing
            val key = container.keyStore.getApiKey(type.id)
            val cfg = ProviderConfig(type.id, type, s.activeModelId, s.activeBaseUrl.ifBlank { type.defaultBaseUrl })
            val res = ByokClient.testConnection(cfg, key)
            _keyCheckState.value = res.fold(
                onSuccess = { KeyCheckState.Connected },
                onFailure = { KeyCheckState.Failed(it.message?.take(80) ?: "Error") },
            )
        }
    }

    fun setModelFallback(enabled: Boolean) = viewModelScope.launch { container.settings.setModelFallback(enabled) }
    fun setVisionPermission(enabled: Boolean) = viewModelScope.launch { container.settings.setVisionFramePermission(enabled) }
    fun setAllowWebMedia(enabled: Boolean) = viewModelScope.launch { container.settings.setAllowWebMedia(enabled) }
    fun setRenderPreset(preset: RenderPreset) = viewModelScope.launch { container.settings.setRenderPreset(preset) }
    fun setPreviewQuality(q: String) = viewModelScope.launch { container.settings.setPreviewQuality(q) }
    fun setLowRamSafeMode(enabled: Boolean) = viewModelScope.launch { container.settings.setLowRamSafeMode(enabled) }
    fun setExternalProducerUrl(url: String) = viewModelScope.launch { container.settings.setExternalProducerUrl(url) }
    fun setTinyAsrLanguage(lang: String) = viewModelScope.launch { container.settings.setTinyAsrLanguage(lang) }
    fun setAutoDetectTinyLid(enabled: Boolean) = viewModelScope.launch { container.settings.setAutoDetectTinyLid(enabled) }
    fun setSileroVadThreshold(v: Float) = viewModelScope.launch { container.settings.setSileroVadThreshold(v) }

    fun importTinyAsrPack(uri: Uri) {
        viewModelScope.launch {
            val lang = settings.value.tinyAsrLanguage
            val res = withContext(Dispatchers.IO) {
                container.tinyAsr.importPackUri(uri, "tinyasr_${lang}.tzf")
            }
            refreshSystemInfo()
            showToast(res.fold({ app.getString(R.string.toast_imported, it.name) }, { it.message ?: "Import failed" }))
        }
    }

    fun importSkill(uri: Uri) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                container.skillStore.importSkillUri(uri)
            }
            refreshSystemInfo()
            showToast(res.fold({ app.getString(R.string.toast_imported, "@${it.name}") }, { it.message ?: "Import failed" }))
        }
    }

    fun clearCache() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                storage.clearTransientCache()
            }
            refreshSystemInfo()
        }
    }

    override fun onCleared() {
        resolveCloudRenderApproval(false)
        frameCaptureHook = null
        playbackJob?.cancel()
        messageCollectJob?.cancel()
        transcriptCollectJob?.cancel()
        super.onCleared()
    }

    fun projectFile(projectId: String, relativePath: String): File? =
        runCatching { storage.resolveSafe(projectId, relativePath) }.getOrNull()

    companion object {
        private const val GITHUB_PAT_KEY_ID = "github_actions_pat"
    }

    private fun ProjectEntity.toDomain() = VideoProject(
        id = id,
        name = name,
        mode = ProjectMode.entries.firstOrNull { it.name == mode } ?: ProjectMode.HYPERFRAMES,
        durationSec = durationSec,
        width = width,
        height = height,
        fps = fps,
        sourceVideoPath = sourceVideoPath,
        compositionPath = compositionPath,
        activeStyleId = activeStyleId,
        coverKey = coverKey,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

    private fun StyleEntity.toDomain() = StylePreset(
        id = id,
        name = name,
        subtitle = subtitle,
        paletteHex = runCatching { json.decodeFromString<List<String>>(paletteJson) }.getOrDefault(emptyList()),
        typography = typography,
        captionStyle = captionStyle,
        pacingLabel = pacingLabel,
        motionTag = motionTag,
        energyTag = energyTag,
        avgCutSec = avgCutSec,
        matchScore = matchScore,
        skillPath = skillPath,
        isUserCreated = isUserCreated,
        createdAt = createdAt,
    )

    private fun AssetEntity.toDomain() = ProjectAsset(
        id = id,
        projectId = projectId,
        name = name,
        relativePath = relativePath,
        kind = AssetKind.entries.firstOrNull { it.name == kind } ?: AssetKind.IMAGE,
        sizeBytes = sizeBytes,
        durationMs = durationMs,
        createdAt = createdAt,
    )
}
