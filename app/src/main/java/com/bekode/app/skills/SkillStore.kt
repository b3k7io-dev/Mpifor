package com.bekode.app.skills

import android.content.Context
import android.net.Uri
import com.bekode.app.plugins.PluginId
import com.bekode.app.plugins.PluginManager
import java.io.File

enum class SkillSource { BUNDLED, PLUGIN, USER }

data class LoadedSkill(
    val name: String,
    val description: String,
    val category: String,
    val body: String,
    val source: SkillSource,
    val filePath: String? = null,
)

class SkillStore(
    private val context: Context,
    private val pluginManager: PluginManager,
) {
    private val userSkillsDir: File = File(context.filesDir, "skills/user").apply { mkdirs() }

    private val bundledNames = listOf("stickman", "captions", "style")

    fun loadAllSkills(): List<LoadedSkill> {
        val list = mutableListOf<LoadedSkill>()
        bundledNames.forEach { name ->
            runCatching {
                val raw = context.assets.open("skills/$name/SKILL.md").bufferedReader().use { it.readText() }
                parseSkillMarkdown(raw, fallbackName = name, source = SkillSource.BUNDLED)
            }.onSuccess { list.add(it) }
        }
        PluginId.entries.forEach { plugin ->
            if (pluginManager.isPluginInstalled(plugin)) {
                val docs = pluginManager.readInstalledPluginSummaries(plugin)
                val combined = docs.joinToString("\n\n") { (rel, text) -> "### $rel\n$text" }
                if (combined.isNotBlank()) {
                    list.add(
                        LoadedSkill(
                            name = plugin.id,
                            description = plugin.repoLabel,
                            category = "plugin",
                            body = combined.take(5000),
                            source = SkillSource.PLUGIN,
                            filePath = pluginManager.pluginDir(plugin).absolutePath,
                        )
                    )
                }
            }
        }
        userSkillsDir.listFiles()?.filter { it.isDirectory }?.sortedBy { it.name }?.forEach { dir ->
            val file = File(dir, "SKILL.md")
            if (file.exists()) {
                runCatching {
                    parseSkillMarkdown(file.readText(), fallbackName = dir.name, source = SkillSource.USER, path = file.absolutePath)
                }.onSuccess { list.add(it) }
            }
        }
        return list
    }

    fun getSkillsByTag(tags: Set<String>): List<LoadedSkill> =
        loadAllSkills().filter { it.name in tags || (tags.contains("style") && it.source == SkillSource.USER) }

    fun saveUserSkill(slug: String, markdownContent: String): File {
        val safeSlug = slug.lowercase().replace(Regex("[^a-z0-9-]"), "-").trim('-').ifBlank { "custom-style" }
        val dir = File(userSkillsDir, safeSlug).apply { mkdirs() }
        val file = File(dir, "SKILL.md")
        file.writeText(markdownContent, Charsets.UTF_8)
        return file
    }

    fun importSkillUri(uri: Uri): Result<LoadedSkill> = runCatching {
        val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            ?: error("Unable to read SKILL.md")
        val parsed = parseSkillMarkdown(raw, fallbackName = "imported-${System.currentTimeMillis() % 1000}", source = SkillSource.USER)
        val saved = saveUserSkill(parsed.name, raw)
        parsed.copy(filePath = saved.absolutePath)
    }

    fun parseSkillMarkdown(
        raw: String,
        fallbackName: String,
        source: SkillSource,
        path: String? = null,
    ): LoadedSkill {
        var name = fallbackName
        var desc = ""
        var category = "video"
        var body = raw.trim()

        if (raw.startsWith("---")) {
            val end = raw.indexOf("---", startIndex = 3)
            if (end > 3) {
                val front = raw.substring(3, end).trim()
                body = raw.substring(end + 3).trim()
                front.lines().forEach { line ->
                    val idx = line.indexOf(':')
                    if (idx > 0) {
                        val k = line.substring(0, idx).trim().lowercase()
                        val v = line.substring(idx + 1).trim().trim('"')
                        when (k) {
                            "name" -> if (v.isNotBlank()) name = v
                            "description" -> desc = v
                            "category" -> category = v
                        }
                    }
                }
            }
        }
        return LoadedSkill(name = name, description = desc, category = category, body = body, source = source, filePath = path)
    }
}
