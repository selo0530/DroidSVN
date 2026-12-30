package com.droidsvn.app.core.svn

import com.droidsvn.app.model.DiffFile
import com.droidsvn.app.model.DiffLine
import com.droidsvn.app.model.DiffLineType
import com.droidsvn.app.model.InlineDiffSpan
import com.droidsvn.app.model.SvnDiffResult
import com.droidsvn.app.model.WinMergeCell
import com.droidsvn.app.model.WinMergeRow
import com.droidsvn.app.model.WinMergeRowType

object DiffParser {
    private val hunkHeaderRegex = Regex("""^@@\s+-(\d+)(?:,\d+)?\s+\+(\d+)(?:,\d+)?\s+@@.*$""")

    fun parse(rawDiff: String): SvnDiffResult {
        if (rawDiff.isBlank()) {
            return SvnDiffResult(
                rawDiff = rawDiff,
                files = emptyList(),
                totalAdditions = 0,
                totalDeletions = 0
            )
        }

        val files = mutableListOf<DiffFile>()
        var currentPath: String? = null
        var currentLines = mutableListOf<DiffLine>()
        var currentAdds = 0
        var currentDels = 0
        var oldLine = 0
        var newLine = 0
        var inHunk = false

        fun flushFile() {
            val path = currentPath ?: return
            files += DiffFile(
                path = path,
                additions = currentAdds,
                deletions = currentDels,
                lines = currentLines.toList()
            )
            currentLines = mutableListOf()
            currentAdds = 0
            currentDels = 0
            inHunk = false
        }

        rawDiff.lineSequence().forEach { line ->
            when {
                line.startsWith("Index: ") -> {
                    flushFile()
                    currentPath = line.removePrefix("Index: ").trim()
                    currentLines += DiffLine(DiffLineType.FILE_HEADER, line)
                }
                line.startsWith("===") && currentPath != null && !inHunk -> {
                    currentLines += DiffLine(DiffLineType.META, line)
                }
                line.startsWith("--- ") && !inHunk -> {
                    if (currentPath == null) {
                        currentPath = line.removePrefix("--- ").substringBefore('\t').trim()
                    }
                    currentLines += DiffLine(DiffLineType.META, line)
                }
                line.startsWith("+++ ") && !inHunk -> {
                    currentLines += DiffLine(DiffLineType.META, line)
                }
                line.startsWith("@@ ") -> {
                    inHunk = true
                    val match = hunkHeaderRegex.matchEntire(line)
                    if (match != null) {
                        oldLine = match.groupValues[1].toIntOrNull() ?: 1
                        newLine = match.groupValues[2].toIntOrNull() ?: 1
                    }
                    currentLines += DiffLine(DiffLineType.HUNK_HEADER, line)
                }
                inHunk && line.startsWith("+") -> {
                    currentAdds++
                    currentLines += DiffLine(
                        type = DiffLineType.ADDED,
                        content = line.drop(1),
                        oldLineNumber = null,
                        newLineNumber = newLine++
                    )
                }
                inHunk && line.startsWith("-") -> {
                    currentDels++
                    currentLines += DiffLine(
                        type = DiffLineType.REMOVED,
                        content = line.drop(1),
                        oldLineNumber = oldLine++,
                        newLineNumber = null
                    )
                }
                inHunk && line.startsWith("\\") -> {
                    currentLines += DiffLine(DiffLineType.META, line)
                }
                inHunk -> {
                    val content = if (line.startsWith(" ")) line.drop(1) else line
                    currentLines += DiffLine(
                        type = DiffLineType.CONTEXT,
                        content = content,
                        oldLineNumber = oldLine++,
                        newLineNumber = newLine++
                    )
                }
                else -> {
                    if (currentPath == null && line.isNotBlank()) {
                        currentPath = "diff"
                    }
                    if (line.isNotBlank()) {
                        currentLines += DiffLine(DiffLineType.META, line)
                    }
                }
            }
        }
        flushFile()

        return SvnDiffResult(
            rawDiff = rawDiff,
            files = files,
            totalAdditions = files.sumOf { it.additions },
            totalDeletions = files.sumOf { it.deletions }
        )
    }

