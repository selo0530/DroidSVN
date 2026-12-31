package com.droidsvn.app.ui.viewmodel

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.droidsvn.app.AppContainer
import com.droidsvn.app.BuildConfig
import com.droidsvn.app.core.svn.CredentialsResponse
import com.droidsvn.app.core.svn.SslDecision
import com.droidsvn.app.core.svn.SvnErrorClassifier
import com.droidsvn.app.core.update.AppReleaseInfo
import com.droidsvn.app.core.update.UpdateCheckResult
import com.droidsvn.app.core.update.UpdateInstallBus
import com.droidsvn.app.core.update.UpdateInstallState
import com.droidsvn.app.model.ActivityRecord
import com.droidsvn.app.model.AppSettings
import com.droidsvn.app.model.ConflictResolutionChoice
import com.droidsvn.app.model.SavedCredentialSummary
import com.droidsvn.app.model.StorageLocation
import com.droidsvn.app.model.SvnBlameLine
import com.droidsvn.app.model.SvnDepth
import com.droidsvn.app.model.SvnDiffResult
import com.droidsvn.app.model.SvnFileStatusType
import com.droidsvn.app.model.SvnLogEntry
import com.droidsvn.app.model.SvnOperationEvent
import com.droidsvn.app.model.SvnRepoEntry
import com.droidsvn.app.model.SvnStatusItem
import com.droidsvn.app.model.TrustedCertificateSummary
import com.droidsvn.app.model.WorkingCopy
import com.droidsvn.app.model.WorkingCopySummary
import com.droidsvn.app.ui.components.ActiveOperationState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.tmatesoft.svn.core.io.SVNRepositoryFactory
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

enum class ExplorerFilter(val label: String) {
    ALL("All"),
    CHANGED("Changed"),
    CONFLICTED("Conflicted"),
    UNVERSIONED("Unversioned"),
    IGNORED("Ignored")
}

data class ExplorerUiState(
    val workingCopy: WorkingCopy? = null,
    val currentSubPath: String = "",
    val allItems: List<SvnStatusItem> = emptyList(),
    val isLoading: Boolean = false,
    val filter: ExplorerFilter = ExplorerFilter.ALL,
    val searchQuery: String = "",
    val showIgnored: Boolean = false,
    val checkRemoteStatus: Boolean = false,
    val error: String? = null
) {
    fun visibleEntries(): List<SvnStatusItem> {
        val query = searchQuery.trim().lowercase()
        val scoped = if (query.isNotEmpty() || filter != ExplorerFilter.ALL) {
            allItems.filter { item ->
                val matchesScope = currentSubPath.isEmpty() ||
                    item.relativePath.startsWith("$currentSubPath/")
                val matchesQuery = query.isEmpty() ||
                    item.name.lowercase().contains(query) ||
                    item.relativePath.lowercase().contains(query)
                val matchesFilter = when (filter) {
                    ExplorerFilter.ALL -> true
                    ExplorerFilter.CHANGED -> item.effectiveStatus.isActionableChange
                    ExplorerFilter.CONFLICTED -> item.effectiveStatus == SvnFileStatusType.CONFLICTED
                    ExplorerFilter.UNVERSIONED -> item.effectiveStatus == SvnFileStatusType.UNVERSIONED
                    ExplorerFilter.IGNORED -> item.effectiveStatus == SvnFileStatusType.IGNORED
                }
                matchesScope && matchesQuery && matchesFilter
            }
        } else {
            // Direct children of currentSubPath (Explorer folder navigation)
            val prefix = if (currentSubPath.isEmpty()) "" else "$currentSubPath/"
            val byDirectName = LinkedHashMap<String, SvnStatusItem>()
            allItems.forEach { item ->
                if (prefix.isNotEmpty() && !item.relativePath.startsWith(prefix)) return@forEach
                val remainder = item.relativePath.removePrefix(prefix)
                if (remainder.isEmpty()) return@forEach
                if (!remainder.contains('/')) {
                    byDirectName[remainder] = item
                }
            }
            // Bubble up worst descendant status onto folder rows (TortoiseSVN recursive folder overlay!)
            byDirectName.values.map { item ->
                if (!item.isDirectory) return@map item
                val dirPrefix = item.relativePath + "/"
                val children = allItems.filter { it.relativePath.startsWith(dirPrefix) }
                val worstStatus = when {
                    children.any { it.effectiveStatus == SvnFileStatusType.CONFLICTED } -> SvnFileStatusType.CONFLICTED
                    children.any { it.effectiveStatus.isActionableChange } -> SvnFileStatusType.MODIFIED
                    else -> item.effectiveStatus
                }
                if (worstStatus != item.effectiveStatus) {
                    item.copy(textStatus = worstStatus, hasConflict = worstStatus == SvnFileStatusType.CONFLICTED)
                } else {
                    item
                }
            }
        }
        return scoped.sortedWith(
            compareByDescending<SvnStatusItem> { it.isDirectory }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
        )
    }
}

data class DiffUiState(
    val title: String = "Diff",
    val subtitle: String = "",
    val isLoading: Boolean = false,
    val result: SvnDiffResult? = null,
    val error: String? = null
)

data class LogUiState(
    val title: String = "Revision Log",
    val targetOrUrl: String = "",
    val workingCopyPath: String? = null,
    val repositoryRoot: String? = null,
    val isLoading: Boolean = false,
    val entries: List<SvnLogEntry> = emptyList(),
    val searchQuery: String = "",
    val error: String? = null
)

data class BlameUiState(
    val title: String = "Blame",
    val targetOrUrl: String = "",
    val isLoading: Boolean = false,
    val lines: List<SvnBlameLine> = emptyList(),
    val error: String? = null
)

data class ConflictUiState(
    val item: SvnStatusItem? = null,
    val workingContent: String = "",
    val mineContent: String = "",
    val theirsContent: String = "",
    val baseContent: String = "",
    val isLoading: Boolean = false,
    val error: String? = null
)

data class RepoBrowserUiState(
    val currentUrl: String = "",
    val entries: List<SvnRepoEntry> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val previewTitle: String? = null,
    val previewContent: String? = null
)

data class EditorTab(
    val filePath: String,
    val relativePath: String,
    val fileName: String,
    val content: String,
    val savedContent: String,
    val isBinaryOrLarge: Boolean = false
) {
    val isDirty: Boolean
        get() = !isBinaryOrLarge && content != savedContent
}

data class WorkspaceTreeNode(
    val path: String,
    val relativePath: String,
    val name: String,
    val isDirectory: Boolean,
    val depth: Int,
    val status: SvnFileStatusType = SvnFileStatusType.NORMAL,
    val isExpanded: Boolean = false
)

data class WorkspaceEditorUiState(
    val workingCopy: WorkingCopy? = null,
    val isSidebarVisible: Boolean = true,
    val sidebarSearch: String = "",
    val expandedFolderPaths: Set<String> = emptySet(),
    val visibleTreeNodes: List<WorkspaceTreeNode> = emptyList(),
    val openTabs: List<EditorTab> = emptyList(),
    val activeTabPath: String? = null,
    val wordWrap: Boolean = false
) {
    val activeTab: EditorTab?
        get() = openTabs.firstOrNull { it.filePath == activeTabPath } ?: openTabs.firstOrNull()

    val hasUnsavedChanges: Boolean
        get() = openTabs.any { it.isDirty }
}

data class AppUpdateUiState(
    val currentVersionName: String = BuildConfig.VERSION_NAME,
    val currentVersionCode: Int = BuildConfig.VERSION_CODE,
    val isChecking: Boolean = false,
    val isDownloading: Boolean = false,
    val isInstalling: Boolean = false,
    val awaitingInstallConfirmation: Boolean = false,
    val pendingConfirmIntent: Intent? = null,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val availableRelease: AppReleaseInfo? = null,
    val downloadedApkFile: File? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val showUpdateDialog: Boolean = false,
    val lastCheckedAt: Long? = null
)

class DroidSvnViewModel(private val container: AppContainer) : ViewModel() {

    private val engine = container.svnEngine
    private val repository = container.repository
    val storageManager = container.storageManager
    val updateManager = container.updateManager
    private val credentialStore = container.credentialStore
    private val authPromptBroker = container.authPromptBroker

