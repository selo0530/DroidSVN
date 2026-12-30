package com.droidsvn.app.model

import kotlinx.serialization.Serializable

enum class SvnFileStatusType(val code: String, val displayLabel: String) {
    NORMAL(" ", "Normal"),
    MODIFIED("M", "Modified"),
    ADDED("A", "Added"),
    DELETED("D", "Deleted"),
    MISSING("!", "Missing"),
    CONFLICTED("C", "Conflicted"),
    UNVERSIONED("?", "Unversioned"),
    IGNORED("I", "Ignored"),
    REPLACED("R", "Replaced"),
    OBSTRUCTED("~", "Obstructed"),
    EXTERNAL("X", "External"),
    INCOMPLETE("!", "Incomplete");

    val isActionableChange: Boolean
        get() = this in setOf(MODIFIED, ADDED, DELETED, MISSING, CONFLICTED, REPLACED)
}

enum class SvnDepth(val label: String) {
    INFINITY("Fully recursive (Infinity)"),
    IMMEDIATES("Immediate children only"),
    FILES("Only file children"),
    EMPTY("This folder only (Empty)")
}

enum class ConflictResolutionChoice(val label: String, val description: String) {
    MINE_FULL("Use Mine", "Keep your local edits and discard incoming repository changes"),
    THEIRS_FULL("Use Theirs", "Accept incoming repository changes and discard local edits"),
    WORKING("Mark Working Resolved", "Keep the current edited file on disk as the final resolution"),
    BASE("Revert to Base", "Discard both and restore the original base revision")
}

@Serializable
enum class StorageLocation {
    APP_PRIVATE,
    SHARED_PUBLIC
}

@Serializable
enum class ThemeMode(val label: String) {
    SYSTEM("System default"),
    LIGHT("Light"),
    DARK("Dark")
}

data class SvnStatusItem(
    val path: String,
    val relativePath: String,
    val name: String,
    val isDirectory: Boolean,
    val textStatus: SvnFileStatusType,
    val propStatus: SvnFileStatusType = SvnFileStatusType.NORMAL,
    val revision: Long = -1L,
    val committedRevision: Long = -1L,
    val author: String? = null,
    val committedDateMillis: Long? = null,
    val sizeBytes: Long = 0L,
    val isLocked: Boolean = false,
    val lockOwner: String? = null,
    val hasConflict: Boolean = false,
    val conflictBasePath: String? = null,
    val conflictMinePath: String? = null,
    val conflictTheirsPath: String? = null,
    val remoteTextStatus: SvnFileStatusType? = null
) {
    val effectiveStatus: SvnFileStatusType
        get() = when {
            hasConflict || textStatus == SvnFileStatusType.CONFLICTED || propStatus == SvnFileStatusType.CONFLICTED ->
                SvnFileStatusType.CONFLICTED
            textStatus != SvnFileStatusType.NORMAL -> textStatus
            propStatus != SvnFileStatusType.NORMAL -> propStatus
            else -> SvnFileStatusType.NORMAL
        }
}

@Serializable
data class WorkingCopySummary(
    val modifiedCount: Int = 0,
    val addedCount: Int = 0,
    val deletedCount: Int = 0,
    val conflictedCount: Int = 0,
    val unversionedCount: Int = 0
) {
    val totalChangedCount: Int
        get() = modifiedCount + addedCount + deletedCount + conflictedCount

    val isClean: Boolean
        get() = totalChangedCount == 0 && unversionedCount == 0
}

@Serializable
data class WorkingCopy(
    val id: String,
    val name: String,
    val localPath: String,
    val repositoryUrl: String,
    val repositoryRoot: String,
    val relativeBranch: String,
    val revision: Long,
    val storageLocation: StorageLocation = StorageLocation.APP_PRIVATE,
    val lastSyncedAt: Long = System.currentTimeMillis(),
    val summary: WorkingCopySummary = WorkingCopySummary()
)

data class WorkingCopyInfo(
    val localPath: String,
    val repositoryUrl: String,
    val repositoryRoot: String,
    val relativeBranch: String,
    val revision: Long,
    val lastAuthor: String?,
    val lastCommittedRev: Long
)

