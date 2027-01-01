package com.bekode.app.core

import kotlinx.serialization.Serializable

@Serializable
enum class ProjectMode(val skillTag: String) {
    STICKMAN("stickman"),
    HYPERFRAMES("hyperframes"),
    SHORTS("captions"),
    CAPTIONS("captions"),
}

@Serializable
data class VideoProject(
    val id: String,
    val name: String,
    val mode: ProjectMode,
    val durationSec: Double = 0.0,
    val width: Int = 1080,
    val height: Int = 1920,
    val fps: Int = 30,
    val sourceVideoPath: String? = null,
    val compositionPath: String = "compositions/index.html",
    val activeStyleId: String? = null,
    val coverKey: String = "stickman",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Serializable
data class TimelineScene(
    val id: String,
    val label: String,
    val startSec: Double,
    val endSec: Double,
    val isAccent: Boolean = false,
)

@Serializable
data class StylePreset(
    val id: String,
    val name: String,
    val subtitle: String,
    val paletteHex: List<String>,
    val typography: String,
    val captionStyle: String,
    val pacingLabel: String,
    val motionTag: String,
    val energyTag: String = "",
    val avgCutSec: Double = 0.0,
    val matchScore: Int = 0,
    val skillPath: String? = null,
    val isUserCreated: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

@Serializable
data class TranscriptWord(
    val word: String,
    val start: Double,
    val end: Double,
    val confidence: Double = 0.95,
)

@Serializable
data class TranscriptResult(
    val language: String,
    val durationSec: Double,
    val text: String,
    val words: List<TranscriptWord> = emptyList(),
    val engine: String = "TinyASR",
)

@Serializable
enum class RenderPreset(
    val id: String,
    val width: Int,
    val height: Int,
    val fps: Int,
    val bitrateBps: Int,
    val displayLabel: String,
) {
    FULL_HD_30("1080_30", 1080, 1920, 30, 8_000_000, "1080×1920 30fps"),
    FULL_HD_60("1080_60", 1080, 1920, 60, 12_000_000, "1080×1920 60fps"),
    DRAFT_720("720_30", 720, 1280, 30, 4_500_000, "720p Draft"),
}

@Serializable
enum class RenderEngineMode {
    ON_DEVICE,
    EXPORT_ZIP,
    GITHUB_ACTIONS,
    GOOGLE_COLAB,
    REMOTE_PRODUCER,
}

@Serializable
data class RenderProgress(
    val isRunning: Boolean = false,
    val currentFrame: Int = 0,
    val totalFrames: Int = 0,
    val percent: Int = 0,
    val statusText: String = "",
    val outputPath: String? = null,
    val error: String? = null,
    val scaledResolution: String? = null,
)

@Serializable
data class CloudRenderRequest(
    val id: String,
    val target: RenderEngineMode,
    val preset: RenderPreset,
    val withGraphics: Boolean = true,
    val reason: String = "",
    val projectId: String = "",
    val projectName: String = "",
    val githubRepo: String = "",
    val githubBranch: String = "main",
    val remoteUrl: String = "",
)

data class ExportLaunchConfig(
    val projectId: String,
    val initialMode: RenderEngineMode = RenderEngineMode.ON_DEVICE,
    val initialPreset: RenderPreset? = null,
    val initialWithGraphics: Boolean = true,
)

@Serializable
enum class AssetKind {
    VIDEO, AUDIO, IMAGE, FONT, SVG, EXPORT
}

@Serializable
data class ProjectAsset(
    val id: String,
    val projectId: String,
    val name: String,
    val relativePath: String,
    val kind: AssetKind,
    val sizeBytes: Long,
    val durationMs: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
)

@Serializable
data class CompositionLintIssue(
    val severity: Severity,
    val code: String,
    val message: String,
) {
    enum class Severity { ERROR, WARNING }
}

@Serializable
enum class AppLanguage(val code: String) {
    SYSTEM("system"),
    EN("en"),
    RU("ru"),
}

@Serializable
data class StyleAnalysisState(
    val isRunning: Boolean = false,
    val completedSteps: Int = 0,
    val totalSteps: Int = 5,
    val currentStepIndex: Int = -1,
    val sourceRef: String = "",
    val keyframePaths: List<String> = emptyList(),
    val result: StylePreset? = null,
    val error: String? = null,
)