    val workingCopies = repository.workingCopies
    val bookmarks = repository.bookmarks
    val recentCommitMessages = repository.recentCommitMessages
    val activities = repository.activities
    val settings = repository.settings
    val pendingAuthPrompt = authPromptBroker.pendingPrompt

    private val _activeOperation = MutableStateFlow<ActiveOperationState?>(null)
    val activeOperation: StateFlow<ActiveOperationState?> = _activeOperation.asStateFlow()
    private var currentCancelFlag: AtomicBoolean? = null

    private val _explorerState = MutableStateFlow(ExplorerUiState())
    val explorerState: StateFlow<ExplorerUiState> = _explorerState.asStateFlow()

    private val _diffState = MutableStateFlow(DiffUiState())
    val diffState: StateFlow<DiffUiState> = _diffState.asStateFlow()

    private val _logState = MutableStateFlow(LogUiState())
    val logState: StateFlow<LogUiState> = _logState.asStateFlow()

    private val _blameState = MutableStateFlow(BlameUiState())
    val blameState: StateFlow<BlameUiState> = _blameState.asStateFlow()

    private val _conflictState = MutableStateFlow(ConflictUiState())
    val conflictState: StateFlow<ConflictUiState> = _conflictState.asStateFlow()

    private val _repoBrowserState = MutableStateFlow(RepoBrowserUiState())
    val repoBrowserState: StateFlow<RepoBrowserUiState> = _repoBrowserState.asStateFlow()

    private val _workspaceEditorState = MutableStateFlow(WorkspaceEditorUiState())
    val workspaceEditorState: StateFlow<WorkspaceEditorUiState> = _workspaceEditorState.asStateFlow()

    private val _appUpdateState = MutableStateFlow(AppUpdateUiState())
    val appUpdateState: StateFlow<AppUpdateUiState> = _appUpdateState.asStateFlow()
    private var updateDownloadCancelFlag: AtomicBoolean? = null

    private val _savedCredentials = MutableStateFlow<List<SavedCredentialSummary>>(emptyList())
    val savedCredentials: StateFlow<List<SavedCredentialSummary>> = _savedCredentials.asStateFlow()

    private val _trustedCertificates = MutableStateFlow<List<TrustedCertificateSummary>>(emptyList())
    val trustedCertificates: StateFlow<List<TrustedCertificateSummary>> = _trustedCertificates.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    init {
        refreshSecurityLists()
        val upgradedMsg = updateManager.consumePostUpdateMessage(BuildConfig.VERSION_NAME)
        if (upgradedMsg != null) {
            _appUpdateState.update {
                it.copy(
                    statusMessage = upgradedMsg,
                    availableRelease = null,
                    showUpdateDialog = false
                )
            }
            emitMessage(upgradedMsg)
        } else {
            updateManager.cleanupAfterUpdate()
        }
        viewModelScope.launch {
            UpdateInstallBus.state.collect { installState ->
                when (installState) {
                    is UpdateInstallState.Idle -> {
                        _appUpdateState.update {
                            it.copy(
                                isInstalling = false,
                                awaitingInstallConfirmation = false,
                                pendingConfirmIntent = null
                            )
                        }
                    }
                    is UpdateInstallState.Installing -> {
                        _appUpdateState.update {
                            it.copy(
                                isInstalling = true,
                                awaitingInstallConfirmation = false,
                                pendingConfirmIntent = null,
                                errorMessage = null,
                                statusMessage = "자동 설치 진행 중..."
                            )
                        }
                    }
                    is UpdateInstallState.AwaitingConfirmation -> {
                        _appUpdateState.update {
                            it.copy(
                                isInstalling = true,
                                awaitingInstallConfirmation = true,
                                pendingConfirmIntent = installState.confirmIntent,
                                errorMessage = null,
                                statusMessage = "설치 확인 대기 중..."
                            )
                        }
                    }
                    is UpdateInstallState.Failed -> {
                        _appUpdateState.update {
                            it.copy(
                                isInstalling = false,
                                awaitingInstallConfirmation = false,
                                pendingConfirmIntent = null,
                                errorMessage = installState.message
                            )
                        }
                    }
                }
            }
        }
        if (settings.value.autoCheckUpdates) {
            checkForAppUpdate(silent = true)
        }
    }

    fun checkForAppUpdate(silent: Boolean = false) {
        if (_appUpdateState.value.isChecking || _appUpdateState.value.isDownloading || _appUpdateState.value.isInstalling) return
        viewModelScope.launch {
            _appUpdateState.update {
                it.copy(
                    isChecking = true,
                    errorMessage = null,
                    statusMessage = if (silent) it.statusMessage else "새 버전 확인 중..."
                )
            }
            val result = updateManager.checkForUpdate(
                currentVersionName = BuildConfig.VERSION_NAME,
                currentVersionCode = BuildConfig.VERSION_CODE,
                repoSlug = settings.value.updateRepoSlug
            )
            val now = System.currentTimeMillis()
            when (result) {
                is UpdateCheckResult.UpdateAvailable -> {
                    _appUpdateState.update {
                        it.copy(
                            isChecking = false,
                            availableRelease = result.release,
                            downloadedApkFile = null,
                            statusMessage = "새 버전 ${result.release.tagName} 사용 가능",
                            errorMessage = null,
                            showUpdateDialog = !silent,
                            lastCheckedAt = now
                        )
                    }
                    if (!silent) {
                        emitMessage("새 버전 ${result.release.tagName}이 출시되었습니다.")
                    }
                }
                is UpdateCheckResult.UpToDate -> {
                    _appUpdateState.update {
                        it.copy(
                            isChecking = false,
                            availableRelease = null,
                            statusMessage = "최신 버전입니다 (v${result.currentVersion})",
                            errorMessage = null,
                            lastCheckedAt = now
                        )
                    }
                    if (!silent) {
                        emitMessage("현재 최신 버전(v${result.currentVersion})을 사용 중입니다.")
                    }
                }
                is UpdateCheckResult.Error -> {
                    _appUpdateState.update {
                        it.copy(
                            isChecking = false,
                            statusMessage = if (silent) it.statusMessage else "업데이트 확인 실패",
                            errorMessage = if (silent) null else result.message,
                            lastCheckedAt = now
                        )
                    }
                    if (!silent) {
                        emitMessage("업데이트 확인 실패: ${result.message}")
                    }
                }
            }
        }
    }

    fun openUpdateDialog() {
        if (_appUpdateState.value.availableRelease != null) {
            _appUpdateState.update { it.copy(showUpdateDialog = true, errorMessage = null) }
        }
    }

    fun dismissUpdateDialog() {
        val st = _appUpdateState.value
        if (!st.isDownloading && !st.isInstalling) {
            _appUpdateState.update { it.copy(showUpdateDialog = false) }
        }
    }

    fun downloadUpdateApk(onReadyToInstall: (File) -> Unit) {
        val release = _appUpdateState.value.availableRelease ?: return
        if (_appUpdateState.value.isDownloading || _appUpdateState.value.isInstalling) return
        val cancelFlag = AtomicBoolean(false)
        updateDownloadCancelFlag = cancelFlag
        viewModelScope.launch {
            _appUpdateState.update {
                it.copy(
                    isDownloading = true,
                    downloadedBytes = 0L,
                    totalBytes = release.apkSizeBytes,
                    errorMessage = null
                )
            }
            try {
                val apkFile = updateManager.downloadApk(
                    release = release,
                    currentVersionName = BuildConfig.VERSION_NAME,
                    cancelFlag = cancelFlag,
                    onProgress = { dl, total ->
                        _appUpdateState.update {
                            it.copy(downloadedBytes = dl, totalBytes = total)
                        }
                    }
                )
                _appUpdateState.update {
                    it.copy(
                        isDownloading = false,
                        downloadedApkFile = apkFile,
                        statusMessage = "${release.tagName} 다운로드 완료"
                    )
                }
                onReadyToInstall(apkFile)
            } catch (e: Exception) {
                _appUpdateState.update {
                    it.copy(
                        isDownloading = false,
                        errorMessage = e.message ?: "APK 다운로드 실패"
                    )
                }
            } finally {
                updateDownloadCancelFlag = null
            }
        }
    }