data class SvnChangedPath(
    val type: Char,
    val path: String,
    val copyFromPath: String? = null,
    val copyFromRevision: Long = -1L
)

data class SvnLogEntry(
    val revision: Long,
    val author: String,
    val dateMillis: Long,
    val message: String,
    val changedPaths: List<SvnChangedPath> = emptyList()
)

data class SvnRepoEntry(
    val name: String,
    val path: String,
    val url: String,
    val isDirectory: Boolean,
    val revision: Long,
    val author: String,
    val dateMillis: Long,
    val sizeBytes: Long,
    val hasLock: Boolean = false
)

data class SvnBlameLine(
    val lineNumber: Int,
    val revision: Long,
    val author: String,
    val dateMillis: Long,
    val content: String
)

enum class DiffLineType {
    FILE_HEADER,
    HUNK_HEADER,
    ADDED,
    REMOVED,
    CONTEXT,
    META
}

data class DiffLine(
    val type: DiffLineType,
    val content: String,
    val oldLineNumber: Int? = null,
    val newLineNumber: Int? = null
)

data class DiffFile(
    val path: String,
    val additions: Int,
    val deletions: Int,
    val lines: List<DiffLine>
)

data class SvnDiffResult(
    val rawDiff: String,
    val files: List<DiffFile>,
    val totalAdditions: Int,
    val totalDeletions: Int
)

@Serializable
data class SvnOperationEvent(
    val timestampMillis: Long = System.currentTimeMillis(),
    val actionCode: String,
    val actionLabel: String,
    val path: String,
    val revision: Long? = null,
    val isError: Boolean = false,
    val isConflict: Boolean = false
)

data class CommitResult(
    val newRevision: Long,
    val author: String?,
    val dateMillis: Long,
    val isEmpty: Boolean = false
)

@Serializable
data class SvnBookmark(
    val id: String,
    val name: String,
    val url: String,
    val lastUsedAt: Long = System.currentTimeMillis()
)

@Serializable
data class ActivityRecord(
    val id: String,
    val operationName: String,
    val targetName: String,
    val startedAt: Long,
    val completedAt: Long,
    val success: Boolean,
    val summary: String,
    val events: List<SvnOperationEvent> = emptyList()
)

@Serializable
data class SavedCredentialSummary(
    val realm: String,
    val username: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
data class TrustedCertificateSummary(
    val realm: String,
    val fingerprint: String,
    val subject: String,
    val trustedAt: Long = System.currentTimeMillis()
)

@Serializable
enum class DiffViewStyle(val label: String) {
    GIT_UNIFIED("Git Diff"),
    WINMERGE("WinMerge")
}

@Serializable
enum class WinMergeOrientation(val label: String) {
    SIDE_BY_SIDE("좌우"),
    TOP_BOTTOM("상하")
}

enum class WinMergeRowType {
    HUNK_DIVIDER,
    UNCHANGED,
    MODIFIED,
    ADDED,
    REMOVED
}

data class InlineDiffSpan(
    val start: Int,
    val endExclusive: Int
)

data class WinMergeCell(
    val lineNumber: Int?,
    val text: String,
    val highlightSpans: List<InlineDiffSpan> = emptyList()
)

data class WinMergeRow(
    val type: WinMergeRowType,
    val left: WinMergeCell? = null,
    val right: WinMergeCell? = null,
    val hunkHeader: String? = null
)

@Serializable
data class AppSettings(
    val useSharedStorageDefault: Boolean = false,
    val sharedStorageBasePath: String = "/storage/emulated/0/DroidSVN",
    val diffViewStyle: DiffViewStyle = DiffViewStyle.GIT_UNIFIED,
    val winMergeOrientation: WinMergeOrientation = WinMergeOrientation.SIDE_BY_SIDE,
    val diffWordWrap: Boolean = false,
    val diffFontSizeSp: Int = 12,
    val showLineNumbers: Boolean = true,
    val showUnversionedInCommit: Boolean = true,
    val autoCheckUpdates: Boolean = true,
    val updateRepoSlug: String = "selo0530/DroidSVN",
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val maxRecentMessages: Int = 20
)
