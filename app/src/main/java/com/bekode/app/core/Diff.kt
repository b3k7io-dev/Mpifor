package com.bekode.app.core

object Diff {
    data class Stats(val added: Int, val removed: Int)

    fun lineStats(before: String, after: String): Stats {
        if (before == after) return Stats(0, 0)
        val oldLines = if (before.isEmpty()) emptyList() else before.lines()
        val newLines = if (after.isEmpty()) emptyList() else after.lines()
        val oldCounts = oldLines.groupingBy { it }.eachCount().toMutableMap()
        var common = 0
        for (line in newLines) {
            val count = oldCounts[line] ?: 0
            if (count > 0) {
                common++
                oldCounts[line] = count - 1
            }
        }
        return Stats(
            added = (newLines.size - common).coerceAtLeast(0),
            removed = (oldLines.size - common).coerceAtLeast(0),
        )
    }

    fun compactPreview(before: String, after: String, maxLines: Int = 40): String {
        val oldLines = if (before.isEmpty()) emptyList() else before.lines()
        val newLines = if (after.isEmpty()) emptyList() else after.lines()
        val out = StringBuilder()
        val max = maxOf(oldLines.size, newLines.size)
        var shown = 0
        for (i in 0 until max) {
            val o = oldLines.getOrNull(i)
            val n = newLines.getOrNull(i)
            if (o != n) {
                if (o != null) {
                    out.append("- ").append(o).append('\n')
                    shown++
                }
                if (n != null) {
                    out.append("+ ").append(n).append('\n')
                    shown++
                }
            }
            if (shown >= maxLines) {
                out.append("… (truncated)\n")
                break
            }
        }
        return out.toString().trimEnd()
    }
}