    fun installDownloadedApk(apkFile: File, resultActivityClass: Class<*>) {
        if (_appUpdateState.value.isInstalling) return
        val expectedVersion = _appUpdateState.value.availableRelease?.versionName
        viewModelScope.launch {
            _appUpdateState.update {
                it.copy(
                    isInstalling = true,
                    awaitingInstallConfirmation = false,
                    errorMessage = null,
                    statusMessage = "APK 검증 및 자동 설치 준비 중..."
                )
            }
            try {
                updateManager.installApkWithSession(
                    apkFile = apkFile,
                    currentVersionName = BuildConfig.VERSION_NAME,
                    expectedVersionName = expectedVersion,
                    resultActivityClass = resultActivityClass
                )
            } catch (e: Exception) {
                _appUpdateState.update {
                    it.copy(
                        isInstalling = false,
                        awaitingInstallConfirmation = false,
                        errorMessage = e.message ?: "자동 설치를 시작하지 못했습니다."
                    )
                }
            }
        }
    }

    fun cancelUpdateDownload() {
        updateDownloadCancelFlag?.set(true)
    }

    fun emitMessage(message: String) {
        _snackbarMessages.tryEmit(message)
    }

    fun submitCredentials(response: CredentialsResponse?) {
        authPromptBroker.submitCredentials(response)
        refreshSecurityLists()
    }

    fun submitSslDecision(decision: SslDecision) {
        authPromptBroker.submitSslDecision(decision)
        refreshSecurityLists()
    }

    fun refreshSecurityLists() {
        _savedCredentials.value = credentialStore.listCredentials()
        _trustedCertificates.value = credentialStore.listTrustedCertificates()
    }

    fun removeCredential(realm: String) {
        credentialStore.removeCredential(realm)
        refreshSecurityLists()
        emitMessage("Removed saved credential for $realm")
    }

    fun removeTrustedCertificate(realm: String) {
        credentialStore.removeTrustedCertificate(realm)
        refreshSecurityLists()
        emitMessage("Removed trusted certificate for $realm")
    }

    fun clearAllCredentials() {
        credentialStore.clearAll()
        refreshSecurityLists()
        emitMessage("Cleared all stored credentials and certificates")
    }

    private var pendingCleanupRecoveryAction: (() -> Unit)? = null

    fun cancelActiveOperation() {
        currentCancelFlag?.set(true)
    }

    fun dismissActiveOperation() {
        if (_activeOperation.value?.isRunning == false) {
            pendingCleanupRecoveryAction = null
            _activeOperation.value = null
        }
    }

    fun triggerCleanupAndResume() {
        val action = pendingCleanupRecoveryAction ?: return
        pendingCleanupRecoveryAction = null
        action()
    }

    private fun runTrackedOperation(
        title: String,
        subtitle: String,
        targetName: String,
        onSuccessRefreshWcId: String? = null,
        cleanupRootDir: File? = null,
        cleanupRecoveryLabel: String? = null,
        customCleanupAndResume: ((cleanupDir: File) -> Unit)? = null,
        block: suspend (AtomicBoolean, (SvnOperationEvent) -> Unit) -> String
    ) {
        val cancelFlag = AtomicBoolean(false)
        currentCancelFlag = cancelFlag
        pendingCleanupRecoveryAction = null
        val startedAt = System.currentTimeMillis()
        val collectedEvents = mutableListOf<SvnOperationEvent>()

        _activeOperation.value = ActiveOperationState(
            title = title,
            subtitle = subtitle,
            isRunning = true,
            events = emptyList()
        )

        viewModelScope.launch {
            val emitEvent: (SvnOperationEvent) -> Unit = { event ->
                synchronized(collectedEvents) {
                    collectedEvents.add(event)
                    val copy = collectedEvents.toList()
                    _activeOperation.update { it?.copy(events = copy) }
                }
            }

            try {
                val summary = block(cancelFlag, emitEvent)
                val finalEvents = synchronized(collectedEvents) { collectedEvents.toList() }
                _activeOperation.update {
                    it?.copy(
                        isRunning = false,
                        events = finalEvents,
                        resultSummary = summary,
                        cleanupRecoveryLabel = null
                    )
                }
                repository.recordActivity(
                    ActivityRecord(
                        id = UUID.randomUUID().toString(),
                        operationName = title,
                        targetName = targetName,
                        startedAt = startedAt,
                        completedAt = System.currentTimeMillis(),
                        success = true,
                        summary = summary,
                        events = finalEvents.takeLast(80)
                    )
                )
                onSuccessRefreshWcId?.let { refreshWorkingCopyById(it) }
            } catch (e: Throwable) {
                val msg = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
                val needsCleanup = cleanupRootDir != null && SvnErrorClassifier.isCleanupRequired(e)
                val recoveryDir = if (needsCleanup) {
                    SvnErrorClassifier.extractCleanupDirectory(e, cleanupRootDir!!)
                } else null

                if (needsCleanup && recoveryDir != null) {
                    pendingCleanupRecoveryAction = {
                        if (customCleanupAndResume != null) {
                            customCleanupAndResume(recoveryDir)
                        } else {
                            runTrackedOperation(
                                title = "$title (Cleanup & Retry)",
                                subtitle = subtitle,
                                targetName = targetName,
                                onSuccessRefreshWcId = onSuccessRefreshWcId,
                                cleanupRootDir = recoveryDir,
                                cleanupRecoveryLabel = cleanupRecoveryLabel ?: "Cleanup 후 재시도"
                            ) { cf, onEv ->
                                onEv(
                                    SvnOperationEvent(
                                        actionCode = "CLN",
                                        actionLabel = "Cleanup",
                                        path = recoveryDir.absolutePath
                                    )
                                )
                                engine.cleanup(recoveryDir, cancelFlag = cf, onEvent = onEv)
                                block(cf, onEv)
                            }
                        }
                    }
                }

                val finalEvents = synchronized(collectedEvents) {
                    collectedEvents.add(
                        SvnOperationEvent(
                            actionCode = "ERR",
                            actionLabel = "Error",
                            path = msg,
                            isError = true
                        )
                    )
                    collectedEvents.toList()
                }
                _activeOperation.update {
                    it?.copy(
                        isRunning = false,
                        events = finalEvents,
                        errorMessage = msg,
                        cleanupRecoveryLabel = if (needsCleanup) (cleanupRecoveryLabel ?: "Cleanup 후 재시도") else null
                    )
                }
                repository.recordActivity(
                    ActivityRecord(
                        id = UUID.randomUUID().toString(),
                        operationName = title,
                        targetName = targetName,
                        startedAt = startedAt,
                        completedAt = System.currentTimeMillis(),
                        success = false,
                        summary = msg,
                        events = finalEvents.takeLast(80)
                    )
                )
            } finally {
                currentCancelFlag = null
                refreshSecurityLists()
            }
        }
    }

    // --- Working Copy Lifecycle ---

