package com.droidsvn.app.core.svn

import com.droidsvn.app.model.CommitResult
import com.droidsvn.app.model.ConflictResolutionChoice
import com.droidsvn.app.model.SvnBlameLine
import com.droidsvn.app.model.SvnChangedPath
import com.droidsvn.app.model.SvnDepth
import com.droidsvn.app.model.SvnDiffResult
import com.droidsvn.app.model.SvnFileStatusType
import com.droidsvn.app.model.SvnLogEntry
import com.droidsvn.app.model.SvnOperationEvent
import com.droidsvn.app.model.SvnRepoEntry
import com.droidsvn.app.model.SvnStatusItem
import com.droidsvn.app.model.WorkingCopyInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.tmatesoft.svn.core.SVNCancelException
import org.tmatesoft.svn.core.SVNDepth as KitDepth
import org.tmatesoft.svn.core.SVNDirEntry
import org.tmatesoft.svn.core.SVNErrorCode
import org.tmatesoft.svn.core.SVNErrorMessage
import org.tmatesoft.svn.core.SVNException
import org.tmatesoft.svn.core.SVNNodeKind
import org.tmatesoft.svn.core.SVNPropertyValue
import org.tmatesoft.svn.core.SVNURL
import org.tmatesoft.svn.core.internal.io.dav.DAVRepositoryFactory
import org.tmatesoft.svn.core.internal.io.fs.FSRepositoryFactory
import org.tmatesoft.svn.core.internal.io.svn.SVNRepositoryFactoryImpl
import org.tmatesoft.svn.core.wc.ISVNAnnotateHandler
import org.tmatesoft.svn.core.wc.ISVNEventHandler
import org.tmatesoft.svn.core.wc.ISVNPropertyHandler
import org.tmatesoft.svn.core.wc.SVNClientManager
import org.tmatesoft.svn.core.wc.SVNConflictChoice
import org.tmatesoft.svn.core.wc.SVNCopySource
import org.tmatesoft.svn.core.wc.SVNEvent
import org.tmatesoft.svn.core.wc.SVNEventAction
import org.tmatesoft.svn.core.wc.SVNPropertyData
import org.tmatesoft.svn.core.wc.SVNRevision
import org.tmatesoft.svn.core.wc.SVNRevisionRange
import org.tmatesoft.svn.core.wc.SVNStatusType
import org.tmatesoft.svn.core.wc.SVNWCUtil
import org.tmatesoft.svn.core.wc2.SvnTarget
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.Date
import java.util.concurrent.atomic.AtomicBoolean

object SvnErrorClassifier {
    private val pathInQuotesRegex = Regex("""'(/[^']+)'""")

    fun isCleanupRequired(error: Throwable?): Boolean {
        var cur: Throwable? = error
        while (cur != null) {
            if (cur is SVNException) {
                val code = cur.errorMessage?.errorCode
                if (code == SVNErrorCode.WC_LOCKED || code == SVNErrorCode.WC_CLEANUP_REQUIRED) {
                    return true
                }
            }
            val msg = cur.message.orEmpty().lowercase()
            if (msg.contains("e155004") ||
                msg.contains("e155037") ||
                msg.contains("run 'svn cleanup'") ||
                msg.contains("unfinished work items") ||
                (msg.contains("working copy") && msg.contains("locked"))
            ) {
                return true
            }
            cur = cur.cause
        }
        return false
    }

    fun extractCleanupDirectory(error: Throwable?, fallbackDir: File): File {
        val msg = error?.message.orEmpty()
        val matchedPath = pathInQuotesRegex.find(msg)?.groupValues?.getOrNull(1)
        if (!matchedPath.isNullOrBlank()) {
            val candidate = File(matchedPath)
            if (candidate.exists() && candidate.isDirectory) {
                return candidate
            }
        }
        return fallbackDir
    }
}

