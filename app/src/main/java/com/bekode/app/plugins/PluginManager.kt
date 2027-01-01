package com.bekode.app.plugins

import android.content.Context
import android.os.StatFs
import com.bekode.app.AgentService
import com.bekode.app.RuntimeNotifier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipInputStream

enum class PluginId(
    val id: String,
    val displayName: String,
    val repoLabel: String,
    val archiveUrl: String,
) {
    HYPERFRAMES(
        id = "hyperframes",
        displayName = "HyperFrames",
        repoLabel = "heygen-com/hyperframes",
        archiveUrl = "https://github.com/heygen-com/hyperframes/archive/refs/heads/main.zip",
    ),
    OPENMONTAGE(
        id = "openmontage",
        displayName = "OpenMontage",
        repoLabel = "OpenMontageInc/OpenMontage",
        archiveUrl = "https://github.com/OpenMontageInc/OpenMontage/archive/refs/heads/main.zip",
    ),
}

sealed interface InstallState {
    data object NotInstalled : InstallState
    data class Downloading(
        val percent: Int,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val bytesPerSec: Long = 0L,
    ) : InstallState
    data class Paused(
        val downloadedBytes: Long,
        val totalBytes: Long,
    ) : InstallState
    data object Extracting : InstallState
    data class Installed(
        val version: String,
        val sizeBytes: Long,
        val fileCount: Int,
        val installedAt: Long,
    ) : InstallState
    data class Error(val message: String) : InstallState
}

@Serializable
private data class InstalledPluginRecord(
    val id: String,
    val version: String,
    val sizeBytes: Long,
    val fileCount: Int,
    val installedAt: Long,
)

data class TinyAsrDownloadSpec(
    val key: String,
    val label: String,
    val filename: String,
    val url: String,
)

/**
 * Streaming GitHub plugin & TinyASR pack downloader with ZERO artificial size limits.
 * - Streams OkHttp -> disk (.part) using a small fixed buffer (4 GB RAM safe).
 * - Checks ONLY real available storage via StatFs (with a small OS margin).
 * - Extracts ZIP archives without file-count or total-size limits, while blocking path traversal (../).
 * - Supports Pause (keeps .part for HTTP Range resume), Resume, Cancel (cleans .part), speed telemetry,
 *   and Foreground Service execution so large downloads survive app backgrounding.
 */