    fun checkoutRepository(
        url: String,
        folderName: String,
        storageLocation: StorageLocation,
        revision: Long?,
        depth: SvnDepth,
        customSharedPath: String? = null
    ) {
        val cleanUrl = url.trim()
        val derivedName = folderName.trim().ifBlank {
            cleanUrl.trimEnd('/').substringAfterLast('/').ifBlank { "svn_project" }
        }
        val destDir = if (!customSharedPath.isNullOrBlank() && storageLocation == StorageLocation.SHARED_PUBLIC) {
            File(customSharedPath.trim(), derivedName)
        } else {
            storageManager.resolveCheckoutDestination(
                folderName = derivedName,
                storageLocation = storageLocation,
                sharedBasePath = settings.value.sharedStorageBasePath
            )
        }

        fun launchCleanupAndResumeCheckout(resumeDir: File) {
            runTrackedOperation(
                title = "Cleanup & 이어서 체크아웃",
                subtitle = cleanUrl,
                targetName = derivedName,
                cleanupRootDir = resumeDir,
                cleanupRecoveryLabel = "Cleanup 후 이어서 받기",
                customCleanupAndResume = { dir -> launchCleanupAndResumeCheckout(dir) }
            ) { cancelFlag, onEvent ->
                val info = engine.cleanupAndResumeCheckout(
                    url = cleanUrl,
                    destinationDir = resumeDir,
                    revision = revision,
                    depth = depth,
                    cancelFlag = cancelFlag,
                    onEvent = onEvent
                )
                val wc = WorkingCopy(
                    id = UUID.randomUUID().toString(),
                    name = derivedName,
                    localPath = info.localPath,
                    repositoryUrl = info.repositoryUrl,
                    repositoryRoot = info.repositoryRoot,
                    relativeBranch = info.relativeBranch,
                    revision = info.revision,
                    storageLocation = storageLocation
                )
                repository.upsertWorkingCopy(wc)
                repository.addBookmark(derivedName, cleanUrl)
                "Cleanup 후 이어받기 완료 (r${info.revision}) • ${resumeDir.name}"
            }
        }

        runTrackedOperation(
            title = "SVN Checkout",
            subtitle = cleanUrl,
            targetName = derivedName,
            cleanupRootDir = destDir,
            cleanupRecoveryLabel = "Cleanup 후 이어서 받기",
            customCleanupAndResume = { dir -> launchCleanupAndResumeCheckout(dir) }
        ) { cancelFlag, onEvent ->
            val info = engine.checkout(
                url = cleanUrl,
                destinationDir = destDir,
                revision = revision,
                depth = depth,
                cancelFlag = cancelFlag,
                onEvent = onEvent
            )
            val wc = WorkingCopy(
                id = UUID.randomUUID().toString(),
                name = derivedName,
                localPath = info.localPath,
                repositoryUrl = info.repositoryUrl,
                repositoryRoot = info.repositoryRoot,
                relativeBranch = info.relativeBranch,
                revision = info.revision,
                storageLocation = storageLocation
            )
            repository.upsertWorkingCopy(wc)
            repository.addBookmark(derivedName, cleanUrl)
            "Checked out revision r${info.revision} to ${destDir.name}"
        }
    }

    fun importExistingWorkingCopy(path: String, displayName: String? = null) {
        viewModelScope.launch {
            val dir = File(path.trim())
            if (!storageManager.isValidWorkingCopyDir(dir)) {
                emitMessage("No .svn metadata found in ${dir.path}")
                return@launch
            }
            try {
                var cleanedUp = false
                val info = try {
                    engine.inspectWorkingCopy(dir)
                } catch (e: Throwable) {
                    if (SvnErrorClassifier.isCleanupRequired(e)) {
                        engine.cleanup(dir)
                        cleanedUp = true
                        engine.inspectWorkingCopy(dir)
                    } else {
                        throw e
                    }
                }
                val items = engine.status(dir)
                val summary = computeSummary(items)
                val wc = WorkingCopy(
                    id = UUID.randomUUID().toString(),
                    name = displayName?.takeIf { it.isNotBlank() } ?: dir.name,
                    localPath = info.localPath,
                    repositoryUrl = info.repositoryUrl,
                    repositoryRoot = info.repositoryRoot,
                    relativeBranch = info.relativeBranch,
                    revision = info.revision,
                    storageLocation = storageManager.detectStorageLocation(info.localPath),
                    summary = summary
                )
                repository.upsertWorkingCopy(wc)
                emitMessage(
                    if (cleanedUp) "Cleanup 완료 후 '${wc.name}' (r${wc.revision}) 열기 성공"
                    else "Opened working copy '${wc.name}' (r${wc.revision})"
                )
            } catch (e: Exception) {
                emitMessage("Failed to open working copy: ${e.message}")
            }
        }
    }

    /**
     * Creates a real local Subversion (FSFS) demo repository with trunk/branches/tags + commits
     * and checks it out so users can immediately explore all TortoiseSVN features offline.
     */
    fun createLocalDemoSandbox() {
        runTrackedOperation(
            title = "Create Local Demo Repo",
            subtitle = "Initializing FSFS Subversion repo + Working Copy",
            targetName = "DroidSVN-Demo"
        ) { cancelFlag, onEvent ->
            val sandboxBase = File(storageManager.appPrivateWorkingCopiesDir().parentFile, "demo_repos")
            val stamp = System.currentTimeMillis() % 10000
            val repoDir = File(sandboxBase, "demo-svn-repo-$stamp")
            val wcDir = storageManager.resolveCheckoutDestination(
                folderName = "DroidSVN-Demo-$stamp",
                storageLocation = StorageLocation.APP_PRIVATE,
                sharedBasePath = settings.value.sharedStorageBasePath
            )
            withContext(Dispatchers.IO) {
                repoDir.mkdirs()
                val repoUrl = SVNRepositoryFactory.createLocalRepository(repoDir, true, false)
                val rootUrl = repoUrl.toString()
                engine.remoteMkdir("$rootUrl/trunk", "Initialize trunk")
                engine.remoteMkdir("$rootUrl/branches", "Initialize branches")
                engine.remoteMkdir("$rootUrl/tags", "Initialize tags")

                val info = engine.checkout("$rootUrl/trunk", wcDir, cancelFlag = cancelFlag, onEvent = onEvent)

                // Seed starter project files and commit r4
                val readme = File(wcDir, "README.md").apply {
                    writeText(
                        "# DroidSVN Demo Repository\n\n" +
                            "Welcome to DroidSVN! Try modifying files, viewing Unified Diffs,\n" +
                            "inspecting Revision Log, running Blame, or creating a Branch/Tag.\n"
                    )
                }
                val srcDir = File(wcDir, "src").apply { mkdirs() }
                val mainKt = File(srcDir, "Main.kt").apply {
                    writeText(
                        "package demo\n\n" +
                            "fun main() {\n" +
                            "    println(\"Hello from DroidSVN!\")\n" +
                            "}\n"
                    )
                }
                engine.add(listOf(readme, srcDir, mainKt), recursive = true, onEvent = onEvent)
                val c1 = engine.commit(listOf(wcDir), "Initial commit: add README and Main.kt", onEvent = onEvent)

                // Make a second commit so Log & Blame have rich history
                mainKt.writeText(
                    "package demo\n\n" +
                        "fun greet(name: String) = \"Hello, \$name from DroidSVN!\"\n\n" +
                        "fun main() {\n" +
                        "    println(greet(\"Android\"))\n" +
                        "}\n"
                )
                val c2 = engine.commit(listOf(mainKt), "Refactor greeting helper in Main.kt", onEvent = onEvent)

                // Leave one modified file + one unversioned file to showcase TortoiseSVN overlay badges!
                readme.appendText("\n- Local edit ready for Diff & Commit preview!\n")
                File(wcDir, "TODO.txt").writeText("Try long-pressing any item for the TortoiseSVN menu.\n")

                val items = engine.status(wcDir)
                val wc = WorkingCopy(
                    id = UUID.randomUUID().toString(),
                    name = wcDir.name,
                    localPath = info.localPath,
                    repositoryUrl = "$rootUrl/trunk",
                    repositoryRoot = rootUrl,
                    relativeBranch = "/trunk",
                    revision = c2.newRevision.takeIf { it > 0 } ?: c1.newRevision,
                    storageLocation = StorageLocation.APP_PRIVATE,
                    summary = computeSummary(items)
                )
                repository.upsertWorkingCopy(wc)
                repository.addBookmark("Demo Local Repo", rootUrl)
            }
            "Local demo repository ready! Tap to explore TortoiseSVN badges & actions."
        }
    }

    fun removeWorkingCopy(wc: WorkingCopy, deleteFiles: Boolean) {
        viewModelScope.launch {
            repository.removeWorkingCopy(wc.id, deleteFiles)
            if (_explorerState.value.workingCopy?.id == wc.id) {
                _explorerState.value = ExplorerUiState()
            }
            emitMessage(if (deleteFiles) "Deleted '${wc.name}' from disk" else "Removed '${wc.name}' from list")
        }
    }

    fun refreshAllWorkingCopies() {
        viewModelScope.launch {
            workingCopies.value.forEach { wc ->
                refreshWorkingCopyById(wc.id)
            }
        }
    }

