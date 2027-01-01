package com.bekode.app.data.storage

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.IOException

/**
 * Scoped storage manager that confines every project file strictly inside
 * `<filesDir>/projects/<projectId>/`. Prevents path traversal outside project root.
 */
class StorageManager(private val context: Context) {

    val projectsRoot: File = File(context.filesDir, "projects").apply { mkdirs() }
    val userSkillsRoot: File = File(context.filesDir, "skills/user").apply { mkdirs() }
    val tinyAsrRoot: File = File(context.filesDir, "models/tinyasr").apply { mkdirs() }
    val exportsCacheDir: File = File(context.cacheDir, "exports").apply { mkdirs() }
    val framesCacheDir: File = File(context.cacheDir, "frames").apply { mkdirs() }

    fun projectDir(projectId: String): File =
        File(projectsRoot, sanitizeSegment(projectId)).apply {
            mkdirs()
            File(this, "assets").mkdirs()
            File(this, "compositions").mkdirs()
            File(this, "transcripts").mkdirs()
            File(this, "exports").mkdirs()
        }

    fun resolveSafe(projectId: String, relativePath: String): File {
        val root = projectDir(projectId).canonicalFile
        val normalized = relativePath
            .replace('\\', '/')
            .trim()
            .removePrefix("/")
            .removePrefix("./")
        require(normalized.isNotEmpty() && normalized.split('/').none { it == ".." }) {
            "Path escapes project folder: $relativePath"
        }
        val target = File(root, normalized).canonicalFile
        if (!target.path.startsWith(root.path + File.separator) && target.path != root.path) {
            throw SecurityException("Access denied outside project folder: $relativePath")
        }
        return target
    }

    fun ensureStarterComposition(projectId: String): File {
        val comp = resolveSafe(projectId, "compositions/index.html")
        if (!comp.exists()) {
            comp.parentFile?.mkdirs()
            val blankHtml = """
                <!doctype html>
                <html lang="en">
                <head>
                  <meta charset="utf-8" />
                  <meta name="viewport" content="width=device-width,initial-scale=1" />
                  <style>
                    html, body {
                      margin: 0;
                      padding: 0;
                      width: 100%;
                      height: 100%;
                      overflow: hidden;
                      background: transparent;
                    }
                    #root {
                      position: relative;
                      width: 100%;
                      height: 100%;
                    }
                  </style>
                </head>
                <body>
                  <div id="root" data-composition-id="main" data-start="0" data-duration="0"></div>
                  <script>
                    window.__timelines = window.__timelines || {};
                    window.__timelines.main = { seek: function () {} };
                  </script>
                </body>
                </html>
            """.trimIndent()
            comp.writeText(blankHtml, Charsets.UTF_8)
        }
        return comp
    }

    fun readProjectText(projectId: String, relativePath: String): String {
        val file = resolveSafe(projectId, relativePath)
        if (!file.exists()) throw IOException("File not found: $relativePath")
        return file.readText(Charsets.UTF_8)
    }

    fun writeProjectText(projectId: String, relativePath: String, content: String): File {
        val file = resolveSafe(projectId, relativePath)
        file.parentFile?.mkdirs()
        file.writeText(content, Charsets.UTF_8)
        return file
    }

    fun listProjectFiles(projectId: String, subDir: String = ""): List<File> {
        val base = if (subDir.isBlank()) projectDir(projectId) else resolveSafe(projectId, subDir)
        if (!base.exists()) return emptyList()
        return base.walkTopDown().filter { it.isFile }.toList()
    }

    fun importUriToProject(projectId: String, uri: Uri, subDir: String = "assets"): File {
        val displayName = queryDisplayName(uri) ?: "media_${System.currentTimeMillis()}"
        val safeName = sanitizeFilename(displayName)
        val dest = resolveSafe(projectId, "$subDir/$safeName")
        dest.parentFile?.mkdirs()
        context.contentResolver.openInputStream(uri)?.use { input ->
            dest.outputStream().use { output ->
                input.copyTo(output, bufferSize = 64 * 1024)
            }
        } ?: throw IOException("Unable to read selected URI")
        return dest
    }

    fun copyProjectFileToCache(projectId: String, relPath: String): File {
        val src = resolveSafe(projectId, relPath)
        if (!src.exists()) throw IOException("File not found: $relPath")
        val out = File(exportsCacheDir, src.name)
        src.copyTo(out, overwrite = true)
        return out
    }

    fun deleteProjectFolder(projectId: String) {
        val dir = File(projectsRoot, sanitizeSegment(projectId))
        if (dir.exists()) dir.deleteRecursively()
    }

    fun cacheSizeBytes(): Long =
        dirSize(exportsCacheDir) + dirSize(framesCacheDir) + dirSize(context.codeCacheDir)

    fun clearTransientCache() {
        exportsCacheDir.listFiles()?.forEach { it.deleteRecursively() }
        framesCacheDir.listFiles()?.forEach { it.deleteRecursively() }
    }

    fun formatBytes(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "${bytes / 1024} KB"
        bytes < 1024L * 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        else -> String.format(java.util.Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
    }

    fun sanitizeFilename(name: String): String {
        val cleaned = name.replace(Regex("[^a-zA-Z0-9._-]"), "_").trim('_')
        return cleaned.ifBlank { "asset_${System.currentTimeMillis()}" }.take(80)
    }

    private fun sanitizeSegment(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "default" }

    private fun dirSize(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()
}
