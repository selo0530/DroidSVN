package com.droidsvn.app.core.svn

import com.droidsvn.app.model.CommitResult
import com.droidsvn.app.model.ConflictResolutionChoice
import com.droidsvn.app.model.SvnBlameLine
import com.droidsvn.app.model.SvnDepth
import com.droidsvn.app.model.SvnDiffResult
import com.droidsvn.app.model.SvnLogEntry
import com.droidsvn.app.model.SvnOperationEvent
import com.droidsvn.app.model.SvnRepoEntry
import com.droidsvn.app.model.SvnStatusItem
import com.droidsvn.app.model.WorkingCopyInfo
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

interface SvnEngine {
    suspend fun checkout(
        url: String,
        destinationDir: File,
        revision: Long? = null,
        depth: SvnDepth = SvnDepth.INFINITY,
        cancelFlag: AtomicBoolean = AtomicBoolean(false),
        onEvent: (SvnOperationEvent) -> Unit = {}
    ): WorkingCopyInfo

    suspend fun cleanupAndResumeCheckout(
        url: String,
        destinationDir: File,
        revision: Long? = null,
        depth: SvnDepth = SvnDepth.INFINITY,
        cancelFlag: AtomicBoolean = AtomicBoolean(false),
        onEvent: (SvnOperationEvent) -> Unit = {}
    ): WorkingCopyInfo

    suspend fun inspectWorkingCopy(directory: File): WorkingCopyInfo

    suspend fun status(
        target: File,
        includeIgnored: Boolean = false,
        checkRemote: Boolean = false,
        cancelFlag: AtomicBoolean = AtomicBoolean(false)
    ): List<SvnStatusItem>

    suspend fun update(
        target: File,
        revision: Long? = null,
        depth: SvnDepth = SvnDepth.INFINITY,
        cancelFlag: AtomicBoolean = AtomicBoolean(false),
        onEvent: (SvnOperationEvent) -> Unit = {}
    ): Long

    suspend fun commit(
        targets: List<File>,
        message: String,
        keepLocks: Boolean = false,
        cancelFlag: AtomicBoolean = AtomicBoolean(false),
        onEvent: (SvnOperationEvent) -> Unit = {}
    ): CommitResult

    suspend fun diffWorkingCopy(target: File): SvnDiffResult

    suspend fun diffRevisions(
        urlOrPath: String,
        startRevision: Long,
        endRevision: Long
    ): SvnDiffResult

    suspend fun log(
        targetOrUrl: String,
        limit: Int = 50,
        startRevision: Long? = null,
        endRevision: Long? = null,
        cancelFlag: AtomicBoolean = AtomicBoolean(false)
    ): List<SvnLogEntry>

    suspend fun revert(
        targets: List<File>,
        recursive: Boolean = true,
        cancelFlag: AtomicBoolean = AtomicBoolean(false),
        onEvent: (SvnOperationEvent) -> Unit = {}
    )

    suspend fun add(
        targets: List<File>,
        recursive: Boolean = true,
        cancelFlag: AtomicBoolean = AtomicBoolean(false),
        onEvent: (SvnOperationEvent) -> Unit = {}
    )

    suspend fun delete(
        targets: List<File>,
        force: Boolean = true,
        cancelFlag: AtomicBoolean = AtomicBoolean(false),
        onEvent: (SvnOperationEvent) -> Unit = {}
    )

    suspend fun cleanup(
        wcRoot: File,
        cancelFlag: AtomicBoolean = AtomicBoolean(false),
        onEvent: (SvnOperationEvent) -> Unit = {}
    )

    suspend fun browseRepo(
        url: String,
        revision: Long? = null,
        cancelFlag: AtomicBoolean = AtomicBoolean(false)
    ): List<SvnRepoEntry>

    suspend fun catFile(
        urlOrPath: String,
        revision: Long? = null
    ): String

    suspend fun remoteMkdir(url: String, message: String): CommitResult

    suspend fun remoteDelete(url: String, message: String): CommitResult

    suspend fun branchOrTag(
        sourceUrlOrPath: String,
        destinationUrl: String,
        revision: Long? = null,
        message: String
    ): CommitResult

    suspend fun switchWorkingCopy(
        wcDir: File,
        targetUrl: String,
        revision: Long? = null,
        cancelFlag: AtomicBoolean = AtomicBoolean(false),
        onEvent: (SvnOperationEvent) -> Unit = {}
    ): Long

    suspend fun merge(
        wcDir: File,
        sourceUrl: String,
        startRevision: Long,
        endRevision: Long,
        dryRun: Boolean = false,
        cancelFlag: AtomicBoolean = AtomicBoolean(false),
        onEvent: (SvnOperationEvent) -> Unit = {}
    )

    suspend fun relocate(wcDir: File, oldUrl: String, newUrl: String)

    suspend fun blame(
        targetOrUrl: String,
        startRevision: Long = 1L,
        endRevision: Long? = null,
        cancelFlag: AtomicBoolean = AtomicBoolean(false)
    ): List<SvnBlameLine>

    suspend fun resolveConflict(
        file: File,
        choice: ConflictResolutionChoice
    )

    suspend fun lock(targets: List<File>, message: String, stealLock: Boolean = false)

    suspend fun unlock(targets: List<File>, breakLock: Boolean = false)

    suspend fun addToIgnore(file: File)

    suspend fun getProperties(target: File): Map<String, String>

    suspend fun setProperty(target: File, name: String, value: String?)

    suspend fun export(
        sourceUrlOrPath: String,
        destinationDir: File,
        revision: Long? = null,
        cancelFlag: AtomicBoolean = AtomicBoolean(false),
        onEvent: (SvnOperationEvent) -> Unit = {}
    ): Long

    suspend fun createPatch(target: File, outputFile: File): File
}