    fun refreshWorkingCopyById(id: String) {
        viewModelScope.launch {
            val wc = workingCopies.value.firstOrNull { it.id == id } ?: return@launch
            val dir = File(wc.localPath)
            if (!dir.exists()) return@launch
            runCatching {
                val info = engine.inspectWorkingCopy(dir)
                val items = engine.status(dir, includeIgnored = _explorerState.value.showIgnored)
                val summary = computeSummary(items)
                repository.updateWorkingCopyMeta(
                    id = wc.id,
                    revision = info.revision,
                    repositoryUrl = info.repositoryUrl,
                    relativeBranch = info.relativeBranch,
                    summary = summary
                )
                if (_explorerState.value.workingCopy?.id == wc.id) {
                    val updatedWc = workingCopies.value.firstOrNull { it.id == wc.id } ?: wc
                    _explorerState.update {
                        it.copy(
                            workingCopy = updatedWc,
                            allItems = items,
                            isLoading = false,
                            error = null
                        )
                    }
                }
            }
        }
    }

    // --- Explorer Operations ---

    fun openWorkingCopy(wcId: String) {
        val wc = workingCopies.value.firstOrNull { it.id == wcId } ?: return
        _explorerState.value = ExplorerUiState(workingCopy = wc, isLoading = true)
        refreshExplorer()
    }

    fun refreshExplorer(checkRemote: Boolean = _explorerState.value.checkRemoteStatus) {
        val wc = _explorerState.value.workingCopy ?: return
        viewModelScope.launch {
            _explorerState.update { it.copy(isLoading = true, error = null, checkRemoteStatus = checkRemote) }
            try {
                val dir = File(wc.localPath)
                val info = engine.inspectWorkingCopy(dir)
                val items = engine.status(
                    target = dir,
                    includeIgnored = _explorerState.value.showIgnored,
                    checkRemote = checkRemote
                )
                val summary = computeSummary(items)
                repository.updateWorkingCopyMeta(
                    id = wc.id,
                    revision = info.revision,
                    repositoryUrl = info.repositoryUrl,
                    relativeBranch = info.relativeBranch,
                    summary = summary
                )
                val updatedWc = workingCopies.value.firstOrNull { it.id == wc.id } ?: wc
                _explorerState.update {
                    it.copy(
                        workingCopy = updatedWc,
                        allItems = items,
                        isLoading = false,
                        error = null
                    )
                }
            } catch (e: Exception) {
                _explorerState.update {
                    it.copy(isLoading = false, error = e.message ?: "Failed to read working copy status")
                }
            }
        }
    }

    fun navigateToSubPath(subPath: String) {
        _explorerState.update { it.copy(currentSubPath = subPath.trim('/')) }
    }

    fun setExplorerFilter(filter: ExplorerFilter) {
        val includeIgnored = filter == ExplorerFilter.IGNORED
        val needReload = includeIgnored != _explorerState.value.showIgnored
        _explorerState.update { it.copy(filter = filter, showIgnored = includeIgnored) }
        if (needReload) refreshExplorer()
    }

    fun setExplorerSearch(query: String) {
        _explorerState.update { it.copy(searchQuery = query) }
    }

    fun updateTarget(wc: WorkingCopy, targetFile: File = File(wc.localPath), revision: Long? = null) {
        runTrackedOperation(
            title = "SVN Update",
            subtitle = targetFile.name,
            targetName = targetFile.name,
            onSuccessRefreshWcId = wc.id,
            cleanupRootDir = File(wc.localPath),
            cleanupRecoveryLabel = "Cleanup 후 이어서 업데이트"
        ) { cancelFlag, onEvent ->
            val rev = engine.update(targetFile, revision = revision, cancelFlag = cancelFlag, onEvent = onEvent)
            "Updated to revision r$rev"
        }
    }

    fun cleanupAndUpdateWorkingCopy(wc: WorkingCopy) {
        val wcDir = File(wc.localPath)
        runTrackedOperation(
            title = "Cleanup & SVN Update",
            subtitle = wc.name,
            targetName = wc.name,
            onSuccessRefreshWcId = wc.id,
            cleanupRootDir = wcDir,
            cleanupRecoveryLabel = "Cleanup 후 이어서 업데이트"
        ) { cancelFlag, onEvent ->
            onEvent(SvnOperationEvent(actionCode = "CLN", actionLabel = "Cleanup", path = wcDir.absolutePath))
            engine.cleanup(wcDir, cancelFlag = cancelFlag, onEvent = onEvent)
            val rev = engine.update(wcDir, cancelFlag = cancelFlag, onEvent = onEvent)
            "Cleanup 후 업데이트 완료 (r$rev)"
        }
    }

    fun commitTargets(
        wc: WorkingCopy,
        targets: List<File>,
        message: String,
        keepLocks: Boolean
    ) {
        runTrackedOperation(
            title = "SVN Commit",
            subtitle = "${targets.size} item(s) • ${wc.name}",
            targetName = wc.name,
            onSuccessRefreshWcId = wc.id,
            cleanupRootDir = File(wc.localPath),
            cleanupRecoveryLabel = "Cleanup 후 재시도"
        ) { cancelFlag, onEvent ->
            // Auto-add any selected unversioned items before committing (just like TortoiseSVN!)
            val statusByPath = _explorerState.value.allItems.associateBy { it.path }
            val unversioned = targets.filter {
                statusByPath[it.canonicalPath]?.effectiveStatus == SvnFileStatusType.UNVERSIONED
            }
            if (unversioned.isNotEmpty()) {
                engine.add(unversioned, recursive = true, cancelFlag = cancelFlag, onEvent = onEvent)
            }
            val result = engine.commit(
                targets = targets,
                message = message,
                keepLocks = keepLocks,
                cancelFlag = cancelFlag,
                onEvent = onEvent
            )
            repository.recordCommitMessage(message)
            if (result.isEmpty) {
                "Nothing to commit (working copy clean)"
            } else {
                "Committed revision r${result.newRevision}"
            }
        }
    }

    fun revertTargets(wc: WorkingCopy, targets: List<File>, recursive: Boolean = true) {
        runTrackedOperation(
            title = "SVN Revert",
            subtitle = targets.joinToString(", ") { it.name },
            targetName = wc.name,
            onSuccessRefreshWcId = wc.id,
            cleanupRootDir = File(wc.localPath),
            cleanupRecoveryLabel = "Cleanup 후 재시도"
        ) { cancelFlag, onEvent ->
            engine.revert(targets, recursive = recursive, cancelFlag = cancelFlag, onEvent = onEvent)
            "Reverted ${targets.size} item(s)"
        }
    }

    fun addTargets(wc: WorkingCopy, targets: List<File>) {
        runTrackedOperation(
            title = "SVN Add",
            subtitle = targets.joinToString(", ") { it.name },
            targetName = wc.name,
            onSuccessRefreshWcId = wc.id,
            cleanupRootDir = File(wc.localPath),
            cleanupRecoveryLabel = "Cleanup 후 재시도"
        ) { cancelFlag, onEvent ->
            engine.add(targets, recursive = true, cancelFlag = cancelFlag, onEvent = onEvent)
            "Scheduled ${targets.size} item(s) for addition"
        }
    }

    fun deleteTargets(wc: WorkingCopy, targets: List<File>) {
        runTrackedOperation(
            title = "SVN Delete",
            subtitle = targets.joinToString(", ") { it.name },
            targetName = wc.name,
            onSuccessRefreshWcId = wc.id,
            cleanupRootDir = File(wc.localPath),
            cleanupRecoveryLabel = "Cleanup 후 재시도"
        ) { cancelFlag, onEvent ->
            engine.delete(targets, force = true, cancelFlag = cancelFlag, onEvent = onEvent)
            "Marked ${targets.size} item(s) for deletion"
        }
    }

    fun cleanupWorkingCopy(wc: WorkingCopy) {
        runTrackedOperation(
            title = "SVN Cleanup",
            subtitle = wc.name,
            targetName = wc.name,
            onSuccessRefreshWcId = wc.id
        ) { cancelFlag, onEvent ->
            engine.cleanup(File(wc.localPath), cancelFlag = cancelFlag, onEvent = onEvent)
            "Cleanup completed successfully"
        }
    }

