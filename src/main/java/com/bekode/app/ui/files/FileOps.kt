package com.bekode.app.ui.files

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import com.bekode.app.tools.ToolFailure
import com.bekode.app.workspace.FsNode
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.currentCoroutineContext

/**
 * File-manager operations layered on [FsNode] primitives so they behave the
 * same on real directories and SAF trees. Copy conflicts never overwrite,
 * they auto-suffix "(2)"-style; moves are copy+delete across roots.
 */
object FileOps {

    /** Path segments never copied in/out regardless of source. */
    private fun skip(name: String): Boolean = name == ".git" || name == "node_modules"

    /**
     * Copies [src] into [destDir] as [name]. Returns the created node.
     * Directories are cloned recursively; [preserveAll] keeps ignored project folders too.
     */
    suspend fun copy(src: FsNode, destDir: FsNode, name: String, preserveAll: Boolean = false): FsNode =
        withContext(Dispatchers.IO) {
            if (!destDir.isDirectory) throw ToolFailure("Target is not a folder")
            checkDestination(src, destDir)
            val targetName = uniqueChildName(destDir, name)
            val target = if (src.isDirectory) destDir.createDir(targetName) else destDir.createFile(targetName)
            transferInto(src, target, preserveAll = preserveAll)
            target
        }

    /**
     * Moves [src] into [destDir]. Same-parent rename short-circuits;
     * otherwise a full copy runs and the source is removed on success.
     */
    suspend fun move(src: FsNode, destDir: FsNode, name: String): FsNode =
        withContext(Dispatchers.IO) {
            require(destDir.isDirectory) { "Target is not a folder" }
            checkDestination(src, destDir)
            val srcParent = src.relPath.substringBeforeLast('/', missingDelimiterValue = "")
            val dstParent = destDir.relPath.trim('.').trim('/')
            if (srcParent == dstParent) {
                // Plain rename within the same directory, no copy involved,
                // and ignore-lists must never apply to a user-requested move.
                val finalName =
                    if (name != src.name && destDir.list().any { it.name == name }) {
                        uniqueChildName(destDir, name)
                    } else {
                        name
                    }
                if (!src.renameTo(finalName)) throw ToolFailure("Rename failed for ${src.name}")
                return@withContext src.resolveSiblingIn(destDir, finalName)
            }
            val moved = copy(src, destDir, name, preserveAll = true)
            if (!src.delete()) {
                // Partially moved directories can't be rolled back safely, report.
                throw ToolFailure("Copied to destination but could not delete the original")
            }
            moved
        }

    /**
     * Safely renames [node] inside [parentDir] using [FileNameRules].
     * Case-only renames (e.g. readme.md -> README.md) go through a temporary
     * sibling name so case-insensitive filesystems do not fail or lose data.
     */
    suspend fun rename(node: FsNode, parentDir: FsNode, rawNewName: String): FsNode =
        withContext(Dispatchers.IO) {
            val siblings = parentDir.list().mapTo(HashSet()) { it.name }
            val validation = FileNameRules.validate(
                raw = rawNewName,
                takenNames = siblings,
                currentName = node.name,
                isDirectory = node.isDirectory,
            )
            if (!validation.isValid) {
                throw ToolFailure(validation.errorMessage ?: "Недопустимое имя: $rawNewName")
            }
            val newName = validation.trimmed
            if (newName == node.name) return@withContext node

            val isCaseOnly = newName.equals(node.name, ignoreCase = true)
            if (isCaseOnly) {
                val tempName = uniqueWithin(".bekode-rename-${System.nanoTime()}") { it !in siblings }
                if (!node.renameTo(tempName)) {
                    throw ToolFailure("Не удалось переименовать «${node.name}»")
                }
                val tempNode = node.resolveSiblingIn(parentDir, tempName)
                if (!tempNode.renameTo(newName)) {
                    // Best-effort rollback so the item is never left under a temp name.
                    runCatching { tempNode.renameTo(node.name) }
                    throw ToolFailure("Не удалось изменить регистр имени на «$newName»")
                }
                return@withContext tempNode.resolveSiblingIn(parentDir, newName)
            }

            if (!node.renameTo(newName)) {
                throw ToolFailure("Не удалось переименовать «${node.name}» в «$newName»")
            }
            node.resolveSiblingIn(parentDir, newName)
        }

