package com.droidsvn.app.core.svn

import com.droidsvn.app.model.DiffLineType
import com.droidsvn.app.model.WinMergeRowType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiffParserTest {

    private val sampleUnifiedDiff = """
        Index: src/Main.kt
        ===================================================================
        --- src/Main.kt	(revision 1)
        +++ src/Main.kt	(working copy)
        @@ -1,5 +1,6 @@
         package demo
        -fun greet() = "Hello World"
        +fun greet(name: String) = "Hello Android"
        +fun extra() = 42
         fun main() {
        -    println(greet())
        +    println(greet("DroidSVN"))
         }
    """.trimIndent()

    @Test
    fun parseUnifiedDiff_extractsFilesLineNumbersAndCounts() {
        val result = DiffParser.parse(sampleUnifiedDiff)
        assertEquals(1, result.files.size)
        assertEquals("src/Main.kt", result.files[0].path)
        assertEquals(3, result.totalAdditions)
        assertEquals(2, result.totalDeletions)

        val addedLines = result.files[0].lines.filter { it.type == DiffLineType.ADDED }
        val removedLines = result.files[0].lines.filter { it.type == DiffLineType.REMOVED }
        assertEquals(3, addedLines.size)
        assertEquals(2, removedLines.size)
        assertEquals(2, removedLines.first().oldLineNumber)
        assertEquals(2, addedLines.first().newLineNumber)
    }

    @Test
    fun buildWinMergeRows_pairsModifiedAndPadsPureAdditionsWithBlankLeftSlot() {
        val parsed = DiffParser.parse(sampleUnifiedDiff)
        val rows = DiffParser.buildWinMergeRows(parsed.files[0])

        assertEquals(WinMergeRowType.HUNK_DIVIDER, rows[0].type)
        assertEquals(WinMergeRowType.UNCHANGED, rows[1].type)

        // First removed + first added are paired as MODIFIED with intraline highlight spans
        val modifiedRow = rows[2]
        assertEquals(WinMergeRowType.MODIFIED, modifiedRow.type)
        assertNotNull(modifiedRow.left)
        assertNotNull(modifiedRow.right)
        assertTrue(modifiedRow.left!!.highlightSpans.isNotEmpty())
        assertTrue(modifiedRow.right!!.highlightSpans.isNotEmpty())

        // Second added line in the 1-removed/2-added block has empty left filler cell
        val pureAddedRow = rows[3]
        assertEquals(WinMergeRowType.ADDED, pureAddedRow.type)
        assertNull(pureAddedRow.left)
        assertEquals("fun extra() = 42", pureAddedRow.right?.text)
    }

    @Test
    fun computeInlineDiff_highlightsChangedSubstringPrecisely() {
        val (leftSpans, rightSpans) = DiffParser.computeInlineDiff(
            "val version = \"1.0.0\"",
            "val version = \"2.1.0\""
        )
        assertEquals(1, leftSpans.size)
        assertEquals(1, rightSpans.size)
        assertEquals("1.0", "val version = \"1.0.0\"".substring(leftSpans[0].start, leftSpans[0].endExclusive))
        assertEquals("2.1", "val version = \"2.1.0\"".substring(rightSpans[0].start, rightSpans[0].endExclusive))
    }
}