    fun branchOrTag(
        sourceUrlOrPath: String,
        destinationUrl: String,
        message: String,
        revision: Long? = null,
        wcIdToRefresh: String? = null
    ) {
        runTrackedOperation(
            title = "Branch / Tag",
            subtitle = destinationUrl,
            targetName = destinationUrl.substringAfterLast('/'),
            onSuccessRefreshWcId = wcIdToRefresh
        ) { _, _ ->
            val res = engine.branchOrTag(sourceUrlOrPath, destinationUrl, revision, message)
            "Created copy at r${res.newRevision}"
        }
    }

    fun switchWorkingCopy(wc: WorkingCopy, targetUrl: String, revision: Long? = null) {
        runTrackedOperation(
            title = "SVN Switch",
            subtitle = targetUrl,
            targetName = wc.name,
            onSuccessRefreshWcId = wc.id,
            cleanupRootDir = File(wc.localPath),
            cleanupRecoveryLabel = "Cleanup 후 재시도"
        ) { cancelFlag, onEvent ->
            val rev = engine.switchWorkingCopy(File(wc.localPath), targetUrl, revision, cancelFlag, onEvent)
            "Switched '${wc.name}' to r$rev"
        }
    }

    fun mergeIntoWorkingCopy(
        wc: WorkingCopy,
        sourceUrl: String,
        startRevision: Long,
        endRevision: Long,
        dryRun: Boolean
    ) {
        runTrackedOperation(
            title = if (dryRun) "SVN Merge (Dry Run)" else "SVN Merge",
            subtitle = "$sourceUrl (r$startRevision:r$endRevision)",
            targetName = wc.name,
            onSuccessRefreshWcId = wc.id,
            cleanupRootDir = File(wc.localPath),
            cleanupRecoveryLabel = "Cleanup 후 재시도"
        ) { cancelFlag, onEvent ->
            engine.merge(
                wcDir = File(wc.localPath),
                sourceUrl = sourceUrl,
                startRevision = startRevision,
                endRevision = endRevision,
                dryRun = dryRun,
                cancelFlag = cancelFlag,
                onEvent = onEvent
            )
            if (dryRun) "Dry run merge completed (no files modified)" else "Merge applied to working copy"
        }
    }

    fun relocateWorkingCopy(wc: WorkingCopy, newUrl: String) {
        runTrackedOperation(
            title = "SVN Relocate",
            subtitle = newUrl,
            targetName = wc.name,
            onSuccessRefreshWcId = wc.id
        ) { _, _ ->
            engine.relocate(File(wc.localPath), wc.repositoryUrl, newUrl)
            "Relocated working copy URL"
        }
    }

    fun lockFile(wc: WorkingCopy, file: File, message: String, stealLock: Boolean) {
        viewModelScope.launch {
            runCatching { engine.lock(listOf(file), message, stealLock) }
                .onSuccess {
                    emitMessage("Locked ${file.name}")
                    refreshWorkingCopyById(wc.id)
                }
                .onFailure { emitMessage("Lock failed: ${it.message}") }
        }
    }

    fun unlockFile(wc: WorkingCopy, file: File, breakLock: Boolean) {
        viewModelScope.launch {
            runCatching { engine.unlock(listOf(file), breakLock) }
                .onSuccess {
                    emitMessage("Unlocked ${file.name}")
                    refreshWorkingCopyById(wc.id)
                }
                .onFailure { emitMessage("Unlock failed: ${it.message}") }
        }
    }

    fun addToIgnore(wc: WorkingCopy, file: File) {
        viewModelScope.launch {
            runCatching { engine.addToIgnore(file) }
                .onSuccess {
                    emitMessage("Added '${file.name}' to svn:ignore")
                    refreshWorkingCopyById(wc.id)
                }
                .onFailure { emitMessage("svn:ignore failed: ${it.message}") }
        }
    }

    suspend fun loadProperties(file: File): Map<String, String> {
        return runCatching { engine.getProperties(file) }.getOrDefault(emptyMap())
    }

    fun setProperty(wc: WorkingCopy, file: File, name: String, value: String?) {
        viewModelScope.launch {
            runCatching { engine.setProperty(file, name, value) }
                .onSuccess {
                    emitMessage(if (value == null) "Removed property $name" else "Set property $name")
                    refreshWorkingCopyById(wc.id)
                }
                .onFailure { emitMessage("Property update failed: ${it.message}") }
        }
    }

    fun exportItem(sourceUrlOrPath: String, folderName: String, storageLocation: StorageLocation) {
        val destDir = storageManager.resolveCheckoutDestination(
            folderName = "${folderName}_export",
            storageLocation = storageLocation,
            sharedBasePath = settings.value.sharedStorageBasePath
        )
        runTrackedOperation(
            title = "SVN Export",
            subtitle = sourceUrlOrPath,
            targetName = folderName
        ) { cancelFlag, onEvent ->
            val rev = engine.export(sourceUrlOrPath, destDir, cancelFlag = cancelFlag, onEvent = onEvent)
            "Exported r$rev to ${destDir.absolutePath}"
        }
    }

    fun createPatchFile(target: File, onPatchCreated: (File) -> Unit) {
        viewModelScope.launch {
            runCatching {
                val patchesDir = File(storageManager.appPrivateWorkingCopiesDir().parentFile, "patches")
                val outFile = File(patchesDir, "${target.name}_${System.currentTimeMillis()}.patch")
                engine.createPatch(target, outFile)
            }.onSuccess { file ->
                emitMessage("Patch saved: ${file.name}")
                onPatchCreated(file)
            }.onFailure {
                emitMessage("Create patch failed: ${it.message}")
            }
        }
    }