class SvnKitEngine(
    private val credentialStore: CredentialStore,
    private val promptBroker: AuthPromptBroker? = null,
    private val configDir: File? = null
) : SvnEngine {

    init {
        ensureInitialized()
    }

    private fun <T> withClientManager(
        cancelFlag: AtomicBoolean = AtomicBoolean(false),
        onEvent: ((SvnOperationEvent) -> Unit)? = null,
        block: (SVNClientManager) -> T
    ): T {
        val options = if (configDir != null) {
            SVNWCUtil.createDefaultOptions(configDir, true)
        } else {
            SVNWCUtil.createDefaultOptions(true)
        }
        val authManager = DroidSvnAuthFactory.createAuthManager(credentialStore, promptBroker, configDir)
        val manager = SVNClientManager.newInstance(options, authManager)
        val handler = createEventHandler(cancelFlag, onEvent)
        manager.updateClient.setEventHandler(handler)
        manager.commitClient.setEventHandler(handler)
        manager.wcClient.setEventHandler(handler)
        manager.diffClient.setEventHandler(handler)
        manager.copyClient.setEventHandler(handler)
        manager.logClient.setEventHandler(handler)
        manager.statusClient.setEventHandler(handler)
        return try {
            block(manager)
        } finally {
            manager.dispose()
        }
    }

    override suspend fun checkout(
        url: String,
        destinationDir: File,
        revision: Long?,
        depth: SvnDepth,
        cancelFlag: AtomicBoolean,
        onEvent: (SvnOperationEvent) -> Unit
    ): WorkingCopyInfo = withContext(Dispatchers.IO) {
        if (!destinationDir.exists()) {
            destinationDir.mkdirs()
        }
        val svnUrl = SVNURL.parseURIEncoded(url.trim())
        val rev = revision?.let { SVNRevision.create(it) } ?: SVNRevision.HEAD
        withClientManager(cancelFlag, onEvent) { client ->
            client.updateClient.isIgnoreExternals = false
            client.updateClient.doCheckout(
                svnUrl,
                destinationDir,
                SVNRevision.HEAD,
                rev,
                depth.toKitDepth(),
                true
            )
            val info = client.wcClient.doInfo(destinationDir, SVNRevision.WORKING)
            toWorkingCopyInfo(destinationDir, info)
        }
    }

    override suspend fun cleanupAndResumeCheckout(
        url: String,
        destinationDir: File,
        revision: Long?,
        depth: SvnDepth,
        cancelFlag: AtomicBoolean,
        onEvent: (SvnOperationEvent) -> Unit
    ): WorkingCopyInfo = withContext(Dispatchers.IO) {
        if (!destinationDir.exists()) {
            destinationDir.mkdirs()
        }
        val svnUrl = SVNURL.parseURIEncoded(url.trim())
        val rev = revision?.let { SVNRevision.create(it) } ?: SVNRevision.HEAD
        withClientManager(cancelFlag, onEvent) { client ->
            // 1. Run thorough cleanup first to clear unfinished work queue items & stale locks
            if (File(destinationDir, ".svn").exists()) {
                onEvent(
                    SvnOperationEvent(
                        actionCode = "CLN",
                        actionLabel = "Cleanup",
                        path = destinationDir.absolutePath
                    )
                )
                runFullCleanup(client, destinationDir)
                onEvent(
                    SvnOperationEvent(
                        actionCode = "OK",
                        actionLabel = "Cleaned up",
                        path = destinationDir.absolutePath
                    )
                )
            }

            // 2. Resume interrupted checkout via update if WC metadata is already initialized,
            //    otherwise continue via doCheckout with unversioned obstructions allowed.
            client.updateClient.isIgnoreExternals = false
            val existingInfo = runCatching {
                client.wcClient.doInfo(destinationDir, SVNRevision.WORKING)
            }.getOrNull()

            val canResumeWithUpdate = existingInfo != null &&
                existingInfo.url != null &&
                existingInfo.url.toString().trimEnd('/').equals(svnUrl.toString().trimEnd('/'), ignoreCase = true)

            if (canResumeWithUpdate) {
                onEvent(
                    SvnOperationEvent(
                        actionCode = "RES",
                        actionLabel = "Resuming",
                        path = destinationDir.absolutePath
                    )
                )
                client.updateClient.doUpdate(
                    destinationDir,
                    rev,
                    depth.toKitDepth(),
                    true,
                    false
                )
            } else {
                client.updateClient.doCheckout(
                    svnUrl,
                    destinationDir,
                    SVNRevision.HEAD,
                    rev,
                    depth.toKitDepth(),
                    true
                )
            }

            val finalInfo = client.wcClient.doInfo(destinationDir, SVNRevision.WORKING)
            toWorkingCopyInfo(destinationDir, finalInfo)
        }
    }

    override suspend fun inspectWorkingCopy(directory: File): WorkingCopyInfo = withContext(Dispatchers.IO) {
        withClientManager { client ->
            val info = client.wcClient.doInfo(directory, SVNRevision.WORKING)
            toWorkingCopyInfo(directory, info)
        }
    }

    override suspend fun status(
        target: File,
        includeIgnored: Boolean,
        checkRemote: Boolean,
        cancelFlag: AtomicBoolean
    ): List<SvnStatusItem> = withContext(Dispatchers.IO) {
        val basePath = target.canonicalFile
        val results = mutableListOf<SvnStatusItem>()
        withClientManager(cancelFlag) { client ->
            client.statusClient.doStatus(
                basePath,
                SVNRevision.HEAD,
                KitDepth.INFINITY,
                checkRemote,
                true,
                includeIgnored,
                false,
                { st ->
                    val file = st.file ?: return@doStatus
                    val canonical = file.canonicalFile
                    if (canonical == basePath) return@doStatus
                    val rel = canonical.relativeToOrSelf(basePath).path.replace('\\', '/')
                    if (rel == ".svn" || rel.startsWith(".svn/")) return@doStatus

                    val textStatus = st.nodeStatus.toAppStatus(st.contentsStatus)
                    val propStatus = st.propertiesStatus.toAppStatus(null)
                    val hasConflict = st.isConflicted ||
                        textStatus == SvnFileStatusType.CONFLICTED ||
                        propStatus == SvnFileStatusType.CONFLICTED

                    results += SvnStatusItem(
                        path = canonical.absolutePath,
                        relativePath = rel,
                        name = canonical.name,
                        isDirectory = canonical.isDirectory || st.kind == SVNNodeKind.DIR,
                        textStatus = textStatus,
                        propStatus = propStatus,
                        revision = st.revision?.number ?: -1L,
                        committedRevision = st.committedRevision?.number ?: -1L,
                        author = st.author,
                        committedDateMillis = st.committedDate?.time,
                        sizeBytes = if (canonical.isFile) canonical.length() else 0L,
                        isLocked = st.localLock != null || st.remoteLock != null,
                        lockOwner = st.localLock?.owner ?: st.remoteLock?.owner,
                        hasConflict = hasConflict,
                        conflictBasePath = st.conflictOldFile?.absolutePath,
                        conflictMinePath = st.conflictWrkFile?.absolutePath,
                        conflictTheirsPath = st.conflictNewFile?.absolutePath,
                        remoteTextStatus = st.remoteNodeStatus?.takeIf {
                            it != SVNStatusType.STATUS_NONE && it != SVNStatusType.STATUS_NORMAL
                        }?.toAppStatus(st.remoteContentsStatus)
                    )
                },
                null
            )
        }
        results.sortedWith(
            compareByDescending<SvnStatusItem> { it.isDirectory }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.relativePath }
        )
    }

    override suspend fun update(
        target: File,
        revision: Long?,
        depth: SvnDepth,
        cancelFlag: AtomicBoolean,
        onEvent: (SvnOperationEvent) -> Unit
    ): Long = withContext(Dispatchers.IO) {
        val rev = revision?.let { SVNRevision.create(it) } ?: SVNRevision.HEAD
        withClientManager(cancelFlag, onEvent) { client ->
            client.updateClient.doUpdate(target, rev, depth.toKitDepth(), false, false)
        }
    }

    override suspend fun commit(
        targets: List<File>,
        message: String,
        keepLocks: Boolean,
        cancelFlag: AtomicBoolean,
        onEvent: (SvnOperationEvent) -> Unit
    ): CommitResult = withContext(Dispatchers.IO) {
        withClientManager(cancelFlag, onEvent) { client ->
            val info = client.commitClient.doCommit(
                targets.toTypedArray(),
                keepLocks,
                message,
                null,
                null,
                false,
                false,
                KitDepth.INFINITY
            )
            if (info == null || info.newRevision < 0) {
                CommitResult(
                    newRevision = -1L,
                    author = null,
                    dateMillis = System.currentTimeMillis(),
                    isEmpty = true
                )
            } else {
                CommitResult(
                    newRevision = info.newRevision,
                    author = info.author,
                    dateMillis = info.date?.time ?: System.currentTimeMillis(),
                    isEmpty = false
                )
            }
        }
    }

    override suspend fun diffWorkingCopy(target: File): SvnDiffResult = withContext(Dispatchers.IO) {
        val baos = ByteArrayOutputStream()
        withClientManager { client ->
            client.diffClient.doDiff(
                target,
                SVNRevision.UNDEFINED,
                SVNRevision.BASE,
                SVNRevision.WORKING,
                KitDepth.INFINITY,
                true,
                baos,
                null
            )
        }
        DiffParser.parse(baos.toString(StandardCharsets.UTF_8.name()))
    }

    override suspend fun diffRevisions(
        urlOrPath: String,
        startRevision: Long,
        endRevision: Long
    ): SvnDiffResult = withContext(Dispatchers.IO) {
        val baos = ByteArrayOutputStream()
        val r1 = SVNRevision.create(startRevision)
        val r2 = SVNRevision.create(endRevision)
        withClientManager { client ->
            if (isUrl(urlOrPath)) {
                val url = SVNURL.parseURIEncoded(urlOrPath.trim())
                client.diffClient.doDiff(
                    url,
                    SVNRevision.HEAD,
                    r1,
                    r2,
                    KitDepth.INFINITY,
                    true,
                    baos
                )
            } else {
                val file = File(urlOrPath)
                client.diffClient.doDiff(
                    file,
                    SVNRevision.WORKING,
                    r1,
                    r2,
                    KitDepth.INFINITY,
                    true,
                    baos,
                    null
                )
            }
        }
        DiffParser.parse(baos.toString(StandardCharsets.UTF_8.name()))
    }

    override suspend fun log(
        targetOrUrl: String,
        limit: Int,
        startRevision: Long?,
        endRevision: Long?,
        cancelFlag: AtomicBoolean
    ): List<SvnLogEntry> = withContext(Dispatchers.IO) {
        val entries = mutableListOf<SvnLogEntry>()
        val startRev = startRevision?.let { SVNRevision.create(it) } ?: SVNRevision.HEAD
        val endRev = endRevision?.let { SVNRevision.create(it) } ?: SVNRevision.create(1L)
        withClientManager(cancelFlag) { client ->
            val handler = { logEntry: org.tmatesoft.svn.core.SVNLogEntry ->
                val changed = logEntry.changedPaths?.values?.map { cp ->
                    SvnChangedPath(
                        type = cp.type,
                        path = cp.path,
                        copyFromPath = cp.copyPath,
                        copyFromRevision = cp.copyRevision
                    )
                }?.sortedBy { it.path }.orEmpty()

                entries += SvnLogEntry(
                    revision = logEntry.revision,
                    author = logEntry.author ?: "(unknown)",
                    dateMillis = logEntry.date?.time ?: 0L,
                    message = logEntry.message.orEmpty(),
                    changedPaths = changed
                )
            }

            if (isUrl(targetOrUrl)) {
                val url = SVNURL.parseURIEncoded(targetOrUrl.trim())
                client.logClient.doLog(
                    url,
                    null,
                    SVNRevision.HEAD,
                    startRev,
                    endRev,
                    false,
                    true,
                    limit.toLong(),
                    handler
                )
            } else {
                val file = File(targetOrUrl)
                client.logClient.doLog(
                    arrayOf(file),
                    startRev,
                    endRev,
                    SVNRevision.UNDEFINED,
                    false,
                    true,
                    false,
                    limit.toLong(),
                    null,
                    handler
                )
            }
        }
        entries
    }

    override suspend fun revert(
        targets: List<File>,
        recursive: Boolean,
        cancelFlag: AtomicBoolean,
        onEvent: (SvnOperationEvent) -> Unit
    ) = withContext(Dispatchers.IO) {
        withClientManager(cancelFlag, onEvent) { client ->
            client.wcClient.doRevert(
                targets.toTypedArray(),
                if (recursive) KitDepth.INFINITY else KitDepth.EMPTY,
                null
            )
        }
    }

    override suspend fun add(
        targets: List<File>,
        recursive: Boolean,
        cancelFlag: AtomicBoolean,
        onEvent: (SvnOperationEvent) -> Unit
    ) = withContext(Dispatchers.IO) {
        withClientManager(cancelFlag, onEvent) { client ->
            targets.forEach { file ->
                client.wcClient.doAdd(
                    file,
                    true,
                    false,
                    false,
                    if (recursive) KitDepth.INFINITY else KitDepth.EMPTY,
                    false,
                    true
                )
            }
        }
    }

    override suspend fun delete(
        targets: List<File>,
        force: Boolean,
        cancelFlag: AtomicBoolean,
        onEvent: (SvnOperationEvent) -> Unit
    ) = withContext(Dispatchers.IO) {
        withClientManager(cancelFlag, onEvent) { client ->
            targets.forEach { file ->
                client.wcClient.doDelete(file, force, false)
            }
        }
    }

    override suspend fun cleanup(
        wcRoot: File,
        cancelFlag: AtomicBoolean,
        onEvent: (SvnOperationEvent) -> Unit
    ) = withContext(Dispatchers.IO) {
        withClientManager(cancelFlag, onEvent) { client ->
            runFullCleanup(client, wcRoot)
            onEvent(
                SvnOperationEvent(
                    actionCode = "OK",
                    actionLabel = "Cleanup completed",
                    path = wcRoot.absolutePath
                )
            )
        }
    }

    private fun runFullCleanup(client: SVNClientManager, wcRoot: File) {
        val cleanupOp = client.wcClient.operationsFactory.createCleanup()
        cleanupOp.setSingleTarget(SvnTarget.fromFile(wcRoot))
        cleanupOp.isBreakLocks = true
        cleanupOp.isDeleteWCProperties = false
        cleanupOp.isVacuumPristines = true
        cleanupOp.isRemoveUnversionedItems = false
        cleanupOp.isRemoveIgnoredItems = false
        cleanupOp.isIncludeExternals = true
        cleanupOp.run()
    }

    override suspend fun browseRepo(
        url: String,
        revision: Long?,
        cancelFlag: AtomicBoolean
    ): List<SvnRepoEntry> = withContext(Dispatchers.IO) {
        val svnUrl = SVNURL.parseURIEncoded(url.trim().trimEnd('/'))
        val rev = revision?.let { SVNRevision.create(it) } ?: SVNRevision.HEAD
        val entries = mutableListOf<SvnRepoEntry>()
        withClientManager(cancelFlag) { client ->
            client.logClient.doList(
                svnUrl,
                rev,
                rev,
                false,
                KitDepth.IMMEDIATES,
                SVNDirEntry.DIRENT_ALL
            ) { dirEntry ->
                if (dirEntry.relativePath.isNullOrBlank()) return@doList
                entries += SvnRepoEntry(
                    name = dirEntry.name,
                    path = dirEntry.relativePath,
                    url = dirEntry.url.toString(),
                    isDirectory = dirEntry.kind == SVNNodeKind.DIR,
                    revision = dirEntry.revision,
                    author = dirEntry.author ?: "",
                    dateMillis = dirEntry.date?.time ?: 0L,
                    sizeBytes = dirEntry.size,
                    hasLock = dirEntry.lock != null
                )
            }
        }
        entries.sortedWith(
            compareByDescending<SvnRepoEntry> { it.isDirectory }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
        )
    }

    override suspend fun catFile(urlOrPath: String, revision: Long?): String = withContext(Dispatchers.IO) {
        val rev = revision?.let { SVNRevision.create(it) } ?: SVNRevision.HEAD
        val baos = ByteArrayOutputStream()
        withClientManager { client ->
            if (isUrl(urlOrPath)) {
                client.wcClient.doGetFileContents(
                    SVNURL.parseURIEncoded(urlOrPath.trim()),
                    rev,
                    rev,
                    false,
                    baos
                )
            } else {
                client.wcClient.doGetFileContents(
                    File(urlOrPath),
                    SVNRevision.WORKING,
                    rev,
                    false,
                    baos
                )
            }
        }
        baos.toString(StandardCharsets.UTF_8.name())
    }

    override suspend fun remoteMkdir(url: String, message: String): CommitResult = withContext(Dispatchers.IO) {
        withClientManager { client ->
            val info = client.commitClient.doMkDir(
                arrayOf(SVNURL.parseURIEncoded(url.trim())),
                message,
                null,
                true
            )
            CommitResult(info.newRevision, info.author, info.date?.time ?: System.currentTimeMillis())
        }
    }

    override suspend fun remoteDelete(url: String, message: String): CommitResult = withContext(Dispatchers.IO) {
        withClientManager { client ->
            val info = client.commitClient.doDelete(
                arrayOf(SVNURL.parseURIEncoded(url.trim())),
                message
            )
            CommitResult(info.newRevision, info.author, info.date?.time ?: System.currentTimeMillis())
        }
    }

    override suspend fun branchOrTag(
        sourceUrlOrPath: String,
        destinationUrl: String,
        revision: Long?,
        message: String
    ): CommitResult = withContext(Dispatchers.IO) {
        val rev = revision?.let { SVNRevision.create(it) } ?: SVNRevision.HEAD
        val dest = SVNURL.parseURIEncoded(destinationUrl.trim())
        val source = if (isUrl(sourceUrlOrPath)) {
            SVNCopySource(rev, rev, SVNURL.parseURIEncoded(sourceUrlOrPath.trim()))
        } else {
            SVNCopySource(SVNRevision.WORKING, revision?.let { SVNRevision.create(it) } ?: SVNRevision.WORKING, File(sourceUrlOrPath))
        }
        withClientManager { client ->
            val info = client.copyClient.doCopy(
                arrayOf(source),
                dest,
                false,
                true,
                true,
                message,
                null
            )
            CommitResult(info.newRevision, info.author, info.date?.time ?: System.currentTimeMillis())
        }
    }

    override suspend fun switchWorkingCopy(
        wcDir: File,
        targetUrl: String,
        revision: Long?,
        cancelFlag: AtomicBoolean,
        onEvent: (SvnOperationEvent) -> Unit
    ): Long = withContext(Dispatchers.IO) {
        val url = SVNURL.parseURIEncoded(targetUrl.trim())
        val rev = revision?.let { SVNRevision.create(it) } ?: SVNRevision.HEAD
        withClientManager(cancelFlag, onEvent) { client ->
            client.updateClient.doSwitch(
                wcDir,
                url,
                SVNRevision.HEAD,
                rev,
                KitDepth.INFINITY,
                false,
                false
            )
        }
    }

    override suspend fun merge(
        wcDir: File,
        sourceUrl: String,
        startRevision: Long,
        endRevision: Long,
        dryRun: Boolean,
        cancelFlag: AtomicBoolean,
        onEvent: (SvnOperationEvent) -> Unit
    ) = withContext(Dispatchers.IO) {
        val url = SVNURL.parseURIEncoded(sourceUrl.trim())
        val range = SVNRevisionRange(SVNRevision.create(startRevision), SVNRevision.create(endRevision))
        withClientManager(cancelFlag, onEvent) { client ->
            client.diffClient.doMerge(
                url,
                SVNRevision.HEAD,
                listOf(range),
                wcDir,
                KitDepth.INFINITY,
                true,
                false,
                dryRun,
                false
            )
        }
    }

    override suspend fun relocate(wcDir: File, oldUrl: String, newUrl: String) = withContext(Dispatchers.IO) {
        withClientManager { client ->
            client.updateClient.doRelocate(
                wcDir,
                SVNURL.parseURIEncoded(oldUrl.trim()),
                SVNURL.parseURIEncoded(newUrl.trim()),
                true
            )
        }
    }

    override suspend fun blame(
        targetOrUrl: String,
        startRevision: Long,
        endRevision: Long?,
        cancelFlag: AtomicBoolean
    ): List<SvnBlameLine> = withContext(Dispatchers.IO) {
        val lines = mutableListOf<SvnBlameLine>()
        val startRev = SVNRevision.create(startRevision)
        val endRev = endRevision?.let { SVNRevision.create(it) } ?: SVNRevision.HEAD
        withClientManager(cancelFlag) { client ->
            val handler = object : ISVNAnnotateHandler {
                override fun handleLine(date: Date?, revision: Long, author: String?, line: String?) {
                    lines += SvnBlameLine(
                        lineNumber = lines.size + 1,
                        revision = revision,
                        author = author ?: "?",
                        dateMillis = date?.time ?: 0L,
                        content = line.orEmpty()
                    )
                }

                override fun handleLine(
                    date: Date?,
                    revision: Long,
                    author: String?,
                    line: String?,
                    mergedDate: Date?,
                    mergedRevision: Long,
                    mergedAuthor: String?,
                    mergedPath: String?,
                    lineNumber: Int
                ) {
                    lines += SvnBlameLine(
                        lineNumber = lineNumber + 1,
                        revision = revision,
                        author = author ?: "?",
                        dateMillis = date?.time ?: 0L,
                        content = line.orEmpty()
                    )
                }

                override fun handleRevision(
                    date: Date?,
                    revision: Long,
                    author: String?,
                    contents: File?
                ): Boolean = false

                override fun handleEOF() = Unit
            }

            if (isUrl(targetOrUrl)) {
                client.logClient.doAnnotate(
                    SVNURL.parseURIEncoded(targetOrUrl.trim()),
                    SVNRevision.HEAD,
                    startRev,
                    endRev,
                    false,
                    false,
                    handler,
                    null
                )
            } else {
                client.logClient.doAnnotate(
                    File(targetOrUrl),
                    SVNRevision.WORKING,
                    startRev,
                    endRev,
                    false,
                    false,
                    handler,
                    null
                )
            }
        }
        lines
    }

    override suspend fun resolveConflict(file: File, choice: ConflictResolutionChoice) = withContext(Dispatchers.IO) {
        val svnChoice = when (choice) {
            ConflictResolutionChoice.MINE_FULL -> SVNConflictChoice.MINE_FULL
            ConflictResolutionChoice.THEIRS_FULL -> SVNConflictChoice.THEIRS_FULL
            ConflictResolutionChoice.WORKING -> SVNConflictChoice.MERGED
            ConflictResolutionChoice.BASE -> SVNConflictChoice.BASE
        }
        withClientManager { client ->
            client.wcClient.doResolve(file, KitDepth.EMPTY, svnChoice)
        }
    }

    override suspend fun lock(targets: List<File>, message: String, stealLock: Boolean) = withContext(Dispatchers.IO) {
        withClientManager { client ->
            client.wcClient.doLock(targets.toTypedArray(), stealLock, message)
        }
    }

    override suspend fun unlock(targets: List<File>, breakLock: Boolean) = withContext(Dispatchers.IO) {
        withClientManager { client ->
            client.wcClient.doUnlock(targets.toTypedArray(), breakLock)
        }
    }

    override suspend fun addToIgnore(file: File) = withContext(Dispatchers.IO) {
        val parent = file.parentFile ?: error("File has no parent directory")
        val existing = getProperties(parent)["svn:ignore"].orEmpty()
        val entries = existing.lines().map { it.trim() }.filter { it.isNotEmpty() }.toMutableSet()
        entries.add(file.name)
        setProperty(parent, "svn:ignore", entries.joinToString("\n"))
    }

    override suspend fun getProperties(target: File): Map<String, String> = withContext(Dispatchers.IO) {
        val map = LinkedHashMap<String, String>()
        withClientManager { client ->
            client.wcClient.doGetProperty(
                target,
                null,
                SVNRevision.WORKING,
                SVNRevision.WORKING,
                KitDepth.EMPTY,
                object : ISVNPropertyHandler {
                    override fun handleProperty(path: File?, property: SVNPropertyData?) {
                        if (property != null) {
                            map[property.name] = SVNPropertyValue.getPropertyAsString(property.value).orEmpty()
                        }
                    }

                    override fun handleProperty(url: SVNURL?, property: SVNPropertyData?) {
                        if (property != null) {
                            map[property.name] = SVNPropertyValue.getPropertyAsString(property.value).orEmpty()
                        }
                    }

                    override fun handleProperty(revision: Long, property: SVNPropertyData?) {
                        if (property != null) {
                            map[property.name] = SVNPropertyValue.getPropertyAsString(property.value).orEmpty()
                        }
                    }
                },
                null
            )
        }
        map
    }

    override suspend fun setProperty(target: File, name: String, value: String?) = withContext(Dispatchers.IO) {
        withClientManager { client ->
            client.wcClient.doSetProperty(
                target,
                name,
                value?.let { SVNPropertyValue.create(it) },
                false,
                KitDepth.EMPTY,
                null,
                null
            )
        }
    }

    override suspend fun export(
        sourceUrlOrPath: String,
        destinationDir: File,
        revision: Long?,
        cancelFlag: AtomicBoolean,
        onEvent: (SvnOperationEvent) -> Unit
    ): Long = withContext(Dispatchers.IO) {
        val rev = revision?.let { SVNRevision.create(it) } ?: SVNRevision.HEAD
        withClientManager(cancelFlag, onEvent) { client ->
            if (isUrl(sourceUrlOrPath)) {
                client.updateClient.doExport(
                    SVNURL.parseURIEncoded(sourceUrlOrPath.trim()),
                    destinationDir,
                    rev,
                    rev,
                    null,
                    true,
                    KitDepth.INFINITY
                )
            } else {
                client.updateClient.doExport(
                    File(sourceUrlOrPath),
                    destinationDir,
                    SVNRevision.WORKING,
                    revision?.let { SVNRevision.create(it) } ?: SVNRevision.WORKING,
                    null,
                    true,
                    KitDepth.INFINITY
                )
            }
        }
    }

    override suspend fun createPatch(target: File, outputFile: File): File = withContext(Dispatchers.IO) {
        val diff = diffWorkingCopy(target)
        outputFile.parentFile?.mkdirs()
        outputFile.writeText(diff.rawDiff, StandardCharsets.UTF_8)
        outputFile
    }

    private fun toWorkingCopyInfo(dir: File, info: org.tmatesoft.svn.core.wc.SVNInfo): WorkingCopyInfo {
        val url = info.url?.toString().orEmpty()
        val root = info.repositoryRootURL?.toString().orEmpty()
        val branch = if (root.isNotEmpty() && url.startsWith(root)) {
            url.removePrefix(root).ifBlank { "/" }
        } else {
            "/"
        }
        return WorkingCopyInfo(
            localPath = dir.canonicalPath,
            repositoryUrl = url,
            repositoryRoot = root,
            relativeBranch = branch,
            revision = info.revision?.number ?: 0L,
            lastAuthor = info.author,
            lastCommittedRev = info.committedRevision?.number ?: 0L
        )
    }

    private fun createEventHandler(
        cancelFlag: AtomicBoolean,
        onEvent: ((SvnOperationEvent) -> Unit)?
    ): ISVNEventHandler = object : ISVNEventHandler {
        override fun handleEvent(event: SVNEvent?, progress: Double) {
            if (event == null || onEvent == null) return
            val action = event.action ?: return
            val (code, label, isConflict) = mapAction(action, event)
            val path = event.file?.path ?: event.url?.toString() ?: ""
            onEvent(
                SvnOperationEvent(
                    actionCode = code,
                    actionLabel = label,
                    path = path,
                    revision = event.revision.takeIf { it >= 0 },
                    isError = event.errorMessage != null,
                    isConflict = isConflict
                )
            )
        }

        override fun checkCancelled() {
            if (cancelFlag.get()) {
                throw SVNCancelException(
                    SVNErrorMessage.create(SVNErrorCode.CANCELLED, "Operation cancelled by user")
                )
            }
        }
    }

    private fun mapAction(action: SVNEventAction, event: SVNEvent): Triple<String, String, Boolean> {
        val isConflicted = event.contentsStatus == SVNStatusType.CONFLICTED ||
            event.propertiesStatus == SVNStatusType.CONFLICTED ||
            action == SVNEventAction.TREE_CONFLICT
        if (isConflicted) return Triple("C", "Conflicted", true)

        return when (action) {
            SVNEventAction.ADD, SVNEventAction.UPDATE_ADD -> Triple("A", "Added", false)
            SVNEventAction.DELETE, SVNEventAction.UPDATE_DELETE -> Triple("D", "Deleted", false)
            SVNEventAction.UPDATE_UPDATE -> {
                if (event.contentsStatus == SVNStatusType.MERGED) Triple("G", "Merged", false)
                else Triple("U", "Updated", false)
            }
            SVNEventAction.UPDATE_REPLACE -> Triple("R", "Replaced", false)
            SVNEventAction.UPDATE_COMPLETED -> Triple("OK", "At revision ${event.revision}", false)
            SVNEventAction.COMMIT_MODIFIED -> Triple("M", "Sending", false)
            SVNEventAction.COMMIT_ADDED -> Triple("A", "Adding", false)
            SVNEventAction.COMMIT_DELETED -> Triple("D", "Deleting", false)
            SVNEventAction.COMMIT_REPLACED -> Triple("R", "Replacing", false)
            SVNEventAction.COMMIT_DELTA_SENT -> Triple(">", "Transmitting file data", false)
            SVNEventAction.COMMIT_COMPLETED -> Triple("OK", "Committed revision ${event.revision}", false)
            SVNEventAction.REVERT -> Triple("RV", "Reverted", false)
            SVNEventAction.LOCKED -> Triple("L", "Locked", false)
            SVNEventAction.UNLOCKED -> Triple("UL", "Unlocked", false)
            SVNEventAction.RESTORE -> Triple("RS", "Restored", false)
            SVNEventAction.SKIP -> Triple("SK", "Skipped", false)
            else -> Triple("•", action.toString(), false)
        }
    }

    private fun isUrl(value: String): Boolean {
        val lower = value.trim().lowercase()
        return lower.startsWith("http://") ||
            lower.startsWith("https://") ||
            lower.startsWith("svn://") ||
            lower.startsWith("svn+ssh://") ||
            lower.startsWith("file://")
    }

    companion object {
        @Volatile
        private var initialized = false

        @Synchronized
        fun ensureInitialized() {
            if (initialized) return
            // Disable desktop JNA, POSIX symlinks, desktop SASL (missing javax.security.sasl on Android),
            // and Kerberos Negotiate (missing org.ietf.jgss on Android) so SVNKit runs 100% cleanly on ART.
            System.setProperty("svnkit.symlinks", "false")
            System.setProperty("svnkit.jna.enabled", "false")
            System.setProperty("svnkit.saslauthenticator.1", "com.droidsvn.app.core.svn.AndroidSvnAuthenticator")
            System.setProperty("svnkit.saslauthenticator.2", "org.tmatesoft.svn.core.internal.io.svn.SVNPlainAuthenticator")
            System.setProperty("svnkit.http.methods", "Basic,Digest,NTLM")
            DAVRepositoryFactory.setup()
            SVNRepositoryFactoryImpl.setup()
            FSRepositoryFactory.setup()
            initialized = true
        }
    }
}

