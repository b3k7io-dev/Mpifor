package com.bekode.app.engine

import com.bekode.app.core.CompositionLintIssue
import com.bekode.app.data.storage.StorageManager
import java.io.File

/**
 * Validates the HyperFrames HTML/CSS/SVG/GSAP contract before preview or MP4 export.
 */
object HyperFramesLinter {
    private val COMPOSITION_ID_REGEX = Regex("""data-composition-id\s*=\s*["']([^"']+)["']""")
    private val DURATION_REGEX = Regex("""data-duration\s*=\s*["']([0-9]+(?:\.[0-9]+)?)["']""")
    private val TIMELINES_REGEX = Regex("""window\.__timelines\s*\[\s*["']?([^"'\]]+)["']?\s*]\s*=""")
    private val FORBIDDEN_PLAY_REGEX = Regex("""\.\s*play\s*\(\s*\)""")
    private val FORBIDDEN_INTERVAL_REGEX = Regex("""\bsetInterval\s*\(""")
    private val FORBIDDEN_RAF_REGEX = Regex("""\brequestAnimationFrame\s*\(""")
    private val LOCAL_SRC_REGEX = Regex("""(?:src|href)\s*=\s*["']([^"']+)["']""")

    fun lint(
        html: String,
        storage: StorageManager? = null,
        projectId: String? = null,
    ): List<CompositionLintIssue> {
        val issues = mutableListOf<CompositionLintIssue>()

        val compIdMatch = COMPOSITION_ID_REGEX.find(html)
        if (compIdMatch == null) {
            issues.add(
                CompositionLintIssue(
                    CompositionLintIssue.Severity.ERROR,
                    "MISSING_COMP_ID",
                    "Missing data-composition-id attribute on root composition element.",
                )
            )
        }

        val durationMatch = DURATION_REGEX.find(html)
        val duration = durationMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull()
        if (duration == null || duration <= 0.0) {
            issues.add(
                CompositionLintIssue(
                    CompositionLintIssue.Severity.ERROR,
                    "INVALID_DURATION",
                    "Missing or non-positive data-duration attribute (expected positive seconds).",
                )
            )
        }

        if (!TIMELINES_REGEX.containsMatchIn(html)) {
            issues.add(
                CompositionLintIssue(
                    CompositionLintIssue.Severity.ERROR,
                    "MISSING_TIMELINE",
                    "Composition must register a paused controller in window.__timelines[id] with .seek(timeSec).",
                )
            )
        }

        if (!html.contains("seek")) {
            issues.add(
                CompositionLintIssue(
                    CompositionLintIssue.Severity.ERROR,
                    "MISSING_SEEK",
                    "Timeline controller must expose a deterministic seek(timeSec) method.",
                )
            )
        }

        if (FORBIDDEN_PLAY_REGEX.containsMatchIn(html)) {
            issues.add(
                CompositionLintIssue(
                    CompositionLintIssue.Severity.ERROR,
                    "FORBIDDEN_PLAY",
                    "Do not call .play() inside HyperFrames compositions; keep timelines paused and driven by seek(t).",
                )
            )
        }

        if (FORBIDDEN_INTERVAL_REGEX.containsMatchIn(html)) {
            issues.add(
                CompositionLintIssue(
                    CompositionLintIssue.Severity.ERROR,
                    "FORBIDDEN_INTERVAL",
                    "setInterval() breaks deterministic frame-by-frame MP4 export.",
                )
            )
        }

        if (FORBIDDEN_RAF_REGEX.containsMatchIn(html)) {
            issues.add(
                CompositionLintIssue(
                    CompositionLintIssue.Severity.WARNING,
                    "RAF_WARNING",
                    "Ensure requestAnimationFrame does not drive animation time independently of seek(t).",
                )
            )
        }

        LOCAL_SRC_REGEX.findAll(html).forEach { m ->
            val ref = m.groupValues[1]
            if (ref.startsWith("http://") || ref.startsWith("https://") || ref.startsWith("data:") || ref.startsWith("#")) {
                return@forEach
            }
            if (ref.startsWith("/data/") || ref.startsWith("/sdcard/") || ref.startsWith("file:///")) {
                issues.add(
                    CompositionLintIssue(
                        CompositionLintIssue.Severity.ERROR,
                        "ABSOLUTE_PATH",
                        "Avoid absolute device path '$ref'. Use relative project path like 'assets/...'.",
                    )
                )
                return@forEach
            }
            if (storage != null && projectId != null && !ref.contains("{{")) {
                val resolved = runCatching { storage.resolveSafe(projectId, ref) }.getOrNull()
                if (resolved == null || !resolved.exists()) {
                    val fallback = runCatching { File(storage.projectDir(projectId), ref) }.getOrNull()
                    if (fallback == null || !fallback.exists()) {
                        issues.add(
                            CompositionLintIssue(
                                CompositionLintIssue.Severity.WARNING,
                                "MISSING_ASSET",
                                "Local asset '$ref' was not found in project folder.",
                            )
                        )
                    }
                }
            }
        }

        return issues
    }

    fun extractCompositionId(html: String): String? =
        COMPOSITION_ID_REGEX.find(html)?.groupValues?.getOrNull(1)

    fun extractDurationSec(html: String): Double? =
        DURATION_REGEX.find(html)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
}
