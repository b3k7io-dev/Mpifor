package com.bekode.app.engine

import android.content.Context
import android.net.Uri
import android.util.Base64
import com.bekode.app.core.RenderPreset
import com.bekode.app.core.TranscriptResult
import com.bekode.app.core.VideoProject
import com.bekode.app.data.storage.StorageManager
import com.bekode.app.plugins.InstallState
import com.bekode.app.plugins.PluginId
import com.bekode.app.plugins.PluginManager
import com.bekode.app.skills.SkillStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.coroutines.coroutineContext

enum class ProjectBundleType {
    PROJECT_ONLY,
    WITH_GITHUB_ACTIONS,
    WITH_COLAB,
}

data class ExportBundleResult(
    val fileCount: Int,
    val totalBytesWritten: Long,
)

/**
 * Streams portable `.mpifor.zip` project archives directly to a SAF Uri OutputStream
 * without loading entire assets into memory (4 GB RAM safe).
 */
class ProjectExporter(
    private val context: Context,
    private val storage: StorageManager,
    private val pluginManager: PluginManager,
    private val skillStore: SkillStore,
    private val httpClient: OkHttpClient,
) {
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }

    fun suggestedFilename(project: VideoProject, bundleType: ProjectBundleType): String {
        val slug = project.name
            .lowercase()
            .replace(Regex("[^a-z0-9._-]+"), "_")
            .trim('_')
            .ifBlank { project.id }
            .take(50)
        return when (bundleType) {
            ProjectBundleType.PROJECT_ONLY -> "$slug.mpifor.zip"
            ProjectBundleType.WITH_GITHUB_ACTIONS -> "${slug}_github_actions.mpifor.zip"
            ProjectBundleType.WITH_COLAB -> "${slug}_colab.mpifor.zip"
        }
    }

    suspend fun writeProjectZipToUri(
        destUri: Uri,
        project: VideoProject,
        preset: RenderPreset,
        withGraphics: Boolean,
        bundleType: ProjectBundleType,
        latestTranscript: TranscriptResult? = null,
        onProgress: (percent: Int, currentFile: String) -> Unit = { _, _ -> },
    ): Result<ExportBundleResult> = withContext(Dispatchers.IO) {
        runCatching {
            val projDir = storage.projectDir(project.id).canonicalFile
            val compFile = storage.ensureStarterComposition(project.id)
            val allFiles = mutableListOf<Pair<String, File>>()
            val seenNames = mutableSetOf<String>()

            // Include compositions/, assets/, and transcripts/ from the project folder
            listOf("compositions", "assets", "transcripts").forEach { sub ->
                val dir = File(projDir, sub)
                if (!dir.exists()) return@forEach
                dir.walkTopDown().filter { it.isFile }.forEach { f ->
                    val rel = f.canonicalFile.relativeTo(projDir).path.replace('\\', '/')
                    if (isSafeRelativeEntry(rel) && seenNames.add(rel)) {
                        allFiles.add(rel to f)
                    }
                }
            }

            // Include active local user style skill if present and confined to skills/user
            val userSkillsRoot = storage.userSkillsRoot.canonicalFile
            skillStore.loadAllSkills()
                .filter { it.filePath != null && it.filePath.startsWith(userSkillsRoot.path + File.separator) }
                .forEach { sk ->
                    val f = File(sk.filePath!!).canonicalFile
                    if (f.exists() && f.isFile) {
                        val rel = "skills/user/${f.parentFile?.name ?: sk.name}/${f.name}"
                        if (isSafeRelativeEntry(rel) && seenNames.add(rel)) {
                            allFiles.add(rel to f)
                        }
                    }
                }

            val totalBytes = allFiles.sumOf { it.second.length() }.coerceAtLeast(1L)
            var bytesCopied = 0L
            var fileCount = 0
            val buffer = ByteArray(64 * 1024)

            val outputStream = context.contentResolver.openOutputStream(destUri, "w")
                ?: error("Unable to open destination file stream")

            ZipOutputStream(BufferedOutputStream(outputStream, 64 * 1024)).use { zos ->
                zos.setLevel(Deflater.DEFAULT_COMPRESSION)

                // 1. mpifor.project.json
                val metaJson = buildProjectMetadataJson(project, preset, withGraphics)
                writeTextEntry(zos, "mpifor.project.json", metaJson, seenNames)
                fileCount++

                // 2. Root index.html copy for HyperFrames CLI convenience
                if (compFile.exists() && !seenNames.contains("index.html")) {
                    streamFileEntry(zos, "index.html", compFile, buffer) {}
                    seenNames.add("index.html")
                    fileCount++
                }

                // 3. transcript.json (from DB if not already written under transcripts/latest.json)
                if (latestTranscript != null && !seenNames.contains("transcript.json")) {
                    writeTextEntry(zos, "transcript.json", json.encodeToString(latestTranscript), seenNames)
                    fileCount++
                }

                // 4. Optional cloud rendering workflow / notebook files
                when (bundleType) {
                    ProjectBundleType.WITH_GITHUB_ACTIONS -> {
                        writeTextEntry(
                            zos,
                            ".github/workflows/render-mpifor.yml",
                            CloudRenderTemplates.generateGitHubActionsWorkflow(project, preset, withGraphics),
                            seenNames,
                        )
                        writeTextEntry(
                            zos,
                            "render_mpifor.mjs",
                            CloudRenderTemplates.generateRenderScriptMjs(project.durationSec),
                            seenNames,
                        )
                        fileCount += 2
                    }
                    ProjectBundleType.WITH_COLAB -> {
                        writeTextEntry(
                            zos,
                            "render_mpifor.ipynb",
                            CloudRenderTemplates.generateColabNotebookJson(project, preset, withGraphics),
                            seenNames,
                        )
                        writeTextEntry(
                            zos,
                            "render_mpifor.mjs",
                            CloudRenderTemplates.generateRenderScriptMjs(project.durationSec),
                            seenNames,
                        )
                        fileCount += 2
                    }
                    ProjectBundleType.PROJECT_ONLY -> Unit
                }

                // 5. Stream project files directly from disk -> ZipOutputStream
                for ((entryName, file) in allFiles) {
                    coroutineContext.ensureActive()
                    onProgress(((bytesCopied * 100L) / totalBytes).toInt().coerceIn(0, 99), entryName)
                    val entry = ZipEntry(entryName)
                    zos.putNextEntry(entry)
                    try {
                        FileInputStream(file).use { fis ->
                            while (true) {
                                coroutineContext.ensureActive()
                                val read = fis.read(buffer)
                                if (read < 0) break
                                zos.write(buffer, 0, read)
                                bytesCopied += read
                            }
                        }
                    } finally {
                        zos.closeEntry()
                    }
                    fileCount++
                }
                zos.finish()
            }

            onProgress(100, "")
            ExportBundleResult(fileCount = fileCount, totalBytesWritten = bytesCopied)
        }
    }

    suspend fun writeColabNotebookToUri(
        destUri: Uri,
        project: VideoProject,
        preset: RenderPreset,
        withGraphics: Boolean,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val content = CloudRenderTemplates.generateColabNotebookJson(project, preset, withGraphics)
            val os = context.contentResolver.openOutputStream(destUri, "w")
                ?: error("Unable to open destination file stream")
            os.bufferedWriter(Charsets.UTF_8).use { it.write(content) }
        }
    }

    /**
     * Optionally pushes the workflow YAML, project metadata, render script, and index.html
     * to a user-specified GitHub repository using their encrypted PAT (HTTPS GitHub REST API).
     */
    suspend fun pushWorkflowToGitHub(
        pat: String,
        ownerRepo: String,
        branch: String,
        project: VideoProject,
        preset: RenderPreset,
        withGraphics: Boolean,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanPat = pat.trim()
            require(cleanPat.isNotBlank()) { "GitHub token is empty" }
            val cleanRepo = ownerRepo.trim().removePrefix("https://github.com/").trim('/')
            require(cleanRepo.matches(Regex("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$"))) {
                "Repository must be in owner/repo format"
            }
            val cleanBranch = branch.trim().ifBlank { "main" }

            val compHtml = runCatching {
                storage.readProjectText(project.id, "compositions/index.html")
            }.getOrDefault("")
            val filesToPush = mapOf(
                ".github/workflows/render-mpifor.yml" to CloudRenderTemplates.generateGitHubActionsWorkflow(project, preset, withGraphics),
                "render_mpifor.mjs" to CloudRenderTemplates.generateRenderScriptMjs(project.durationSec),
                "mpifor.project.json" to buildProjectMetadataJson(project, preset, withGraphics),
                "index.html" to compHtml,
            )

            filesToPush.forEach { (path, content) ->
                putGitHubContent(
                    pat = cleanPat,
                    ownerRepo = cleanRepo,
                    branch = cleanBranch,
                    path = path,
                    textContent = content,
                    message = "Update $path from Mpifor",
                )
            }
            "https://github.com/$cleanRepo/actions"
        }
    }

    private fun putGitHubContent(
        pat: String,
        ownerRepo: String,
        branch: String,
        path: String,
        textContent: String,
        message: String,
    ) {
        val url = "https://api.github.com/repos/$ownerRepo/contents/$path"
        val getReq = Request.Builder()
            .url("$url?ref=$branch")
            .header("Authorization", "Bearer $pat")
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "MpiforAndroid/1.0")
            .build()

        val existingSha = httpClient.newCall(getReq).execute().use { resp ->
            if (resp.isSuccessful) {
                runCatching { JSONObject(resp.body?.string().orEmpty()).optString("sha").ifBlank { null } }.getOrNull()
            } else null
        }

        val payload = JSONObject().apply {
            put("message", message)
            put("content", Base64.encodeToString(textContent.toByteArray(Charsets.UTF_8), Base64.NO_WRAP))
            put("branch", branch)
            if (existingSha != null) put("sha", existingSha)
        }
        val putReq = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $pat")
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "MpiforAndroid/1.0")
            .put(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        httpClient.newCall(putReq).execute().use { resp ->
            if (!resp.isSuccessful) {
                error("GitHub API HTTP ${resp.code} on $path")
            }
        }
    }

    private fun buildProjectMetadataJson(
        project: VideoProject,
        preset: RenderPreset,
        withGraphics: Boolean,
    ): String {
        val sourceRel = project.sourceVideoPath?.let { path ->
            val f = File(path).canonicalFile
            val root = storage.projectDir(project.id).canonicalFile
            if (f.exists() && f.path.startsWith(root.path + File.separator)) {
                f.relativeTo(root).path.replace('\\', '/')
            } else null
        }
        val pluginsObj = buildJsonObject {
            PluginId.entries.forEach { p ->
                val state = pluginManager.pluginStates.value[p.id]
                if (state is InstallState.Installed) {
                    put(p.id, state.version)
                }
            }
        }
        val meta = buildJsonObject {
            put("format", "mpifor.project")
            put("schemaVersion", 1)
            put("id", project.id)
            put("name", project.name)
            put("mode", project.mode.name)
            put("width", preset.width)
            put("height", preset.height)
            put("fps", preset.fps)
            put("bitrateBps", preset.bitrateBps)
            put("durationSec", project.durationSec)
            put("withGraphics", withGraphics)
            put("compositionPath", project.compositionPath)
            if (sourceRel != null) put("sourceVideoRelativePath", sourceRel)
            project.activeStyleId?.let { put("activeStyleId", it) }
            putJsonObject("installedPlugins") {
                pluginsObj.forEach { (k, v) -> put(k, v) }
            }
            put("createdAt", project.createdAt)
            put("exportedAt", System.currentTimeMillis())
        }
        return json.encodeToString(meta) + "\n"
    }

    private fun writeTextEntry(
        zos: ZipOutputStream,
        entryName: String,
        content: String,
        seenNames: MutableSet<String>,
    ) {
        if (!isSafeRelativeEntry(entryName) || !seenNames.add(entryName)) return
        zos.putNextEntry(ZipEntry(entryName))
        try {
            zos.write(content.toByteArray(Charsets.UTF_8))
        } finally {
            zos.closeEntry()
        }
    }

    private fun streamFileEntry(
        zos: ZipOutputStream,
        entryName: String,
        file: File,
        buffer: ByteArray,
        onChunk: (Int) -> Unit,
    ) {
        zos.putNextEntry(ZipEntry(entryName))
        try {
            FileInputStream(file).use { fis ->
                while (true) {
                    val read = fis.read(buffer)
                    if (read < 0) break
                    zos.write(buffer, 0, read)
                    onChunk(read)
                }
            }
        } finally {
            zos.closeEntry()
        }
    }

    private fun isSafeRelativeEntry(name: String): Boolean =
        name.isNotBlank() &&
            !name.startsWith("/") &&
            !name.contains('\\') &&
            name.split('/').none { it == ".." || it.isBlank() }
}
