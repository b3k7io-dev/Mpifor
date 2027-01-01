package com.bekode.app.tools

import android.content.Context
import android.util.Base64
import com.bekode.app.asr.TinyAsrEngine
import com.bekode.app.core.CloudRenderRequest
import com.bekode.app.core.Diff
import com.bekode.app.core.ImageData
import com.bekode.app.core.RenderEngineMode
import com.bekode.app.core.RenderPreset
import com.bekode.app.core.StylePreset
import com.bekode.app.core.ToolCodeChange
import com.bekode.app.data.AppSettings
import com.bekode.app.data.db.CheckpointEntity
import com.bekode.app.data.db.HarnessDao
import com.bekode.app.data.db.StyleEntity
import com.bekode.app.data.db.TranscriptEntity
import com.bekode.app.data.storage.StorageManager
import com.bekode.app.engine.HyperFramesLinter
import com.bekode.app.engine.MediaPipeline
import com.bekode.app.llm.ToolSchema
import com.bekode.app.skills.SkillStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.TimeUnit

data class ToolExecutionResult(
    val outputJson: String,
    val isError: Boolean = false,
    val codeChanges: List<ToolCodeChange> = emptyList(),
    val attachedImages: List<ImageData> = emptyList(),
    val previewThumbnailPaths: List<String> = emptyList(),
)

data class CloudRenderToolOutcome(
    val approved: Boolean,
    val status: String,
    val message: String,
    val resultUrl: String? = null,
)

class VideoToolCallbacks(
    val onPreviewReload: suspend () -> Unit,
    val onCaptureFrame: suspend (timeSec: Double) -> File?,
    val onTriggerExport: suspend (preset: RenderPreset) -> Result<File>,
    val onCheckCloudRenderStatus: () -> Map<String, String> = { emptyMap() },
    val onRequestCloudRender: suspend (request: CloudRenderRequest) -> CloudRenderToolOutcome = {
        CloudRenderToolOutcome(false, "UNAVAILABLE", "Cloud render handler is unavailable.")
    },
    val onInspectingPreview: (Boolean) -> Unit = {},
)