    fun createLocalFileOrFolder(wc: WorkingCopy, parentSubPath: String, name: String, isDirectory: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            val base = if (parentSubPath.isBlank()) File(wc.localPath) else File(wc.localPath, parentSubPath)
            val target = File(base, name.trim())
            val ok = if (isDirectory) target.mkdirs() else runCatching {
                target.parentFile?.mkdirs()
                target.createNewFile()
            }.getOrDefault(false)
            if (ok) {
                emitMessage("Created ${if (isDirectory) "folder" else "file"} '${target.name}'")
                refreshWorkingCopyById(wc.id)
            } else {
                emitMessage("Could not create '${target.name}'")
            }
        }
    }

    fun saveTextFileContent(wc: WorkingCopy, file: File, content: String) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { file.writeText(content) }
                .onSuccess {
                    emitMessage("Saved ${file.name}")
                    refreshWorkingCopyById(wc.id)
                }
                .onFailure { emitMessage("Failed to save: ${it.message}") }
        }
    }

    // --- Diff, Log, Blame, Conflict ---

    fun loadWorkingCopyDiff(target: File) {
        _diffState.value = DiffUiState(
            title = "Diff: ${target.name}",
            subtitle = "BASE vs WORKING",
            isLoading = true
        )
        viewModelScope.launch {
            runCatching { engine.diffWorkingCopy(target) }
                .onSuccess { res -> _diffState.update { it.copy(isLoading = false, result = res) } }
                .onFailure { e -> _diffState.update { it.copy(isLoading = false, error = e.message) } }
        }
    }

    fun loadRevisionDiff(urlOrPath: String, startRev: Long, endRev: Long, displayName: String) {
        _diffState.value = DiffUiState(
            title = "Diff: $displayName",
            subtitle = "r$startRev -> r$endRev",
            isLoading = true
        )
        viewModelScope.launch {
            runCatching { engine.diffRevisions(urlOrPath, startRev, endRev) }
                .onSuccess { res -> _diffState.update { it.copy(isLoading = false, result = res) } }
                .onFailure { e -> _diffState.update { it.copy(isLoading = false, error = e.message) } }
        }
    }

    fun loadLog(
        targetOrUrl: String,
        title: String,
        workingCopyPath: String? = null,
        repositoryRoot: String? = null,
        limit: Int = 50
    ) {
        _logState.value = LogUiState(
            title = title,
            targetOrUrl = targetOrUrl,
            workingCopyPath = workingCopyPath,
            repositoryRoot = repositoryRoot,
            isLoading = true
        )
        viewModelScope.launch {
            runCatching { engine.log(targetOrUrl, limit = limit) }
                .onSuccess { list -> _logState.update { it.copy(isLoading = false, entries = list) } }
                .onFailure { e -> _logState.update { it.copy(isLoading = false, error = e.message) } }
        }
    }

    fun setLogSearch(query: String) {
        _logState.update { it.copy(searchQuery = query) }
    }

    fun loadBlame(targetOrUrl: String, title: String) {
        _blameState.value = BlameUiState(title = title, targetOrUrl = targetOrUrl, isLoading = true)
        viewModelScope.launch {
            runCatching { engine.blame(targetOrUrl) }
                .onSuccess { list -> _blameState.update { it.copy(isLoading = false, lines = list) } }
                .onFailure { e -> _blameState.update { it.copy(isLoading = false, error = e.message) } }
        }
    }

    fun loadConflict(item: SvnStatusItem) {
        _conflictState.value = ConflictUiState(item = item, isLoading = true)
        viewModelScope.launch(Dispatchers.IO) {
            val working = runCatching { File(item.path).readText() }.getOrDefault("")
            val mine = item.conflictMinePath?.let { runCatching { File(it).readText() }.getOrNull() } ?: working
            val theirs = item.conflictTheirsPath?.let { runCatching { File(it).readText() }.getOrNull() }
                ?: "(Theirs file not available on disk)"
            val base = item.conflictBasePath?.let { runCatching { File(it).readText() }.getOrNull() }
                ?: "(Base file not available on disk)"
            _conflictState.value = ConflictUiState(
                item = item,
                workingContent = working,
                mineContent = mine,
                theirsContent = theirs,
                baseContent = base,
                isLoading = false
            )
        }
    }

    fun resolveConflict(
        wc: WorkingCopy,
        file: File,
        choice: ConflictResolutionChoice,
        editedWorkingContent: String? = null,
        onResolved: () -> Unit
    ) {
        viewModelScope.launch {
            runCatching {
                if (choice == ConflictResolutionChoice.WORKING && editedWorkingContent != null) {
                    withContext(Dispatchers.IO) { file.writeText(editedWorkingContent) }
                }
                engine.resolveConflict(file, choice)
            }.onSuccess {
                emitMessage("Resolved conflict on ${file.name} (${choice.label})")
                refreshWorkingCopyById(wc.id)
                onResolved()
            }.onFailure {
                emitMessage("Resolve failed: ${it.message}")
            }
        }
    }

    // --- Repo Browser ---

    fun browseRepo(url: String, saveBookmark: Boolean = false) {
        val clean = url.trim().trimEnd('/')
        if (clean.isBlank()) return
        _repoBrowserState.update { it.copy(currentUrl = clean, isLoading = true, error = null) }
        viewModelScope.launch {
            runCatching { engine.browseRepo(clean) }
                .onSuccess { list ->
                    _repoBrowserState.update { it.copy(entries = list, isLoading = false, error = null) }
                    if (saveBookmark) {
                        repository.addBookmark(clean.substringAfterLast('/'), clean)
                    }
                }
                .onFailure { e ->
                    _repoBrowserState.update { it.copy(isLoading = false, error = e.message ?: "Unable to browse repository") }
                }
        }
    }

    fun previewRemoteFile(entry: SvnRepoEntry) {
        viewModelScope.launch {
            _repoBrowserState.update { it.copy(previewTitle = entry.name, previewContent = "Loading...") }
            runCatching { engine.catFile(entry.url) }
                .onSuccess { content ->
                    _repoBrowserState.update { it.copy(previewTitle = entry.name, previewContent = content) }
                }
                .onFailure { e ->
                    _repoBrowserState.update {
                        it.copy(previewTitle = entry.name, previewContent = "Failed to load file: ${e.message}")
                    }
                }
        }
    }

    fun dismissRemotePreview() {
        _repoBrowserState.update { it.copy(previewTitle = null, previewContent = null) }
    }

    fun remoteMkdir(parentUrl: String, folderName: String, message: String) {
        val targetUrl = "${parentUrl.trimEnd('/')}/${folderName.trim()}"
        runTrackedOperation(
            title = "Create Remote Folder",
            subtitle = targetUrl,
            targetName = folderName
        ) { _, _ ->
            val res = engine.remoteMkdir(targetUrl, message)
            browseRepo(parentUrl)
            "Created folder at r${res.newRevision}"
        }
    }

    fun remoteDelete(url: String, parentUrl: String, message: String) {
        runTrackedOperation(
            title = "Delete Remote Item",
            subtitle = url,
            targetName = url.substringAfterLast('/')
        ) { _, _ ->
            val res = engine.remoteDelete(url, message)
            browseRepo(parentUrl)
            "Deleted item at r${res.newRevision}"
        }
    }

    fun addBookmark(name: String, url: String) {
        viewModelScope.launch {
            repository.addBookmark(name, url)
            emitMessage("Bookmarked $name")
        }
    }

    fun removeBookmark(id: String) {
        viewModelScope.launch {
            repository.removeBookmark(id)
        }
    }

    fun clearActivities() {
        viewModelScope.launch { repository.clearActivities() }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch { repository.updateSettings(transform) }
    }

    // --- VS Code-Style Workspace Editor (Collapsible File Tree Sidebar + Open File Tabs) ---

    fun openWorkspaceEditor(wc: WorkingCopy, initialFile: File? = null) {
        val currentWcId = _workspaceEditorState.value.workingCopy?.id
        val preservedTabs = if (currentWcId == wc.id) _workspaceEditorState.value.openTabs else emptyList()
        val preservedExpanded = if (currentWcId == wc.id) _workspaceEditorState.value.expandedFolderPaths else emptySet()
        _workspaceEditorState.value = WorkspaceEditorUiState(
            workingCopy = wc,
            isSidebarVisible = initialFile == null,
            expandedFolderPaths = preservedExpanded,
            openTabs = preservedTabs,
            activeTabPath = if (currentWcId == wc.id) _workspaceEditorState.value.activeTabPath else null,
            wordWrap = _workspaceEditorState.value.wordWrap
        )
        if (_explorerState.value.workingCopy?.id != wc.id) {
            openWorkingCopy(wc.id)
        }
        refreshWorkspaceTree()
        if (initialFile != null && initialFile.isFile) {
            openFileInEditor(initialFile, autoHideSidebar = true)
        }
    }

    fun refreshWorkspaceTree() {
        val state = _workspaceEditorState.value
        val wc = state.workingCopy ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val statusList = runCatching { engine.status(File(wc.localPath), includeIgnored = false) }
                .getOrElse { _explorerState.value.allItems }
            val statusByPath = statusList.associateBy { it.path }
            val nodes = buildWorkspaceTreeNodes(
                rootDir = File(wc.localPath),
                statusByPath = statusByPath,
                expandedFolders = _workspaceEditorState.value.expandedFolderPaths,
                searchQuery = _workspaceEditorState.value.sidebarSearch
            )
            _workspaceEditorState.update { it.copy(visibleTreeNodes = nodes) }
        }
    }

    fun toggleEditorSidebar(visible: Boolean? = null) {
        _workspaceEditorState.update {
            it.copy(isSidebarVisible = visible ?: !it.isSidebarVisible)
        }
    }

    fun setEditorSidebarSearch(query: String) {
        _workspaceEditorState.update { it.copy(sidebarSearch = query) }
        refreshWorkspaceTree()
    }

    fun toggleEditorFolder(folderPath: String) {
        _workspaceEditorState.update { state ->
            val next = if (folderPath in state.expandedFolderPaths) {
                state.expandedFolderPaths - folderPath
            } else {
                state.expandedFolderPaths + folderPath
            }
            state.copy(expandedFolderPaths = next)
        }
        refreshWorkspaceTree()
    }

    fun openFileInEditor(file: File, autoHideSidebar: Boolean = false) {
        val wc = _workspaceEditorState.value.workingCopy ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val canonical = file.canonicalFile
            val path = canonical.absolutePath
            val existing = _workspaceEditorState.value.openTabs.firstOrNull { it.filePath == path }
            if (existing != null) {
                _workspaceEditorState.update {
                    it.copy(
                        activeTabPath = path,
                        isSidebarVisible = if (autoHideSidebar) false else it.isSidebarVisible
                    )
                }
                return@launch
            }
            val rel = canonical.relativeToOrSelf(File(wc.localPath).canonicalFile).path.replace('\\', '/')
            val isText = storageManager.isLikelyTextFile(canonical)
            val content = if (isText) {
                runCatching { canonical.readText() }.getOrDefault("")
            } else {
                "// Binary or large file (${canonical.length()} bytes). Use External App to view."
            }
            val tab = EditorTab(
                filePath = path,
                relativePath = rel,
                fileName = canonical.name,
                content = content,
                savedContent = content,
                isBinaryOrLarge = !isText
            )
            _workspaceEditorState.update { state ->
                state.copy(
                    openTabs = state.openTabs + tab,
                    activeTabPath = path,
                    isSidebarVisible = if (autoHideSidebar) false else state.isSidebarVisible
                )
            }
        }
    }

    fun selectEditorTab(filePath: String) {
        _workspaceEditorState.update { it.copy(activeTabPath = filePath) }
    }

    fun updateActiveTabContent(newContent: String) {
        val activePath = _workspaceEditorState.value.activeTab?.filePath ?: return
        _workspaceEditorState.update { state ->
            state.copy(
                openTabs = state.openTabs.map { tab ->
                    if (tab.filePath == activePath && !tab.isBinaryOrLarge) tab.copy(content = newContent) else tab
                }
            )
        }
    }

    fun saveEditorTab(filePath: String? = null) {
        val state = _workspaceEditorState.value
        val wc = state.workingCopy ?: return
        val targetPath = filePath ?: state.activeTab?.filePath ?: return
        val tab = state.openTabs.firstOrNull { it.filePath == targetPath } ?: return
        if (tab.isBinaryOrLarge) return
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { File(tab.filePath).writeText(tab.content) }
                .onSuccess {
                    _workspaceEditorState.update { cur ->
                        cur.copy(
                            openTabs = cur.openTabs.map { t ->
                                if (t.filePath == targetPath) t.copy(savedContent = t.content) else t
                            }
                        )
                    }
                    emitMessage("Saved ${tab.fileName}")
                    refreshWorkingCopyById(wc.id)
                    refreshWorkspaceTree()
                }
                .onFailure { emitMessage("Save failed: ${it.message}") }
        }
    }

    fun saveAllEditorTabs() {
        val state = _workspaceEditorState.value
        val wc = state.workingCopy ?: return
        val dirtyTabs = state.openTabs.filter { it.isDirty }
        if (dirtyTabs.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            var savedCount = 0
            dirtyTabs.forEach { tab ->
                if (runCatching { File(tab.filePath).writeText(tab.content) }.isSuccess) {
                    savedCount++
                }
            }
            _workspaceEditorState.update { cur ->
                cur.copy(
                    openTabs = cur.openTabs.map { t ->
                        if (t.isDirty) t.copy(savedContent = t.content) else t
                    }
                )
            }
            emitMessage("Saved $savedCount file(s)")
            refreshWorkingCopyById(wc.id)
            refreshWorkspaceTree()
        }
    }

    fun closeEditorTab(filePath: String) {
        _workspaceEditorState.update { state ->
            val idx = state.openTabs.indexOfFirst { it.filePath == filePath }
            if (idx < 0) return@update state
            val remaining = state.openTabs.filterNot { it.filePath == filePath }
            val nextActive = when {
                remaining.isEmpty() -> null
                state.activeTabPath != filePath -> state.activeTabPath
                else -> remaining[idx.coerceAtMost(remaining.lastIndex)].filePath
            }
            state.copy(openTabs = remaining, activeTabPath = nextActive)
        }
    }

    fun toggleEditorWordWrap() {
        _workspaceEditorState.update { it.copy(wordWrap = !it.wordWrap) }
    }

    fun createItemInWorkspaceEditor(parentDirPath: String, name: String, isDir: Boolean) {
        val wc = _workspaceEditorState.value.workingCopy ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val target = File(parentDirPath, name.trim())
            val ok = if (isDir) target.mkdirs() else runCatching {
                target.parentFile?.mkdirs()
                target.createNewFile()
            }.getOrDefault(false)
            if (ok) {
                if (isDir) {
                    _workspaceEditorState.update { it.copy(expandedFolderPaths = it.expandedFolderPaths + parentDirPath) }
                } else {
                    openFileInEditor(target, autoHideSidebar = true)
                }
                refreshWorkingCopyById(wc.id)
                refreshWorkspaceTree()
                emitMessage("Created ${target.name}")
            } else {
                emitMessage("Could not create ${target.name}")
            }
        }
    }

    private fun buildWorkspaceTreeNodes(
        rootDir: File,
        statusByPath: Map<String, SvnStatusItem>,
        expandedFolders: Set<String>,
        searchQuery: String
    ): List<WorkspaceTreeNode> {
        val canonicalRoot = rootDir.canonicalFile
        val query = searchQuery.trim().lowercase()
        val result = mutableListOf<WorkspaceTreeNode>()

        fun statusForFile(file: File): SvnFileStatusType {
            val canonicalPath = file.canonicalPath
            val direct = statusByPath[canonicalPath]?.effectiveStatus
            if (!file.isDirectory) return direct ?: SvnFileStatusType.NORMAL
            val prefix = canonicalPath + File.separator
            val descendantStatuses = statusByPath.entries
                .filter { it.key.startsWith(prefix) }
                .map { it.value.effectiveStatus }
            return when {
                descendantStatuses.any { it == SvnFileStatusType.CONFLICTED } -> SvnFileStatusType.CONFLICTED
                descendantStatuses.any { it.isActionableChange } -> SvnFileStatusType.MODIFIED
                else -> direct ?: SvnFileStatusType.NORMAL
            }
        }

        if (query.isNotEmpty()) {
            canonicalRoot.walkTopDown()
                .onEnter { it.name != ".svn" }
                .filter { it != canonicalRoot && it.name != ".svn" }
                .filter { it.name.lowercase().contains(query) }
                .sortedWith(compareByDescending<File> { it.isDirectory }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name })
                .forEach { file ->
                    val rel = file.relativeTo(canonicalRoot).path.replace('\\', '/')
                    result += WorkspaceTreeNode(
                        path = file.canonicalPath,
                        relativePath = rel,
                        name = file.name,
                        isDirectory = file.isDirectory,
                        depth = 0,
                        status = statusForFile(file),
                        isExpanded = false
                    )
                }
            return result
        }

        fun visit(dir: File, depth: Int) {
            val children = dir.listFiles()
                ?.filter { it.name != ".svn" }
                ?.sortedWith(compareByDescending<File> { it.isDirectory }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name })
                .orEmpty()
            for (child in children) {
                val canonical = child.canonicalFile
                val rel = canonical.relativeTo(canonicalRoot).path.replace('\\', '/')
                val expanded = child.isDirectory && canonical.absolutePath in expandedFolders
                result += WorkspaceTreeNode(
                    path = canonical.absolutePath,
                    relativePath = rel,
                    name = child.name,
                    isDirectory = child.isDirectory,
                    depth = depth,
                    status = statusForFile(canonical),
                    isExpanded = expanded
                )
                if (expanded) {
                    visit(canonical, depth + 1)
                }
            }
        }

        visit(canonicalRoot, 0)
        return result
    }

    private fun computeSummary(items: List<SvnStatusItem>): WorkingCopySummary {
        var modified = 0
        var added = 0
        var deleted = 0
        var conflicted = 0
        var unversioned = 0
        items.forEach { item ->
            when (item.effectiveStatus) {
                SvnFileStatusType.MODIFIED, SvnFileStatusType.REPLACED -> modified++
                SvnFileStatusType.ADDED -> added++
                SvnFileStatusType.DELETED, SvnFileStatusType.MISSING -> deleted++
                SvnFileStatusType.CONFLICTED -> conflicted++
                SvnFileStatusType.UNVERSIONED -> unversioned++
                else -> Unit
            }
        }
        return WorkingCopySummary(
            modifiedCount = modified,
            addedCount = added,
            deletedCount = deleted,
            conflictedCount = conflicted,
            unversionedCount = unversioned
        )
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return DroidSvnViewModel(container) as T
                }
            }
    }
}