    /** Duplicates [src] inside [parentDir] using [copy] and [uniqueChildName]. */
    suspend fun duplicate(src: FsNode, parentDir: FsNode): FsNode =
        copy(src, parentDir, src.name, preserveAll = true)

    /** Collects file/folder metadata including recursive folder size and SHA-256 for files. */
    suspend fun propertiesOf(node: FsNode): FileProperties = withContext(Dispatchers.IO) {
        val ctx = currentCoroutineContext()
        val real = realFileOrNull(node)
        if (node.isDirectory) {
            var totalSize = 0L
            var files = 0
            var dirs = 0
            fun walk(dir: FsNode, depth: Int) {
                if (depth > 100) return
                for (child in dir.list()) {
                    ctx.ensureActive()
                    val childFile = realFileOrNull(child)
                    if (childFile != null && java.nio.file.Files.isSymbolicLink(childFile.toPath())) continue
                    if (child.isDirectory) {
                        dirs++
                        walk(child, depth + 1)
                    } else {
                        files++
                        totalSize += child.length.coerceAtLeast(0L)
                    }
                }
            }
            walk(node, 0)
            FileProperties(
                name = node.name,
                relPath = node.relPath,
                absolutePath = real?.absolutePath,
                isDirectory = true,
                sizeBytes = totalSize,
                fileCount = files,
                dirCount = dirs,
                lastModified = node.lastModified,
                mimeType = null,
                sha256 = null,
            )
        } else {
            val size = node.length.coerceAtLeast(0L)
            val hash = if (size <= MAX_HASH_BYTES) {
                runCatching {
                    val digest = java.security.MessageDigest.getInstance("SHA-256")
                    val buf = ByteArray(16 * 1024)
                    val stream = node.openInputStream() ?: return@runCatching null
                    stream.buffered().use { input ->
                        while (true) {
                            ctx.ensureActive()
                            val read = input.read(buf)
                            if (read < 0) break
                            digest.update(buf, 0, read)
                        }
                    }
                    digest.digest().joinToString("") { "%02x".format(it) }
                }.getOrNull()
            } else {
                null
            }
            FileProperties(
                name = node.name,
                relPath = node.relPath,
                absolutePath = real?.absolutePath,
                isDirectory = false,
                sizeBytes = size,
                fileCount = 1,
                dirCount = 0,
                lastModified = node.lastModified,
                mimeType = mimeTypeFor(node.name),
                sha256 = hash,
            )
        }
    }

    private const val MAX_HASH_BYTES = 200L * 1024L * 1024L

    fun mimeTypeFor(name: String): String = mimeForName(name)

    private fun checkDestination(src: FsNode, dest: FsNode) {
        val source = com.bekode.app.workspace.normalizeRelPath(src.relPath)
        val target = com.bekode.app.workspace.normalizeRelPath(dest.relPath)
        require(!src.isDirectory || (source != "." && source != "/" && target != source && !target.startsWith("$source/"))) {
            "A folder cannot be copied or moved into itself."
        }
    }