private fun SvnDepth.toKitDepth(): KitDepth = when (this) {
    SvnDepth.INFINITY -> KitDepth.INFINITY
    SvnDepth.IMMEDIATES -> KitDepth.IMMEDIATES
    SvnDepth.FILES -> KitDepth.FILES
    SvnDepth.EMPTY -> KitDepth.EMPTY
}

private fun SVNStatusType?.toAppStatus(contentsFallback: SVNStatusType?): SvnFileStatusType {
    val primary = this ?: contentsFallback ?: return SvnFileStatusType.NORMAL
    return when (primary) {
        SVNStatusType.STATUS_NORMAL, SVNStatusType.STATUS_NONE -> SvnFileStatusType.NORMAL
        SVNStatusType.STATUS_MODIFIED -> SvnFileStatusType.MODIFIED
        SVNStatusType.STATUS_ADDED -> SvnFileStatusType.ADDED
        SVNStatusType.STATUS_DELETED -> SvnFileStatusType.DELETED
        SVNStatusType.STATUS_MISSING -> SvnFileStatusType.MISSING
        SVNStatusType.STATUS_CONFLICTED -> SvnFileStatusType.CONFLICTED
        SVNStatusType.STATUS_UNVERSIONED -> SvnFileStatusType.UNVERSIONED
        SVNStatusType.STATUS_IGNORED -> SvnFileStatusType.IGNORED
        SVNStatusType.STATUS_REPLACED -> SvnFileStatusType.REPLACED
        SVNStatusType.STATUS_OBSTRUCTED -> SvnFileStatusType.OBSTRUCTED
        SVNStatusType.STATUS_EXTERNAL -> SvnFileStatusType.EXTERNAL
        SVNStatusType.STATUS_INCOMPLETE -> SvnFileStatusType.INCOMPLETE
        else -> SvnFileStatusType.NORMAL
    }
}