class PluginManager(
    private val context: Context,
    private val httpClient: OkHttpClient,
) {
    val pluginsRoot: File = File(context.filesDir, "plugins").apply { mkdirs() }
    val tinyAsrModelsRoot: File = File(context.filesDir, "models/tinyasr").apply { mkdirs() }
    private val tempDir: File = File(context.cacheDir, "plugin_downloads").apply { mkdirs() }
    private val registryFile: File = File(pluginsRoot, "registry.json")
    private val registryLock = Any()

    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val pausedFlags = ConcurrentHashMap<String, Boolean>()
    private val knownTotals = ConcurrentHashMap<String, Long>()

    private val _pluginStates = MutableStateFlow<Map<String, InstallState>>(emptyMap())
    val pluginStates: StateFlow<Map<String, InstallState>> = _pluginStates.asStateFlow()

    private val _modelStates = MutableStateFlow<Map<String, InstallState>>(emptyMap())
    val modelStates: StateFlow<Map<String, InstallState>> = _modelStates.asStateFlow()

    val tinyAsrCatalog: List<TinyAsrDownloadSpec> = listOf(
        TinyAsrDownloadSpec(
            key = "ru",
            label = "RU",
            filename = "tinyasr_ru.tzf",
            url = "https://huggingface.co/datasets/mpifor/tinyasr-packs/resolve/main/tinyasr_ru.tzf",
        ),
        TinyAsrDownloadSpec(
            key = "en",
            label = "EN",
            filename = "tinyasr_en.tzf",
            url = "https://huggingface.co/datasets/mpifor/tinyasr-packs/resolve/main/tinyasr_en.tzf",
        ),
        TinyAsrDownloadSpec(
            key = "uz",
            label = "UZ",
            filename = "tinyasr_uz.tzf",
            url = "https://huggingface.co/datasets/mpifor/tinyasr-packs/resolve/main/tinyasr_uz.tzf",
        ),
        TinyAsrDownloadSpec(
            key = "vad",
            label = "Silero VAD",
            filename = "silero_vad.onnx",
            url = "https://github.com/snakers4/silero-vad/raw/master/src/silero_vad/data/silero_vad.onnx",
        ),
    )

    init {
        refreshFromDisk()
    }

    fun pluginDir(pluginId: PluginId): File = File(pluginsRoot, pluginId.id)

    fun isPluginInstalled(pluginId: PluginId): Boolean =
        _pluginStates.value[pluginId.id] is InstallState.Installed

    fun freeSpaceBytes(): Long = runCatching {
        StatFs(context.filesDir.absolutePath).availableBytes
    }.getOrDefault(Long.MAX_VALUE)

    fun refreshFromDisk() {
        val records = loadRegistry().associateBy { it.id }
        val nextPlugins = mutableMapOf<String, InstallState>()
        PluginId.entries.forEach { plugin ->
            if (activeJobs[plugin.id]?.isActive == true) {
                nextPlugins[plugin.id] = _pluginStates.value[plugin.id] ?: InstallState.NotInstalled
                return@forEach
            }
            val partZip = File(tempDir, "${plugin.id}.zip.part")
            val dir = pluginDir(plugin)
            val files = if (dir.exists()) dir.walkTopDown().filter { it.isFile }.toList() else emptyList()
            when {
                files.isNotEmpty() -> {
                    val rec = records[plugin.id]
                    val realSize = files.sumOf { it.length() }
                    nextPlugins[plugin.id] = InstallState.Installed(
                        version = rec?.version ?: "main",
                        sizeBytes = realSize,
                        fileCount = files.size,
                        installedAt = rec?.installedAt ?: dir.lastModified(),
                    )
                }
                partZip.exists() && partZip.length() > 0L -> {
                    nextPlugins[plugin.id] = InstallState.Paused(partZip.length(), knownTotals[plugin.id] ?: -1L)
                }
                else -> nextPlugins[plugin.id] = InstallState.NotInstalled
            }
        }
        _pluginStates.value = nextPlugins

        val nextModels = mutableMapOf<String, InstallState>()
        tinyAsrCatalog.forEach { spec ->
            val jobKey = "model_${spec.key}"
            if (activeJobs[jobKey]?.isActive == true) {
                nextModels[spec.key] = _modelStates.value[spec.key] ?: InstallState.NotInstalled
                return@forEach
            }
            val f = File(tinyAsrModelsRoot, spec.filename)
            val part = File(tempDir, "${spec.filename}.part")
            when {
                f.exists() && f.length() > 0L -> {
                    nextModels[spec.key] = InstallState.Installed(
                        version = "local",
                        sizeBytes = f.length(),
                        fileCount = 1,
                        installedAt = f.lastModified(),
                    )
                }
                part.exists() && part.length() > 0L -> {
                    nextModels[spec.key] = InstallState.Paused(part.length(), knownTotals[jobKey] ?: -1L)
                }
                else -> nextModels[spec.key] = InstallState.NotInstalled
            }
        }
        _modelStates.value = nextModels
    }

    fun installPlugin(plugin: PluginId, onFinished: ((Boolean) -> Unit)? = null) {
        if (activeJobs[plugin.id]?.isActive == true) return
        pausedFlags.remove(plugin.id)
        val taskKey = "dl_${plugin.id}"

        val job = scope.launch {
            val partZip = File(tempDir, "${plugin.id}.zip.part")
            val stageDir = File(pluginsRoot, ".${plugin.id}_staging")
            val finalDir = pluginDir(plugin)
            try {
                AgentService.start(context, "${plugin.displayName}…", 0, taskKey)
                RuntimeNotifier.registerCancel(taskKey) { cancelPluginDownload(plugin) }

                val resumeFrom = if (partZip.exists()) partZip.length() else 0L
                updatePluginState(plugin.id, InstallState.Downloading(0, resumeFrom, knownTotals[plugin.id] ?: -1L, 0L))

                downloadWithResume(plugin.archiveUrl, partZip, knownTotalsKey = plugin.id) { downloaded, total, speed ->
                    val pct = if (total > 0L) ((downloaded * 100L) / total).toInt().coerceIn(0, 100) else 0
                    updatePluginState(plugin.id, InstallState.Downloading(pct, downloaded, total, speed))
                    val text = formatDownloadNotif(plugin.displayName, downloaded, total, speed)
                    RuntimeNotifier.update(text, if (total > 0L) pct else null, taskKey)
                }

                updatePluginState(plugin.id, InstallState.Extracting)
                RuntimeNotifier.update("${plugin.displayName}…", null, taskKey)
                if (stageDir.exists()) stageDir.deleteRecursively()
                stageDir.mkdirs()

                val extracted = extractPluginZipSafely(partZip, stageDir, plugin)
                if (extracted.first == 0) {
                    error("No compatible skill/manifest files found in ${plugin.repoLabel}")
                }

                if (finalDir.exists()) finalDir.deleteRecursively()
                if (!stageDir.renameTo(finalDir)) {
                    stageDir.copyRecursively(finalDir, overwrite = true)
                    stageDir.deleteRecursively()
                }
                partZip.delete()
                knownTotals.remove(plugin.id)

                val now = System.currentTimeMillis()
                val realSize = finalDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
                val fileCount = finalDir.walkTopDown().count { it.isFile }
                saveRegistryRecord(InstalledPluginRecord(plugin.id, "main", realSize, fileCount, now))
                updatePluginState(plugin.id, InstallState.Installed("main", realSize, fileCount, now))
                withContext(Dispatchers.Main) { onFinished?.invoke(true) }
            } catch (ce: CancellationException) {
                if (stageDir.exists()) stageDir.deleteRecursively()
                if (pausedFlags.remove(plugin.id) == true && partZip.exists() && partZip.length() > 0L) {
                    updatePluginState(plugin.id, InstallState.Paused(partZip.length(), knownTotals[plugin.id] ?: -1L))
                } else {
                    partZip.delete()
                    knownTotals.remove(plugin.id)
                    updatePluginState(plugin.id, InstallState.NotInstalled)
                }
                throw ce
            } catch (e: Exception) {
                if (stageDir.exists()) stageDir.deleteRecursively()
                partZip.delete()
                knownTotals.remove(plugin.id)
                updatePluginState(plugin.id, InstallState.Error(e.message ?: "Download failed"))
                withContext(Dispatchers.Main) { onFinished?.invoke(false) }
            } finally {
                activeJobs.remove(plugin.id)
                AgentService.stop(context, taskKey)
            }
        }
        activeJobs[plugin.id] = job
    }

    fun pausePluginDownload(plugin: PluginId) {
        pausedFlags[plugin.id] = true
        activeJobs[plugin.id]?.cancel()
    }

    fun cancelPluginDownload(plugin: PluginId) {
        pausedFlags.remove(plugin.id)
        activeJobs.remove(plugin.id)?.cancel()
        File(tempDir, "${plugin.id}.zip.part").delete()
        knownTotals.remove(plugin.id)
        AgentService.stop(context, "dl_${plugin.id}")
        refreshFromDisk()
    }

    fun uninstallPlugin(plugin: PluginId) {
        cancelPluginDownload(plugin)
        scope.launch {
            val dir = pluginDir(plugin)
            if (dir.exists()) dir.deleteRecursively()
            removeRegistryRecord(plugin.id)
            updatePluginState(plugin.id, InstallState.NotInstalled)
        }
    }

    fun downloadTinyAsrModel(spec: TinyAsrDownloadSpec, onFinished: ((Boolean) -> Unit)? = null) {
        val jobKey = "model_${spec.key}"
        if (activeJobs[jobKey]?.isActive == true) return
        pausedFlags.remove(jobKey)
        val taskKey = "dl_$jobKey"

        val job = scope.launch {
            val partFile = File(tempDir, "${spec.filename}.part")
            val destFile = File(tinyAsrModelsRoot, spec.filename)
            try {
                AgentService.start(context, "TinyASR ${spec.label}…", 0, taskKey)
                RuntimeNotifier.registerCancel(taskKey) { cancelTinyAsrDownload(spec) }

                val resumeFrom = if (partFile.exists()) partFile.length() else 0L
                updateModelState(spec.key, InstallState.Downloading(0, resumeFrom, knownTotals[jobKey] ?: -1L, 0L))

                downloadWithResume(spec.url, partFile, knownTotalsKey = jobKey) { downloaded, total, speed ->
                    val pct = if (total > 0L) ((downloaded * 100L) / total).toInt().coerceIn(0, 100) else 0
                    updateModelState(spec.key, InstallState.Downloading(pct, downloaded, total, speed))
                    val text = formatDownloadNotif("TinyASR ${spec.label}", downloaded, total, speed)
                    RuntimeNotifier.update(text, if (total > 0L) pct else null, taskKey)
                }

                if (partFile.length() <= 0L) error("Downloaded file is empty")
                destFile.parentFile?.mkdirs()
                if (destFile.exists()) destFile.delete()
                if (!partFile.renameTo(destFile)) {
                    partFile.copyTo(destFile, overwrite = true)
                    partFile.delete()
                }
                knownTotals.remove(jobKey)
                updateModelState(
                    spec.key,
                    InstallState.Installed("downloaded", destFile.length(), 1, System.currentTimeMillis()),
                )
                withContext(Dispatchers.Main) { onFinished?.invoke(true) }
            } catch (ce: CancellationException) {
                if (pausedFlags.remove(jobKey) == true && partFile.exists() && partFile.length() > 0L) {
                    updateModelState(spec.key, InstallState.Paused(partFile.length(), knownTotals[jobKey] ?: -1L))
                } else {
                    partFile.delete()
                    knownTotals.remove(jobKey)
                    updateModelState(spec.key, InstallState.NotInstalled)
                }
                throw ce
            } catch (e: Exception) {
                partFile.delete()
                knownTotals.remove(jobKey)
                updateModelState(spec.key, InstallState.Error(e.message ?: "Download failed"))
                withContext(Dispatchers.Main) { onFinished?.invoke(false) }
            } finally {
                activeJobs.remove(jobKey)
                AgentService.stop(context, taskKey)
            }
        }
        activeJobs[jobKey] = job
    }

    fun pauseTinyAsrDownload(spec: TinyAsrDownloadSpec) {
        val jobKey = "model_${spec.key}"
        pausedFlags[jobKey] = true
        activeJobs[jobKey]?.cancel()
    }

    fun cancelTinyAsrDownload(spec: TinyAsrDownloadSpec) {
        val jobKey = "model_${spec.key}"
        pausedFlags.remove(jobKey)
        activeJobs.remove(jobKey)?.cancel()
        File(tempDir, "${spec.filename}.part").delete()
        knownTotals.remove(jobKey)
        AgentService.stop(context, "dl_$jobKey")
        refreshFromDisk()
    }

    fun deleteTinyAsrModel(spec: TinyAsrDownloadSpec) {
        cancelTinyAsrDownload(spec)
        scope.launch {
            val f = File(tinyAsrModelsRoot, spec.filename)
            if (f.exists()) f.delete()
            updateModelState(spec.key, InstallState.NotInstalled)
        }
    }

    /**
     * Reads real skill/manifest markdown or YAML summaries from an installed plugin directory.
     */
    fun readInstalledPluginSummaries(plugin: PluginId): List<Pair<String, String>> {
        val dir = pluginDir(plugin)
        if (!dir.exists()) return emptyList()
        val docs = dir.walkTopDown()
            .filter { f ->
                f.isFile && (
                    f.name.equals("SKILL.md", ignoreCase = true) ||
                        f.extension.lowercase() in setOf("yaml", "yml") ||
                        (f.name.equals("README.md", ignoreCase = true) && f.parentFile == dir)
                    )
            }
            .sortedBy { it.path }
            .take(6)
            .toList()
        return docs.mapNotNull { file ->
            val text = runCatching { file.readText(Charsets.UTF_8) }.getOrNull() ?: return@mapNotNull null
            if (text.isBlank()) null else file.relativeTo(dir).path to text.take(2500)
        }
    }

    private suspend fun downloadWithResume(
        url: String,
        target: File,
        knownTotalsKey: String,
        onProgress: (downloaded: Long, total: Long, bytesPerSec: Long) -> Unit,
    ) {
        if (!url.startsWith("https://")) error("Only HTTPS downloads are allowed")
        target.parentFile?.mkdirs()
        var existingBytes = if (target.exists()) target.length() else 0L

        val reqBuilder = Request.Builder()
            .url(url)
            .header("User-Agent", "MpiforAndroid/1.0")
        if (existingBytes > 0L) {
            reqBuilder.header("Range", "bytes=$existingBytes-")
        }

        val resp = httpClient.newCall(reqBuilder.build()).execute()
        // If stale .part exceeded remote file size, restart cleanly from byte 0
        if (resp.code == 416 && existingBytes > 0L) {
            resp.close()
            target.delete()
            existingBytes = 0L
            return downloadWithResume(url, target, knownTotalsKey, onProgress)
        }

        resp.use { r ->
            val isPartial = r.code == 206
            if (!r.isSuccessful && !isPartial) {
                error("HTTP ${r.code}")
            }
            val body = r.body ?: error("Empty response body")
            val contentLength = body.contentLength()
            val remainingBytes = if (contentLength > 0L) contentLength else 0L
            val totalBytes = when {
                isPartial && contentLength > 0L -> existingBytes + contentLength
                !isPartial && contentLength > 0L -> contentLength
                else -> -1L
            }
            if (totalBytes > 0L) knownTotals[knownTotalsKey] = totalBytes

            // Check ONLY real free space on device via StatFs (+ 16 MB OS reserve)
            ensureRealFreeSpace(remainingBytes)

            if (!isPartial && existingBytes > 0L) {
                target.delete()
                existingBytes = 0L
            }

            var downloaded = existingBytes
            var windowStartMs = System.currentTimeMillis()
            var windowStartBytes = downloaded
            var lastEmit = 0L
            var currentSpeed = 0L
            var lastSpaceCheck = 0L
            val buffer = ByteArray(64 * 1024)

            body.byteStream().use { input ->
                val raf = if (isPartial) {
                    RandomAccessFile(target, "rw").apply { seek(existingBytes) }
                } else null
                try {
                    if (raf != null) {
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            raf.write(buffer, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastSpaceCheck > 3_000L) {
                                lastSpaceCheck = now
                                ensureRealFreeSpace(0L)
                            }
                            if (now - lastEmit > 180L) {
                                val elapsed = (now - windowStartMs).coerceAtLeast(1L)
                                currentSpeed = ((downloaded - windowStartBytes) * 1000L) / elapsed
                                if (elapsed > 2_000L) {
                                    windowStartMs = now
                                    windowStartBytes = downloaded
                                }
                                lastEmit = now
                                onProgress(downloaded, totalBytes, currentSpeed.coerceAtLeast(0L))
                            }
                        }
                    } else {
                        FileOutputStream(target, false).use { fos ->
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val read = input.read(buffer)
                                if (read < 0) break
                                fos.write(buffer, 0, read)
                                downloaded += read
                                val now = System.currentTimeMillis()
                                if (now - lastSpaceCheck > 3_000L) {
                                    lastSpaceCheck = now
                                    ensureRealFreeSpace(0L)
                                }
                                if (now - lastEmit > 180L) {
                                    val elapsed = (now - windowStartMs).coerceAtLeast(1L)
                                    currentSpeed = ((downloaded - windowStartBytes) * 1000L) / elapsed
                                    if (elapsed > 2_000L) {
                                        windowStartMs = now
                                        windowStartBytes = downloaded
                                    }
                                    lastEmit = now
                                    onProgress(downloaded, totalBytes, currentSpeed.coerceAtLeast(0L))
                                }
                            }
                        }
                    }
                } finally {
                    raf?.close()
                }
            }
            onProgress(downloaded, if (totalBytes > 0L) totalBytes else downloaded, currentSpeed.coerceAtLeast(0L))
        }
    }

    /**
     * Streams plugin ZIP extraction directly to disk with NO artificial file-size or file-count limits.
     * Strictly rejects path traversal (`../`) via canonical path boundary verification and checks real StatFs space.
     */
    private suspend fun extractPluginZipSafely(
        zipFile: File,
        destDir: File,
        plugin: PluginId,
    ): Pair<Int, Long> {
        val canonicalRoot = destDir.canonicalFile
        val allowedExt = setOf("md", "txt", "yaml", "yml", "json", "html", "css", "js", "mjs", "ts", "svg", "ttf", "woff2", "png", "webp")
        var totalWritten = 0L
        var fileCount = 0
        var lastSpaceCheck = System.currentTimeMillis()
        val buffer = ByteArray(64 * 1024)

        ZipInputStream(BufferedInputStream(FileInputStream(zipFile), 64 * 1024)).use { zis ->
            while (true) {
                currentCoroutineContext().ensureActive()
                val entry = zis.nextEntry ?: break
                try {
                    if (entry.isDirectory) continue
                    val rawName = entry.name.replace('\\', '/')
                    // Strip GitHub top-level wrapper folder (e.g. "hyperframes-main/")
                    val stripped = rawName.substringAfter('/', missingDelimiterValue = rawName)
                        .removePrefix("/")
                    if (stripped.isBlank() || stripped.split('/').any { it == ".." }) continue

                    val ext = stripped.substringAfterLast('.', "").lowercase()
                    val isUseful = ext in allowedExt &&
                        !stripped.contains("node_modules/") &&
                        !stripped.contains(".git/") &&
                        (
                            plugin == PluginId.HYPERFRAMES && (
                                stripped.contains("skill", ignoreCase = true) ||
                                    stripped.contains("template", ignoreCase = true) ||
                                    stripped.contains("block", ignoreCase = true) ||
                                    stripped.contains("gsap", ignoreCase = true) ||
                                    stripped.equals("README.md", ignoreCase = true) ||
                                    stripped.equals("package.json", ignoreCase = true) ||
                                    stripped.endsWith(".md", ignoreCase = true)
                                ) ||
                                plugin == PluginId.OPENMONTAGE && (
                                    ext in setOf("yaml", "yml", "md") ||
                                        stripped.contains("skill", ignoreCase = true) ||
                                        stripped.contains("pipeline", ignoreCase = true) ||
                                        stripped.contains("agent", ignoreCase = true)
                                    )
                            )
                    if (!isUseful) continue

                    val outFile = File(canonicalRoot, stripped).canonicalFile
                    if (!outFile.path.startsWith(canonicalRoot.path + File.separator)) {
                        throw SecurityException("Zip entry escapes target dir: $rawName")
                    }
                    outFile.parentFile?.mkdirs()

                    BufferedOutputStream(FileOutputStream(outFile), 64 * 1024).use { bos ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = zis.read(buffer)
                            if (read < 0) break
                            bos.write(buffer, 0, read)
                            totalWritten += read
                            val now = System.currentTimeMillis()
                            if (now - lastSpaceCheck > 2_000L) {
                                lastSpaceCheck = now
                                ensureRealFreeSpace(0L)
                            }
                        }
                    }
                    fileCount++
                } finally {
                    zis.closeEntry()
                }
            }
        }
        return fileCount to totalWritten
    }

    /**
     * Checks only actual device free storage (no hardcoded 40/100/500 MB caps).
     */
    private fun ensureRealFreeSpace(expectedAdditionalBytes: Long) {
        val avail = StatFs(context.filesDir.absolutePath).availableBytes
        val safetyReserve = 16L * 1024L * 1024L
        val needed = expectedAdditionalBytes.coerceAtLeast(0L) + safetyReserve
        if (avail < needed) {
            throw IOException(
                "Not enough free storage (need ${formatSize(needed)}, free ${formatSize(avail)})"
            )
        }
    }

    private fun formatDownloadNotif(name: String, downloaded: Long, total: Long, speed: Long): String {
        val speedPart = if (speed > 0L) " · ${formatSize(speed)}/s" else ""
        return if (total > 0L) {
            "$name: ${formatSize(downloaded)} / ${formatSize(total)}$speedPart"
        } else {
            "$name: ${formatSize(downloaded)}$speedPart"
        }
    }

    private fun formatSize(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "${bytes / 1024} KB"
        bytes < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        else -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
    }

    private fun updatePluginState(id: String, state: InstallState) {
        _pluginStates.update { it + (id to state) }
    }

    private fun updateModelState(key: String, state: InstallState) {
        _modelStates.update { it + (key to state) }
    }

    private fun loadRegistry(): List<InstalledPluginRecord> = synchronized(registryLock) {
        runCatching {
            if (!registryFile.exists()) emptyList()
            else json.decodeFromString<List<InstalledPluginRecord>>(registryFile.readText(Charsets.UTF_8))
        }.getOrDefault(emptyList())
    }

    private fun saveRegistryRecord(record: InstalledPluginRecord) = synchronized(registryLock) {
        val list = loadRegistry().filterNot { it.id == record.id } + record
        registryFile.writeText(json.encodeToString(list), Charsets.UTF_8)
    }

    private fun removeRegistryRecord(id: String) = synchronized(registryLock) {
        val list = loadRegistry().filterNot { it.id == id }
        registryFile.writeText(json.encodeToString(list), Charsets.UTF_8)
    }
}