    /** Continues independent items after a failure, preserving the failed selection for retry. */
    internal suspend fun batch(nodes: List<FsNode>, operation: suspend (FsNode) -> Unit): FileBatchResult =
        withContext(Dispatchers.IO) {
            val completed = mutableSetOf<String>()
            val failures = linkedMapOf<String, String>()
            for (node in nodes) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                try {
                    operation(node)
                    completed += node.relPath
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    failures[node.relPath] = error.message ?: "Operation failed"
                }
            }
            FileBatchResult(completed, failures)
        }

    /**
     * Copies documents picked in another app into [destDir]. Picked names never overwrite
     * existing ones, and a picked folder ([tree]) is copied with all its contents.
     */
    internal suspend fun importDocuments(context: Context, uris: List<Uri>, destDir: FsNode, tree: Boolean = false): FileBatchResult =
        withContext(Dispatchers.IO) {
            require(destDir.isDirectory) { "Target is not a folder" }
            val taken = destDir.list().mapTo(HashSet()) { it.name }
            val completed = mutableSetOf<String>()
            val failures = linkedMapOf<String, String>()
            for (uri in uris) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                val doc = if (tree) DocumentFile.fromTreeUri(context, uri) else DocumentFile.fromSingleUri(context, uri)
                val name = importName(doc?.name ?: uri.lastPathSegment?.substringAfterLast('/'))
                try {
                    val targetName = uniqueWithin(name) { it !in taken }
                    taken += targetName
                    importDocument(context, requireNotNull(doc) { "Could not open $name" }, destDir, targetName)
                    completed += targetName
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    failures[name] = error.message ?: "Import failed"
                }
            }
            FileBatchResult(completed, failures)
        }

    private fun importDocument(context: Context, doc: DocumentFile, destDir: FsNode, name: String) {
        if (doc.isDirectory) {
            val dir = destDir.createDir(name)
            // Children of one source folder already have distinct names.
            for (child in doc.listFiles()) importDocument(context, child, dir, importName(child.name))
        } else {
            val target = destDir.createFile(name)
            context.contentResolver.openInputStream(doc.uri)?.use { target.writeFrom(it) }
                ?: throw ToolFailure("Could not read $name")
        }
    }

    private fun importName(raw: String?): String =
        raw.orEmpty().replace('/', '_').replace('\u0000', '_').trim().takeIf { it.isNotEmpty() && it != "." && it != ".." } ?: "file"

    /** Files share as separate attachments; selections containing folders share as one ZIP. */
    suspend fun shareMany(context: Context, nodes: List<FsNode>) {
        require(nodes.isNotEmpty()) { "Select files to share." }
        val archive = nodes.any { it.isDirectory }
        val uris = if (archive) {
            listOf(withContext(Dispatchers.IO) {
                val dir = File(context.cacheDir, "shared").apply { mkdirs() }
                val zip = File.createTempFile("shared-files-", ".zip", dir)
                try {
                    zip.outputStream().use { writeShareZip(nodes, it) }
                    FileProvider.getUriForFile(context, "${context.packageName}.update", zip)
                } catch (error: Exception) {
                    zip.delete()
                    throw error
                }
            })
        } else nodes.map { stageForShare(context, it) }
        val send = Intent(if (uris.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE).apply {
            type = if (archive) "application/zip" else {
                nodes.map { mimeForName(it.name) }.distinct().singleOrNull() ?: "*/*"
            }
            if (uris.size == 1) putExtra(Intent.EXTRA_STREAM, uris.first())
            else putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
            clipData = android.content.ClipData.newRawUri("Shared files", uris.first()).apply {
                uris.drop(1).forEach { addItem(android.content.ClipData.Item(it)) }
            }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, "Share ${nodes.size} items").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }

    const val MAX_ZIP_ENTRIES = 10_000
    const val MAX_ZIP_UNCOMPRESSED_BYTES = 512L * 1024L * 1024L
    const val MAX_ZIP_COMPRESSION_RATIO = 100L
    private const val ZIP_RATIO_CHECK_THRESHOLD = 1L * 1024L * 1024L

    fun isZipArchiveName(name: String): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase()
        return name.contains('.') && (ext == "zip" || ext == "jar")
    }

    fun defaultArchiveName(nodes: List<FsNode>): String {
        val raw = when (nodes.size) {
            1 -> nodes.first().name.trim().ifEmpty { "archive" }
            else -> "archive"
        }
        return if (raw.endsWith(".zip", ignoreCase = true)) raw else "$raw.zip"
    }

    fun defaultExtractFolderName(archiveName: String): String {
        val trimmed = archiveName.trim()
        val base = when {
            trimmed.endsWith(".zip", ignoreCase = true) -> trimmed.dropLast(4)
            trimmed.endsWith(".jar", ignoreCase = true) -> trimmed.dropLast(4)
            else -> trimmed
        }.trim()
        return base.takeIf { it.isNotEmpty() && it != "." && it != ".." } ?: "extracted"
    }

    /**
     * Normalizes and validates a ZIP entry path, blocking Zip Slip traversal,
     * absolute paths, drive prefixes, and NUL bytes. Returns empty string for
     * harmless root directory markers.
     */
    internal fun validateZipEntryPath(entryName: String): String {
        if (entryName.contains('\u0000')) {
            throw ToolFailure("Небезопасная запись в архиве (NUL): $entryName")
        }
        val unified = entryName.replace('\\', '/')
        if (unified.startsWith("/") || Regex("^[A-Za-z]:").containsMatchIn(unified)) {
            throw ToolFailure("Небезопасный абсолютный путь в архиве: $entryName")
        }
        val rawSegments = unified.split('/')
        val clean = mutableListOf<String>()
        for (segment in rawSegments) {
            if (segment.isEmpty()) continue
            if (segment == "." || segment == "..") {
                throw ToolFailure("Заблокирован небезопасный путь в архиве (Zip Slip): $entryName")
            }
            clean += segment
        }
        return clean.joinToString("/")
    }

    internal fun checkZipBomb(
        entryCount: Int,
        totalBytes: Long,
        entryCompressed: Long,
        entryUncompressed: Long,
    ) {
        if (entryCount > MAX_ZIP_ENTRIES) {
            throw ToolFailure("Архив содержит слишком много записей (лимит $MAX_ZIP_ENTRIES).")
        }
        if (totalBytes > MAX_ZIP_UNCOMPRESSED_BYTES) {
            throw ToolFailure("Превышен лимит распакованного размера (${MAX_ZIP_UNCOMPRESSED_BYTES / (1024 * 1024)} МБ).")
        }
        if (entryCompressed > 0L && entryUncompressed > ZIP_RATIO_CHECK_THRESHOLD &&
            entryUncompressed / entryCompressed > MAX_ZIP_COMPRESSION_RATIO
        ) {
            throw ToolFailure("Обнаружен подозрительный коэффициент сжатия (возможная zip-бомба).")
        }
    }

    internal fun writeShareZip(nodes: List<FsNode>, output: OutputStream) {
        writeZipEntries(
            nodes = nodes,
            output = output,
            excludeHeavyFolders = false,
            excludeRelPath = null,
            onProgress = null,
        )
    }

    private fun writeZipEntries(
        nodes: List<FsNode>,
        output: OutputStream,
        excludeHeavyFolders: Boolean,
        excludeRelPath: String?,
        checkCancelled: (() -> Unit)? = null,
        onProgress: ((ZipProgress) -> Unit)?,
    ): Pair<Int, Long> {
        var fileCount = 0
        var totalBytes = 0L
        val normalizedExclude = excludeRelPath?.let { com.bekode.app.workspace.normalizeRelPath(it) }
        val buffer = ByteArray(16 * 1024)
        ZipOutputStream(output).use { zip ->
            fun append(node: FsNode, path: String, depth: Int) {
                checkCancelled?.invoke()
                require(depth < 100) { "Слишком глубокая вложенность папок для архивации." }
                val normalizedNode = com.bekode.app.workspace.normalizeRelPath(node.relPath)
                if (normalizedExclude != null && normalizedNode == normalizedExclude) return
                realFileOrNull(node)?.let {
                    require(!java.nio.file.Files.isSymbolicLink(it.toPath())) {
                        "Невозможно добавить символическую ссылку в архив: ${node.name}"
                    }
                }
                if (node.isDirectory) {
                    if (excludeHeavyFolders && depth > 0 && skip(node.name)) return
                    zip.putNextEntry(ZipEntry("$path/"))
                    zip.closeEntry()
                    node.list().forEach { child ->
                        if (excludeHeavyFolders && skip(child.name)) return@forEach
                        append(child, "$path/${child.name}", depth + 1)
                    }
                } else {
                    zip.putNextEntry(ZipEntry(path))
                    val stream = node.openInputStream()
                        ?: throw ToolFailure("Не удалось прочитать ${node.name}")
                    stream.use { input ->
                        while (true) {
                            checkCancelled?.invoke()
                            val read = input.read(buffer)
                            if (read < 0) break
                            zip.write(buffer, 0, read)
                            totalBytes += read
                        }
                    }
                    zip.closeEntry()
                    fileCount++
                    onProgress?.invoke(ZipProgress(fileCount, 0, node.name, totalBytes))
                }
            }
            nodes.forEach { node ->
                if (excludeHeavyFolders && skip(node.name)) return@forEach
                append(node, node.name, 0)
            }
        }
        return fileCount to totalBytes
    }

    /**
     * Compresses [nodes] into a ZIP file inside [destDir]. Writes to a temporary
     * file first so failed or cancelled runs never leave a partial archive.
     */
    suspend fun compressToZip(
        nodes: List<FsNode>,
        destDir: FsNode,
        archiveName: String,
        excludeHeavyFolders: Boolean = true,
        onProgress: ((ZipProgress) -> Unit)? = null,
    ): ZipCompressResult = withContext(Dispatchers.IO) {
        if (nodes.isEmpty()) throw ToolFailure("Выберите файлы или папки для сжатия.")
        if (!destDir.isDirectory) throw ToolFailure("Целевая директория недоступна.")
        val rawName = archiveName.trim().ifEmpty { defaultArchiveName(nodes) }
        val normalizedName = if (rawName.endsWith(".zip", ignoreCase = true)) rawName else "$rawName.zip"
        if (normalizedName.contains('/') || normalizedName.contains('\\') || normalizedName.contains('\u0000') ||
            normalizedName == "." || normalizedName == ".."
        ) {
            throw ToolFailure("Недопустимое имя архива: $normalizedName")
        }
        val targetName = uniqueChildName(destDir, normalizedName)
        val ctx = currentCoroutineContext()
        val tempFile = File.createTempFile("bekode-zip-", ".zip")
        var createdTarget: FsNode? = null
        try {
            val destRel = com.bekode.app.workspace.normalizeRelPath(destDir.relPath)
            val plannedTargetRel = if (destRel == "." || destRel == "/") targetName else "$destRel/$targetName"
            val (count, bytes) = tempFile.outputStream().buffered().use { out ->
                writeZipEntries(
                    nodes = nodes,
                    output = out,
                    excludeHeavyFolders = excludeHeavyFolders,
                    excludeRelPath = plannedTargetRel,
                    checkCancelled = { ctx.ensureActive() },
                    onProgress = onProgress,
                )
            }
            ctx.ensureActive()
            val target = destDir.createFile(targetName)
            createdTarget = target
            tempFile.inputStream().buffered().use { input -> target.writeFrom(input) }
            ZipCompressResult(target, count, bytes)
        } catch (error: Exception) {
            createdTarget?.let { runCatching { it.delete() } }
            throw error
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    /** Lists entries inside a ZIP/JAR archive without extracting files. */
    suspend fun listZipEntries(archive: FsNode): List<ZipEntryInfo> = withContext(Dispatchers.IO) {
        if (!archive.isFile) throw ToolFailure("Архив не является файлом.")
        val ctx = currentCoroutineContext()
        val result = mutableListOf<ZipEntryInfo>()
        val input = archive.openInputStream()
            ?: throw ToolFailure("Не удалось открыть ${archive.name}")
        input.buffered().use { buffered ->
            ZipInputStream(buffered).use { zis ->
                while (true) {
                    ctx.ensureActive()
                    val entry = zis.nextEntry ?: break
                    val safeName = validateZipEntryPath(entry.name)
                    if (safeName.isNotEmpty()) {
                        result += ZipEntryInfo(
                            name = safeName,
                            isDirectory = entry.isDirectory,
                            size = entry.size,
                            compressedSize = entry.compressedSize,
                        )
                        if (result.size > MAX_ZIP_ENTRIES) {
                            throw ToolFailure("Архив содержит слишком много записей (лимит $MAX_ZIP_ENTRIES).")
                        }
                    }
                    zis.closeEntry()
                }
            }
        }
        result
    }

    /**
     * Safely extracts a ZIP/JAR archive into [destDir] (or a unique subfolder inside it),
     * enforcing Zip Slip path checks and real-byte zip-bomb limits.
     */
    suspend fun extractZip(
        archive: FsNode,
        destDir: FsNode,
        intoSubfolder: Boolean = true,
        onProgress: ((ZipProgress) -> Unit)? = null,
    ): ZipExtractResult = withContext(Dispatchers.IO) {
        if (!archive.isFile) throw ToolFailure("Архив не является файлом.")
        if (!destDir.isDirectory) throw ToolFailure("Целевая папка недоступна.")
        val ctx = currentCoroutineContext()
        val rootDir = if (intoSubfolder) {
            val folderName = uniqueChildName(destDir, defaultExtractFolderName(archive.name))
            destDir.createDir(folderName)
        } else {
            destDir
        }
        val rootCanonical = realFileOrNull(rootDir)?.canonicalFile?.toPath()
        val dirCache = hashMapOf("" to rootDir)

        fun ensureDirectory(relDir: String): FsNode {
            if (relDir.isEmpty()) return rootDir
            dirCache[relDir]?.let { return it }
            val parts = relDir.split('/')
            var current = rootDir
            var acc = ""
            for (part in parts) {
                acc = if (acc.isEmpty()) part else "$acc/$part"
                val cached = dirCache[acc]
                if (cached != null) {
                    current = cached
                } else {
                    val existing = current.list().firstOrNull { it.name == part }
                    val next = when {
                        existing == null -> current.createDir(part)
                        existing.isDirectory -> existing
                        else -> current.createDir(uniqueChildName(current, part))
                    }
                    dirCache[acc] = next
                    current = next
                }
            }
            return current
        }

        val input = archive.openInputStream()
            ?: throw ToolFailure("Не удалось открыть ${archive.name}")
        var entryCount = 0
        var fileCount = 0
        var dirCount = 0
        var totalBytes = 0L
        val buffer = ByteArray(16 * 1024)
        try {
            input.buffered().use { buffered ->
                ZipInputStream(buffered).use { zis ->
                    while (true) {
                        ctx.ensureActive()
                        val entry = zis.nextEntry ?: break
                        val safePath = validateZipEntryPath(entry.name)
                        if (safePath.isEmpty()) {
                            zis.closeEntry()
                            continue
                        }
                        entryCount++
                        checkZipBomb(entryCount, totalBytes, entry.compressedSize, entry.size.coerceAtLeast(0L))
                        if (rootCanonical != null) {
                            val candidate = rootCanonical.resolve(safePath).normalize()
                            if (!candidate.startsWith(rootCanonical)) {
                                throw ToolFailure("Заблокирован небезопасный путь в архиве (Zip Slip): ${entry.name}")
                            }
                        }
                        if (entry.isDirectory) {
                            ensureDirectory(safePath)
                            dirCount++
                        } else {
                            val parentPath = safePath.substringBeforeLast('/', "")
                            val fileName = safePath.substringAfterLast('/')
                            val parentNode = ensureDirectory(parentPath)
                            val targetName = if (intoSubfolder && parentNode.list().none { it.name == fileName }) {
                                fileName
                            } else {
                                uniqueChildName(parentNode, fileName)
                            }
                            val targetFile = parentNode.createFile(targetName)
                            val tempOut = File.createTempFile("bekode-extract-", ".tmp")
                            var entryBytes = 0L
                            try {
                                tempOut.outputStream().buffered().use { out ->
                                    while (true) {
                                        ctx.ensureActive()
                                        val read = zis.read(buffer)
                                        if (read < 0) break
                                        entryBytes += read
                                        totalBytes += read
                                        checkZipBomb(entryCount, totalBytes, entry.compressedSize, entryBytes)
                                        out.write(buffer, 0, read)
                                    }
                                }
                                tempOut.inputStream().buffered().use { src -> targetFile.writeFrom(src) }
                                fileCount++
                                onProgress?.invoke(ZipProgress(entryCount, 0, safePath, totalBytes))
                            } catch (error: Exception) {
                                runCatching { targetFile.delete() }
                                throw error
                            } finally {
                                runCatching { tempOut.delete() }
                            }
                        }
                        zis.closeEntry()
                    }
                }
            }
        } catch (error: Exception) {
            if (intoSubfolder) {
                runCatching { rootDir.delete() }
            }
            throw error
        }
        ZipExtractResult(rootDir, fileCount, dirCount, totalBytes)
    }

    /** Reads [node]'s bytes and stages them under cache/shared for sharing. */
    suspend fun stageForShare(context: Context, node: FsNode): Uri = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        // Prune stale stages from earlier shares (older than a day).
        val cutoff = System.currentTimeMillis() - 86_400_000
        dir.listFiles()?.forEach { if (it.lastModified() < cutoff) it.delete() }
        val staged = File(dir, uniqueCacheName(dir, node.name))
        runCatching {
            node.openInputStream()?.use { input ->
                staged.outputStream().use { output -> input.copyTo(output) }
            } ?: throw ToolFailure("Could not read ${node.name}")
        }.onFailure {
            staged.delete()
            throw ToolFailure("Could not read ${node.name}: ${it.message}")
        }
        FileProvider.getUriForFile(context, "${context.packageName}.update", staged)
    }

    /** Plain filesystem path behind a node when it is not SAF-backed. */
    fun realFileOrNull(node: FsNode): File? = (node as? com.bekode.app.workspace.FileFsNode)?.file

    /** Stages [node] into the share cache and fires a system share sheet. */
    suspend fun share(context: Context, node: FsNode) {
        val uri = stageForShare(context, node)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mimeForName(node.name)
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TITLE, node.name)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(send, "Share ${node.name}"))
    }

    /** Stages [node] and lets another app open/view it. */
    suspend fun openWith(context: Context, node: FsNode) {
        val uri = stageForShare(context, node)
        val view = Intent(Intent.ACTION_VIEW).apply {
            setDataAndTypeAndNormalize(uri, mimeForName(node.name))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(view) }.onFailure {
            throw ToolFailure("No app can open ${node.name}")
        }
    }

    private fun mimeForName(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "kt", "java", "py", "js", "ts", "jsx", "tsx", "c", "cpp", "h", "hpp", "gradle",
        "kts", "toml", "yaml", "yml", "json", "xml", "sh", "bash", "md", "txt", "log", "ini",
        -> "text/plain"
        "html", "htm" -> "text/html"
        "css" -> "text/css"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        "svg" -> "image/svg+xml"
        "mp3" -> "audio/mpeg"
        "wav" -> "audio/wav"
        "ogg" -> "audio/ogg"
        "mp4" -> "video/mp4"
        "pdf" -> "application/pdf"
        "zip" -> "application/zip"
        else -> "application/octet-stream"
    }

    // -- internals ----------------------------------------------------------

    private fun transferInto(src: FsNode, target: FsNode, depth: Int = 0, preserveAll: Boolean = false) {
        if (src.isFile) {
            val bytes = src.openInputStream()?.use { it.readBytes() }
                ?: throw ToolFailure("Could not read ${src.name}")
            target.writeBytes(bytes)
        } else {
            for (child in src.list()) {
                // Ignore-lists apply below the operation's own root so an
                // explicit .git/node_modules selection still moves whole.
                if (!preserveAll && depth > 0 && skip(child.name)) continue
                val childTarget = if (child.isDirectory) {
                    target.createDir(child.name)
                } else {
                    target.createFile(child.name)
                }
                transferInto(child, childTarget, depth + 1, preserveAll)
            }
        }
    }

    /** Appends " (n)" before the extension until free in [dir]. */
    fun uniqueChildName(dir: FsNode, requested: String): String {
        val taken = dir.list().mapTo(HashSet()) { it.name }
        return uniqueWithin(requested) { candidate -> candidate !in taken }
    }

    private fun uniqueCacheName(dir: File, requested: String): String =
        uniqueWithin(requested) { c -> !File(dir, c).exists() }

    private inline fun uniqueWithin(requested: String, isFree: (String) -> Boolean): String {
        if (isFree(requested)) return requested
        val base = requested.substringBeforeLast('.', missingDelimiterValue = requested)
        val ext = requested.substringAfterLast('.', "")
            .takeIf { requested.contains('.') }?.let { ".$it" } ?: ""
        var n = 2
        while (true) {
            val candidate = "$base ($n)$ext"
            if (isFree(candidate)) return candidate
            n++
        }
    }

    /**
     * After an in-place rename we need the renamed node; resolve through the
     * parent listing rather than guessing backend behavior.
     */
    private fun FsNode.resolveSiblingIn(parentDir: FsNode, newName: String): FsNode =
        parentDir.list().firstOrNull { it.name == newName } ?: this
}

internal data class FileBatchResult(val completed: Set<String>, val failures: Map<String, String>)

data class ZipEntryInfo(
    val name: String,
    val isDirectory: Boolean,
    val size: Long,
    val compressedSize: Long,
)

data class ZipProgress(
    val current: Int,
    val total: Int,
    val currentName: String,
    val bytes: Long,
)

data class ZipCompressResult(
    val archive: FsNode,
    val fileCount: Int,
    val totalBytes: Long,
)

data class ZipExtractResult(
    val targetDir: FsNode,
    val extractedFiles: Int,
    val extractedDirs: Int,
    val totalBytes: Long,
)

data class FileProperties(
    val name: String,
    val relPath: String,
    val absolutePath: String?,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val fileCount: Int,
    val dirCount: Int,
    val lastModified: Long,
    val mimeType: String?,
    val sha256: String?,
)