class VideoToolRegistry(
    private val context: Context,
    private val storage: StorageManager,
    private val dao: HarnessDao,
    private val tinyAsr: TinyAsrEngine,
    private val skillStore: SkillStore,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    fun schemas(): List<ToolSchema> = listOf(
        schema("read_file", "Read a text file inside the active project folder.", mapOf("path" to "string"), listOf("path")),
        schema("write_file", "Write or overwrite a file inside the active project folder (creates undo checkpoint).", mapOf("path" to "string", "content" to "string"), listOf("path", "content")),
        schema("edit_file", "Replace exact text inside a project file (creates undo checkpoint).", mapOf("path" to "string", "old_text" to "string", "new_text" to "string"), listOf("path", "old_text", "new_text")),
        schema("list_assets", "List all media, compositions, transcripts, and exports in the active project.", emptyMap(), emptyList()),
        schema("probe_media", "Inspect duration, resolution, audio/video tracks, and bitrate of a project media file.", mapOf("path" to "string"), listOf("path")),
        schema("extract_audio", "Extract the audio track from a project video into M4A without re-encoding.", mapOf("path" to "string"), listOf("path")),
        schema("cut_clip", "Trim a project video clip using hardware-accelerated Media3 Transformer.", mapOf("src" to "string", "start_sec" to "number", "end_sec" to "number"), listOf("src", "start_sec", "end_sec")),
        schema("transcribe_audio", "Run offline TinyASR + Silero VAD transcription returning word timestamps JSON.", mapOf("path" to "string"), listOf("path")),
        schema("lint_composition", "Validate a HyperFrames HTML file for paused window.__timelines, duration, forbidden APIs, and local paths.", mapOf("html_path" to "string"), listOf("html_path")),
        schema("capture_frame", "Seek live preview to time_sec and capture a composite frame (video + HyperFrames overlay) for visual inspection.", mapOf("time_sec" to "number"), listOf("time_sec")),
        schema(
            "inspect_preview",
            "Visually inspect the live preview across multiple timestamps (default: start, middle, end; max 4 frames) and return captured preview frames plus lint_composition issues.",
            mapOf("timestamps_sec" to "array"),
            emptyList(),
        ),
        schema("preview_reload", "Reload the live HyperFrames preview WebView.", emptyMap(), emptyList()),
        schema("export_video", "Start on-device streaming H.264 MP4 export (preset: 1080_30, 1080_60, or 720_30).", mapOf("preset" to "string"), listOf("preset")),
        schema(
            "get_cloud_render_status",
            "Check which cloud render targets are configured (GitHub Actions repo/PAT presence, Remote Producer URL, Google Colab, Project ZIP) without exposing secrets.",
            emptyMap(),
            emptyList(),
        ),
        schema(
            "request_cloud_render",
            "Request a cloud render or portable project export (target: github_actions, google_colab, export_zip, remote_producer; preset: 1080_30, 1080_60, 720_30; with_graphics: boolean; reason: string). ALWAYS prompts the user for explicit approval before executing.",
            mapOf(
                "target" to "string",
                "preset" to "string",
                "with_graphics" to "boolean",
                "reason" to "string",
            ),
            listOf("target", "reason"),
        ),
        schema("search_web_media", "Search stock media (Wikimedia/Unsplash/Pexels/Google Fonts) ONLY when allow_web_media is ON.", mapOf("query" to "string", "type" to "string"), listOf("query", "type")),
        schema("download_media_asset", "Download an HTTPS media asset into project assets/ ONLY when allow_web_media is ON.", mapOf("url" to "string", "filename" to "string"), listOf("url", "filename")),
        schema("analyze_style_reference", "Analyze keyframes, palette, pacing, typography, and motion of a local video or social URL.", mapOf("url_or_path" to "string"), listOf("url_or_path")),
        schema("save_style_skill", "Save a reusable video style spec as SKILL.md under skills/user/ and register in My Styles.", mapOf("name" to "string", "spec_json" to "string"), listOf("name", "spec_json")),
    )

    suspend fun execute(
        name: String,
        argumentsJson: String,
        projectId: String,
        sessionId: String,
        turnId: String,
        settings: AppSettings,
        callbacks: VideoToolCallbacks,
    ): ToolExecutionResult = withContext(Dispatchers.IO) {
        val args = runCatching { json.parseToJsonElement(argumentsJson).jsonObject }.getOrDefault(buildJsonObject {})
        try {
            when (name) {
                "read_file" -> {
                    val path = args["path"]?.jsonPrimitive?.content ?: return@withContext err("Missing 'path'")
                    val content = storage.readProjectText(projectId, path)
                    ToolExecutionResult(jsonObj("path" to path, "content" to content.take(24_000)))
                }

                "write_file" -> {
                    val path = args["path"]?.jsonPrimitive?.content ?: return@withContext err("Missing 'path'")
                    val content = args["content"]?.jsonPrimitive?.content ?: return@withContext err("Missing 'content'")
                    val target = storage.resolveSafe(projectId, path)
                    val existed = target.exists()
                    val before = if (existed) target.readText(Charsets.UTF_8) else ""
                    saveCheckpoint(sessionId, projectId, turnId, path, before, existed)
                    storage.writeProjectText(projectId, path, content)
                    val stats = Diff.lineStats(before, content)
                    ToolExecutionResult(
                        outputJson = jsonObj("ok" to "true", "path" to path, "added" to stats.added.toString(), "removed" to stats.removed.toString()),
                        codeChanges = listOf(ToolCodeChange(path, stats.added, stats.removed)),
                    )
                }

                "edit_file" -> {
                    val path = args["path"]?.jsonPrimitive?.content ?: return@withContext err("Missing 'path'")
                    val oldText = args["old_text"]?.jsonPrimitive?.content ?: return@withContext err("Missing 'old_text'")
                    val newText = args["new_text"]?.jsonPrimitive?.content ?: return@withContext err("Missing 'new_text'")
                    val before = storage.readProjectText(projectId, path)
                    if (!before.contains(oldText)) return@withContext err("old_text not found in $path")
                    saveCheckpoint(sessionId, projectId, turnId, path, before, true)
                    val after = before.replaceFirst(oldText, newText)
                    storage.writeProjectText(projectId, path, after)
                    val stats = Diff.lineStats(before, after)
                    ToolExecutionResult(
                        outputJson = jsonObj("ok" to "true", "path" to path, "added" to stats.added.toString(), "removed" to stats.removed.toString()),
                        codeChanges = listOf(ToolCodeChange(path, stats.added, stats.removed)),
                    )
                }

                "list_assets" -> {
                    val root = storage.projectDir(projectId)
                    val files = storage.listProjectFiles(projectId)
                    val arr = buildJsonArray {
                        files.forEach { f ->
                            add(buildJsonObject {
                                put("path", f.relativeTo(root).path)
                                put("bytes", f.length())
                            })
                        }
                    }
                    ToolExecutionResult(buildJsonObject { put("files", arr) }.toString())
                }

                "probe_media" -> {
                    val path = args["path"]?.jsonPrimitive?.content ?: return@withContext err("Missing 'path'")
                    val file = storage.resolveSafe(projectId, path)
                    val probe = MediaPipeline.probeMedia(file)
                    ToolExecutionResult(json.encodeToString(probe))
                }

                "extract_audio" -> {
                    val path = args["path"]?.jsonPrimitive?.content ?: return@withContext err("Missing 'path'")
                    val src = storage.resolveSafe(projectId, path)
                    val out = storage.resolveSafe(projectId, "assets/${src.nameWithoutExtension}_audio.m4a")
                    MediaPipeline.extractAudio(src, out)
                    ToolExecutionResult(jsonObj("ok" to "true", "output" to "assets/${out.name}", "bytes" to out.length().toString()))
                }

                "cut_clip" -> {
                    val srcPath = args["src"]?.jsonPrimitive?.content ?: return@withContext err("Missing 'src'")
                    val start = args["start_sec"]?.jsonPrimitive?.doubleOrNull ?: return@withContext err("Missing 'start_sec'")
                    val end = args["end_sec"]?.jsonPrimitive?.doubleOrNull ?: return@withContext err("Missing 'end_sec'")
                    val src = storage.resolveSafe(projectId, srcPath)
                    val out = storage.resolveSafe(projectId, "assets/${src.nameWithoutExtension}_cut_${start.toInt()}_${end.toInt()}.mp4")
                    MediaPipeline.cutClip(context, src, out, start, end)
                    ToolExecutionResult(jsonObj("ok" to "true", "output" to "assets/${out.name}", "bytes" to out.length().toString()))
                }

                "transcribe_audio" -> {
                    val path = args["path"]?.jsonPrimitive?.content ?: return@withContext err("Missing 'path'")
                    val src = storage.resolveSafe(projectId, path)
                    val res = tinyAsr.transcribeFile(
                        mediaFile = src,
                        languageCode = settings.tinyAsrLanguage,
                        useTinyLid = settings.autoDetectTinyLid,
                        vadThreshold = settings.sileroVadThreshold,
                    )
                    res.fold(
                        onSuccess = { tr ->
                            val encoded = json.encodeToString(tr)
                            storage.writeProjectText(projectId, "transcripts/latest.json", encoded)
                            dao.upsertTranscript(
                                TranscriptEntity(
                                    id = UUID.randomUUID().toString(),
                                    projectId = projectId,
                                    language = tr.language,
                                    durationSec = tr.durationSec,
                                    fullText = tr.text,
                                    wordsJson = json.encodeToString(tr.words),
                                    engine = tr.engine,
                                    createdAt = System.currentTimeMillis(),
                                )
                            )
                            ToolExecutionResult(encoded)
                        },
                        onFailure = { err(it.message ?: "TinyASR transcription failed") },
                    )
                }

                "lint_composition" -> {
                    val path = args["html_path"]?.jsonPrimitive?.content ?: "compositions/index.html"
                    val html = storage.readProjectText(projectId, path)
                    val issues = HyperFramesLinter.lint(html, storage, projectId)
                    ToolExecutionResult(
                        buildJsonObject {
                            put("ok", issues.none { it.severity.name == "ERROR" })
                            put("issue_count", issues.size)
                            put("issues", json.encodeToJsonElement(kotlinx.serialization.builtins.ListSerializer(com.bekode.app.core.CompositionLintIssue.serializer()), issues))
                        }.toString()
                    )
                }

                "capture_frame" -> {
                    val timeSec = args["time_sec"]?.jsonPrimitive?.doubleOrNull ?: 0.0
                    callbacks.onInspectingPreview(true)
                    val file = try {
                        callbacks.onCaptureFrame(timeSec)
                    } finally {
                        callbacks.onInspectingPreview(false)
                    } ?: return@withContext err("Preview WebView is not ready to capture frame")
                    val bytes = file.readBytes()
                    val imgData = if (settings.visionFramePermission) {
                        ImageData("image/jpeg", Base64.encodeToString(bytes, Base64.NO_WRAP))
                    } else null
                    ToolExecutionResult(
                        outputJson = jsonObj(
                            "ok" to "true",
                            "time_sec" to timeSec.toString(),
                            "path" to file.absolutePath,
                            "vision_attached" to (imgData != null).toString(),
                            "note" to if (imgData == null) "VISION_PERMISSION_OFF: Enable Vision Frame Permission in Settings so the model can see frame pixels." else "Frame attached for visual check.",
                        ),
                        attachedImages = listOfNotNull(imgData),
                        previewThumbnailPaths = listOf(file.absolutePath),
                    )
                }

                "inspect_preview" -> {
                    val proj = dao.project(projectId)
                    val dur = proj?.durationSec ?: 0.0
                    val requestedTs = runCatching {
                        args["timestamps_sec"]?.jsonArray?.mapNotNull { it.jsonPrimitive.doubleOrNull }
                    }.getOrNull().orEmpty()
                    val timestamps = if (requestedTs.isNotEmpty()) {
                        requestedTs.map { if (dur > 0.0) it.coerceIn(0.0, dur) else it.coerceAtLeast(0.0) }.distinct().take(4)
                    } else if (dur >= 1.0) {
                        listOf(0.1.coerceAtMost(dur), (dur * 0.5), (dur - 0.2).coerceAtLeast(0.0)).distinct()
                    } else {
                        listOf(0.0)
                    }
                    val html = runCatching { storage.readProjectText(projectId, "compositions/index.html") }.getOrDefault("")
                    val issues = if (html.isNotBlank()) HyperFramesLinter.lint(html, storage, projectId) else emptyList()

                    val capturedFiles = mutableListOf<Pair<Double, File>>()
                    callbacks.onInspectingPreview(true)
                    try {
                        for (t in timestamps) {
                            val file = callbacks.onCaptureFrame(t)
                            if (file != null && file.exists()) {
                                capturedFiles.add(t to file)
                            }
                        }
                    } finally {
                        callbacks.onInspectingPreview(false)
                    }

                    if (capturedFiles.isEmpty()) {
                        return@withContext err("Preview WebView is not ready. Ask the user to keep Studio preview open or call preview_reload.")
                    }

                    val images = if (settings.visionFramePermission) {
                        capturedFiles.map { (_, file) ->
                            ImageData("image/jpeg", Base64.encodeToString(file.readBytes(), Base64.NO_WRAP))
                        }
                    } else emptyList()

                    val output = buildJsonObject {
                        put("ok", true)
                        put("duration_sec", dur)
                        put("vision_attached", images.isNotEmpty())
                        put("frames_captured", capturedFiles.size)
                        put("timestamps_sec", buildJsonArray {
                            capturedFiles.forEach { (t, _) -> add(kotlinx.serialization.json.JsonPrimitive(t)) }
                        })
                        put("lint_issue_count", issues.size)
                        put("lint_issues", json.encodeToJsonElement(
                            kotlinx.serialization.builtins.ListSerializer(com.bekode.app.core.CompositionLintIssue.serializer()),
                            issues,
                        ))
                        if (images.isEmpty()) {
                            put("note", "VISION_PERMISSION_OFF: Enable 'Vision Frame Permission' in Settings so the model can inspect preview pixels.")
                        } else {
                            put("note", "Check text readability, contrast, safe zones, overlap, and animation timing across the attached frames.")
                        }
                    }.toString()

                    ToolExecutionResult(
                        outputJson = output,
                        attachedImages = images,
                        previewThumbnailPaths = capturedFiles.map { it.second.absolutePath },
                    )
                }

                "preview_reload" -> {
                    callbacks.onPreviewReload()
                    ToolExecutionResult(jsonObj("ok" to "true"))
                }

                "export_video" -> {
                    val presetId = args["preset"]?.jsonPrimitive?.content ?: settings.defaultRenderPreset.id
                    val preset = RenderPreset.entries.firstOrNull { it.id == presetId } ?: settings.defaultRenderPreset
                    val res = callbacks.onTriggerExport(preset)
                    res.fold(
                        onSuccess = { out -> ToolExecutionResult(jsonObj("ok" to "true", "output" to out.absolutePath, "bytes" to out.length().toString())) },
                        onFailure = { err(it.message ?: "Export failed") },
                    )
                }

                "get_cloud_render_status" -> {
                    val statusMap = callbacks.onCheckCloudRenderStatus()
                    ToolExecutionResult(buildJsonObject {
                        put("ok", true)
                        statusMap.forEach { (k, v) -> put(k, v) }
                        put("vision_frame_permission", settings.visionFramePermission)
                    }.toString())
                }

                "request_cloud_render" -> {
                    val targetRaw = args["target"]?.jsonPrimitive?.content?.lowercase()?.trim()
                        ?: return@withContext err("Missing 'target'")
                    val target = when (targetRaw) {
                        "github_actions", "github", "actions" -> RenderEngineMode.GITHUB_ACTIONS
                        "google_colab", "colab" -> RenderEngineMode.GOOGLE_COLAB
                        "export_zip", "zip", "project_zip" -> RenderEngineMode.EXPORT_ZIP
                        "remote_producer", "remote", "server" -> RenderEngineMode.REMOTE_PRODUCER
                        else -> return@withContext err("Unsupported target '$targetRaw'. Use github_actions, google_colab, export_zip, or remote_producer.")
                    }
                    val presetId = args["preset"]?.jsonPrimitive?.content ?: settings.defaultRenderPreset.id
                    val preset = RenderPreset.entries.firstOrNull { it.id == presetId } ?: settings.defaultRenderPreset
                    val withGraphics = args["with_graphics"]?.jsonPrimitive?.booleanOrNull ?: true
                    val reason = args["reason"]?.jsonPrimitive?.content.orEmpty().take(400)
                    val proj = dao.project(projectId)
                    val req = CloudRenderRequest(
                        id = UUID.randomUUID().toString(),
                        target = target,
                        preset = preset,
                        withGraphics = withGraphics,
                        reason = reason,
                        projectId = projectId,
                        projectName = proj?.name.orEmpty(),
                        githubRepo = settings.githubRepo,
                        githubBranch = settings.githubBranch.ifBlank { "main" },
                        remoteUrl = settings.externalProducerUrl,
                    )
                    val outcome = callbacks.onRequestCloudRender(req)
                    ToolExecutionResult(
                        outputJson = buildJsonObject {
                            put("ok", outcome.approved)
                            put("approved", outcome.approved)
                            put("target", target.name)
                            put("status", outcome.status)
                            put("message", outcome.message)
                            outcome.resultUrl?.let { put("url", it) }
                        }.toString(),
                        isError = false,
                    )
                }

                "search_web_media" -> {
                    if (!settings.allowWebMedia) {
                        return@withContext err("WEB_MEDIA_DISABLED: 'Use web media' toggle is OFF. Work strictly with local project files.")
                    }
                    val query = args["query"]?.jsonPrimitive?.content ?: return@withContext err("Missing 'query'")
                    val type = args["type"]?.jsonPrimitive?.content ?: "image"
                    searchWebMedia(query, type)
                }

                "download_media_asset" -> {
                    if (!settings.allowWebMedia) {
                        return@withContext err("WEB_MEDIA_DISABLED: 'Use web media' toggle is OFF. Cannot download remote assets.")
                    }
                    val url = args["url"]?.jsonPrimitive?.content ?: return@withContext err("Missing 'url'")
                    val filename = args["filename"]?.jsonPrimitive?.content ?: return@withContext err("Missing 'filename'")
                    downloadMediaAsset(projectId, url, filename)
                }

                "analyze_style_reference" -> {
                    val ref = args["url_or_path"]?.jsonPrimitive?.content ?: return@withContext err("Missing 'url_or_path'")
                    analyzeStyleReference(projectId, ref, settings.allowWebMedia)
                }

                "save_style_skill" -> {
                    val styleName = args["name"]?.jsonPrimitive?.content ?: return@withContext err("Missing 'name'")
                    val specJson = args["spec_json"]?.jsonPrimitive?.content ?: "{}"
                    saveStyleSkill(styleName, specJson)
                }

                else -> err("Unknown tool: $name")
            }
        } catch (e: Exception) {
            err(e.message ?: "Tool $name failed")
        }
    }

    private fun searchWebMedia(query: String, type: String): ToolExecutionResult {
        val enc = URLEncoder.encode(query, "UTF-8")
        if (type.equals("font", ignoreCase = true)) {
            val cssUrl = "https://fonts.google.com/specimen/${query.trim().replace(' ', '+')}"
            return ToolExecutionResult(jsonObj("ok" to "true", "type" to "font", "query" to query, "url" to cssUrl))
        }
        val apiUrl = "https://commons.wikimedia.org/w/api.php?action=query&list=search&srnamespace=6&srlimit=5&format=json&srsearch=$enc"
        val req = Request.Builder().url(apiUrl).header("User-Agent", "MpiforAndroid/1.0").build()
        return httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) err("Stock search HTTP ${resp.code}")
            else ToolExecutionResult(resp.body?.string()?.take(6000) ?: "{}")
        }
    }

    private fun downloadMediaAsset(projectId: String, url: String, filename: String): ToolExecutionResult {
        if (!url.startsWith("https://")) return err("Only HTTPS URLs are permitted.")
        val safeName = storage.sanitizeFilename(filename)
        val dest = storage.resolveSafe(projectId, "assets/$safeName")
        val req = Request.Builder().url(url).header("User-Agent", "MpiforAndroid/1.0").build()
        return httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use err("Download HTTP ${resp.code}")
            val maxBytes = 25L * 1024L * 1024L
            val len = resp.body?.contentLength() ?: -1L
            if (len > maxBytes) return@use err("Asset exceeds 25 MB safety limit.")
            dest.parentFile?.mkdirs()
            val body = resp.body ?: return@use err("Empty download body")
            var copied = 0L
            val buf = ByteArray(32 * 1024)
            body.byteStream().use { input ->
                dest.outputStream().use { output ->
                    while (true) {
                        val read = input.read(buf)
                        if (read < 0) break
                        copied += read
                        if (copied > maxBytes) {
                            dest.delete()
                            return@use err("Asset exceeds 25 MB safety limit.")
                        }
                        output.write(buf, 0, read)
                    }
                }
            }
            ToolExecutionResult(jsonObj("ok" to "true", "saved" to "assets/$safeName", "bytes" to dest.length().toString()))
        }
    }

    private suspend fun analyzeStyleReference(projectId: String, ref: String, allowWebMedia: Boolean): ToolExecutionResult {
        val isUrl = ref.startsWith("http://") || ref.startsWith("https://")
        if (isUrl) {
            if (!allowWebMedia) {
                return err("WEB_MEDIA_DISABLED: Turn ON 'Use web media' to fetch URL metadata for $ref.")
            }
            val meta = runCatching {
                val req = Request.Builder()
                    .url("https://noembed.com/embed?url=${URLEncoder.encode(ref, "UTF-8")}")
                    .header("User-Agent", "MpiforAndroid/1.0")
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("HTTP ${resp.code}")
                    resp.body?.string().orEmpty()
                }
            }.getOrElse { return err("Failed to fetch URL metadata: ${it.message}") }
            return ToolExecutionResult(
                buildJsonObject {
                    put("ok", true)
                    put("source", ref)
                    put("metadata", meta.take(2500))
                }.toString()
            )
        }
        val file = storage.resolveSafe(projectId, ref)
        val analyzed = MediaPipeline.analyzeLocalKeyframes(file, maxFrames = 4)
        return ToolExecutionResult(
            buildJsonObject {
                put("ok", true)
                put("source", ref)
                put("frames_extracted", analyzed.frameCount)
                put("palette", buildJsonArray { analyzed.paletteHex.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
                put("avg_brightness", analyzed.avgBrightness)
                put("avg_cut_sec", analyzed.estimatedCutSec)
            }.toString()
        )
    }

    private suspend fun saveStyleSkill(name: String, specJson: String): ToolExecutionResult {
        val slug = name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifBlank { "custom-style" }
        val parsed = runCatching { json.parseToJsonElement(specJson).jsonObject }.getOrDefault(buildJsonObject {})
        val typography = parsed["typography"]?.jsonPrimitive?.content.orEmpty()
        val motion = parsed["motion_tag"]?.jsonPrimitive?.content.orEmpty()
        val pacing = parsed["avg_cut_sec"]?.jsonPrimitive?.doubleOrNull ?: 0.0
        val md = """
            ---
            name: $slug
            description: User-saved video style "$name"
            category: style
            ---

            # $name

            - Typography: ${typography.ifBlank { "default" }}
            - Motion: ${motion.ifBlank { "default" }}
            - Cut Rhythm: ${if (pacing > 0) "${pacing}s" else "auto"}
            - Spec JSON:
            ```json
            $specJson
            ```
        """.trimIndent()
        val file = skillStore.saveUserSkill(slug, md)
        val palette = runCatching {
            val arr = parsed["palette"]?.let { json.decodeFromString<List<String>>(it.toString()) }
            arr.orEmpty()
        }.getOrDefault(emptyList())
        dao.upsertStyle(
            StyleEntity(
                id = "style_$slug",
                name = name,
                subtitle = listOf(typography, motion).filter { it.isNotBlank() }.joinToString(" · "),
                paletteJson = json.encodeToString(palette),
                typography = typography,
                captionStyle = parsed["caption_style"]?.jsonPrimitive?.content.orEmpty(),
                pacingLabel = if (pacing > 0) "${pacing}s" else "",
                motionTag = motion,
                energyTag = parsed["energy_tag"]?.jsonPrimitive?.content.orEmpty(),
                avgCutSec = pacing,
                matchScore = 0,
                skillPath = file.absolutePath,
                isUserCreated = true,
                createdAt = System.currentTimeMillis(),
            )
        )
        return ToolExecutionResult(jsonObj("ok" to "true", "skill_path" to file.absolutePath, "style_id" to "style_$slug"))
    }

    private suspend fun saveCheckpoint(
        sessionId: String,
        projectId: String,
        turnId: String,
        relPath: String,
        contentBefore: String,
        existedBefore: Boolean,
    ) {
        dao.insertCheckpoint(
            CheckpointEntity(
                id = UUID.randomUUID().toString(),
                sessionId = sessionId,
                projectId = projectId,
                turnId = turnId,
                relPath = relPath,
                contentBefore = contentBefore,
                existedBefore = existedBefore,
                createdAt = System.currentTimeMillis(),
            )
        )
    }

    private fun schema(name: String, desc: String, props: Map<String, String>, req: List<String>): ToolSchema =
        ToolSchema(
            name = name,
            description = desc,
            parametersJson = buildJsonObject {
                put("type", "object")
                put("properties", buildJsonObject {
                    props.forEach { (k, t) ->
                        put(k, buildJsonObject {
                            put("type", t)
                            if (t == "array") {
                                put("items", buildJsonObject { put("type", "number") })
                            }
                        })
                    }
                })
                if (req.isNotEmpty()) {
                    put("required", buildJsonArray { req.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
                }
            },
        )

    private fun jsonObj(vararg pairs: Pair<String, String>): String =
        buildJsonObject { pairs.forEach { (k, v) -> put(k, v) } }.toString()

    private fun err(message: String): ToolExecutionResult =
        ToolExecutionResult(jsonObj("error" to message), isError = true)
}