    /**
     * Converts a parsed unified DiffFile into WinMerge-style aligned left/right rows
     * with paired MODIFIED rows, intraline highlight spans, and aligned blank filler slots.
     */
    fun buildWinMergeRows(file: DiffFile): List<WinMergeRow> {
        val rows = mutableListOf<WinMergeRow>()
        val lines = file.lines
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            when (line.type) {
                DiffLineType.FILE_HEADER, DiffLineType.META -> {
                    i++
                }
                DiffLineType.HUNK_HEADER -> {
                    rows += WinMergeRow(
                        type = WinMergeRowType.HUNK_DIVIDER,
                        hunkHeader = line.content
                    )
                    i++
                }
                DiffLineType.CONTEXT -> {
                    rows += WinMergeRow(
                        type = WinMergeRowType.UNCHANGED,
                        left = WinMergeCell(line.oldLineNumber, line.content),
                        right = WinMergeCell(line.newLineNumber, line.content)
                    )
                    i++
                }
                DiffLineType.REMOVED, DiffLineType.ADDED -> {
                    val removedBlock = mutableListOf<DiffLine>()
                    val addedBlock = mutableListOf<DiffLine>()
                    while (i < lines.size && lines[i].type == DiffLineType.REMOVED) {
                        removedBlock += lines[i]
                        i++
                    }
                    while (i < lines.size && lines[i].type == DiffLineType.ADDED) {
                        addedBlock += lines[i]
                        i++
                    }

                    val pairedCount = minOf(removedBlock.size, addedBlock.size)
                    for (idx in 0 until pairedCount) {
                        val rem = removedBlock[idx]
                        val add = addedBlock[idx]
                        val (leftSpans, rightSpans) = computeInlineDiff(rem.content, add.content)
                        rows += WinMergeRow(
                            type = WinMergeRowType.MODIFIED,
                            left = WinMergeCell(rem.oldLineNumber, rem.content, leftSpans),
                            right = WinMergeCell(add.newLineNumber, add.content, rightSpans)
                        )
                    }
                    for (idx in pairedCount until removedBlock.size) {
                        val rem = removedBlock[idx]
                        rows += WinMergeRow(
                            type = WinMergeRowType.REMOVED,
                            left = WinMergeCell(rem.oldLineNumber, rem.content),
                            right = null
                        )
                    }
                    for (idx in pairedCount until addedBlock.size) {
                        val add = addedBlock[idx]
                        rows += WinMergeRow(
                            type = WinMergeRowType.ADDED,
                            left = null,
                            right = WinMergeCell(add.newLineNumber, add.content)
                        )
                    }
                }
            }
        }
        return rows
    }

    /**
     * Computes WinMerge-style intraline changed spans by finding common prefix and suffix.
     */
    fun computeInlineDiff(oldText: String, newText: String): Pair<List<InlineDiffSpan>, List<InlineDiffSpan>> {
        if (oldText == newText) return emptyList<InlineDiffSpan>() to emptyList()
        if (oldText.isEmpty()) return emptyList<InlineDiffSpan>() to listOf(InlineDiffSpan(0, newText.length))
        if (newText.isEmpty()) return listOf(InlineDiffSpan(0, oldText.length)) to emptyList()

        val minLen = minOf(oldText.length, newText.length)
        var prefix = 0
        while (prefix < minLen && oldText[prefix] == newText[prefix]) {
            prefix++
        }

        var suffix = 0
        val maxSuffix = minLen - prefix
        while (suffix < maxSuffix &&
            oldText[oldText.length - 1 - suffix] == newText[newText.length - 1 - suffix]
        ) {
            suffix++
        }

        val oldEnd = oldText.length - suffix
        val newEnd = newText.length - suffix
        val leftSpans = if (oldEnd > prefix) listOf(InlineDiffSpan(prefix, oldEnd)) else emptyList()
        val rightSpans = if (newEnd > prefix) listOf(InlineDiffSpan(prefix, newEnd)) else emptyList()
        return leftSpans to rightSpans
    }
}
