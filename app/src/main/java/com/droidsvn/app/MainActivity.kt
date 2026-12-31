package com.droidsvn.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.droidsvn.app.ui.components.AppUpdateDialog
import com.droidsvn.app.ui.components.AuthAndSslPromptHost
import com.droidsvn.app.ui.components.TortoiseOperationProgressDialog
import com.droidsvn.app.ui.screens.ActivityScreen
import com.droidsvn.app.ui.screens.BlameViewerScreen
import com.droidsvn.app.ui.screens.CommitScreen
import com.droidsvn.app.ui.screens.ConflictResolverScreen
import com.droidsvn.app.ui.screens.DiffViewerScreen
import com.droidsvn.app.ui.screens.LogViewerScreen
import com.droidsvn.app.ui.screens.RepoBrowserScreen
import com.droidsvn.app.ui.screens.SettingsScreen
import com.droidsvn.app.ui.screens.WorkingCopiesScreen
import com.droidsvn.app.ui.screens.WorkingCopyExplorerScreen
import com.droidsvn.app.ui.screens.WorkspaceEditorScreen
import com.droidsvn.app.ui.theme.DroidSvnTheme
import com.droidsvn.app.ui.viewmodel.DroidSvnViewModel
import java.io.File

private object Routes {
    const val WORKING_COPIES = "working_copies"
    const val REPO_BROWSER = "repo_browser"
    const val ACTIVITY = "activity"
    const val SETTINGS = "settings"
    const val EXPLORER = "explorer"
    const val WORKSPACE_EDITOR = "workspace_editor"
    const val COMMIT = "commit"
    const val DIFF = "diff"
    const val LOG = "log"
    const val BLAME = "blame"
    const val CONFLICT = "conflict"
}

private data class BottomTab(
    val route: String,
    val label: String,
    val icon: ImageVector
)

private val bottomTabs = listOf(
    BottomTab(Routes.WORKING_COPIES, "Working Copies", Icons.Default.FolderCopy),
    BottomTab(Routes.REPO_BROWSER, "Repo Browser", Icons.Default.Public),
    BottomTab(Routes.ACTIVITY, "Activity", Icons.Default.History),
    BottomTab(Routes.SETTINGS, "Settings", Icons.Default.Settings)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as DroidSvnApplication).container
        container.updateManager.handleInstallStatusIntent(intent, launcherContext = this)
        setContent {
            val vm: DroidSvnViewModel = viewModel(factory = DroidSvnViewModel.factory(container))
            DroidSvnApp(viewModel = vm)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val container = (application as DroidSvnApplication).container
        container.updateManager.handleInstallStatusIntent(intent, launcherContext = this)
    }
}

@Composable
private fun DroidSvnApp(viewModel: DroidSvnViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by viewModel.settings.collectAsState()
    val workingCopies by viewModel.workingCopies.collectAsState()
    val bookmarks by viewModel.bookmarks.collectAsState()
    val recentMessages by viewModel.recentCommitMessages.collectAsState()
    val activities by viewModel.activities.collectAsState()
    val activeOperation by viewModel.activeOperation.collectAsState()
    val pendingAuth by viewModel.pendingAuthPrompt.collectAsState()
    val explorerState by viewModel.explorerState.collectAsState()
    val diffState by viewModel.diffState.collectAsState()
    val logState by viewModel.logState.collectAsState()
    val blameState by viewModel.blameState.collectAsState()
    val conflictState by viewModel.conflictState.collectAsState()
    val repoBrowserState by viewModel.repoBrowserState.collectAsState()
    val workspaceEditorState by viewModel.workspaceEditorState.collectAsState()
    val appUpdateState by viewModel.appUpdateState.collectAsState()
    val savedCredentials by viewModel.savedCredentials.collectAsState()
    val trustedCerts by viewModel.trustedCertificates.collectAsState()

    var hasSharedStorageAccess by remember { mutableStateOf(viewModel.storageManager.hasSharedStorageAccess()) }
    var pendingInstallApkAfterPermission by remember { mutableStateOf<File?>(null) }

    fun installApkFile(apkFile: File) {
        if (!viewModel.updateManager.canRequestPackageInstalls()) {
            pendingInstallApkAfterPermission = apkFile
            viewModel.emitMessage("'출처를 알 수 없는 앱 설치' 권한을 허용하면 자동으로 설치를 이어갑니다.")
            runCatching {
                context.startActivity(viewModel.updateManager.createUnknownSourcesPermissionIntent())
            }
            return
        }
        pendingInstallApkAfterPermission = null
        viewModel.installDownloadedApk(
            apkFile = apkFile,
            resultActivityClass = MainActivity::class.java
        )
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasSharedStorageAccess = viewModel.storageManager.hasSharedStorageAccess()
                val pending = pendingInstallApkAfterPermission
                if (pending != null && pending.exists() && viewModel.updateManager.canRequestPackageInstalls()) {
                    pendingInstallApkAfterPermission = null
                    viewModel.installDownloadedApk(
                        apkFile = pending,
                        resultActivityClass = MainActivity::class.java
                    )
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarMessages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val showBottomBar = currentRoute in bottomTabs.map { it.route }

    fun openExternalFile(file: File) {
        runCatching {
            context.startActivity(viewModel.storageManager.createOpenFileIntent(file))
        }.onFailure {
            viewModel.emitMessage("No external app found to open ${file.name}")
        }
    }

    fun shareText(title: String, text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, title))
    }

    fun requestSharedPermission() {
        runCatching {
            context.startActivity(viewModel.storageManager.createAllFilesAccessIntent())
        }.onFailure {
            viewModel.emitMessage("Unable to open system storage permission settings")
        }
    }

    fun openUrlInBrowser(url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }.onFailure {
            viewModel.emitMessage("브라우저를 열 수 없습니다: $url")
        }
    }

    DroidSvnTheme(themeMode = settings.themeMode) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (showBottomBar) {
                    NavigationBar {
                        bottomTabs.forEach { tab ->
                            NavigationBarItem(
                                selected = currentRoute == tab.route,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = if (showBottomBar) innerPadding.calculateBottomPadding() else innerPadding.calculateBottomPadding())
            ) {
                NavHost(
                    navController = navController,
                    startDestination = Routes.WORKING_COPIES
                ) {
                    composable(Routes.WORKING_COPIES) {
                        WorkingCopiesScreen(
                            workingCopies = workingCopies,
                            settings = settings,
                            hasSharedStorageAccess = hasSharedStorageAccess,
                            availableUpdate = appUpdateState.availableRelease,
                            onOpenUpdateDialog = viewModel::openUpdateDialog,
                            onOpenWorkingCopy = { wc ->
                                viewModel.openWorkingCopy(wc.id)
                                navController.navigate(Routes.EXPLORER)
                            },
                            onOpenCodeEditor = { wc ->
                                viewModel.openWorkspaceEditor(wc)
                                navController.navigate(Routes.WORKSPACE_EDITOR)
                            },
                            onUpdateWorkingCopy = { wc -> viewModel.updateTarget(wc) },
                            onCommitWorkingCopy = { wc ->
                                viewModel.openWorkingCopy(wc.id)
                                navController.navigate(Routes.COMMIT)
                            },
                            onShowLog = { wc ->
                                viewModel.loadLog(
                                    targetOrUrl = wc.localPath,
                                    title = "Log: ${wc.name}",
                                    workingCopyPath = wc.localPath,
                                    repositoryRoot = wc.repositoryRoot
                                )
                                navController.navigate(Routes.LOG)
                            },
                            onCleanup = { wc -> viewModel.cleanupWorkingCopy(wc) },
                            onCleanupAndUpdate = { wc -> viewModel.cleanupAndUpdateWorkingCopy(wc) },
                            onRemoveWorkingCopy = { wc, del -> viewModel.removeWorkingCopy(wc, del) },
                            onCheckout = { url, name, loc, rev, depth, custom ->
                                viewModel.checkoutRepository(url, name, loc, rev, depth, custom)
                            },
                            onImportExisting = { path, name -> viewModel.importExistingWorkingCopy(path, name) },
                            onCreateDemoSandbox = { viewModel.createLocalDemoSandbox() },
                            onRefreshAll = { viewModel.refreshAllWorkingCopies() },
                            onRequestSharedStoragePermission = ::requestSharedPermission
                        )
                    }

                    composable(Routes.EXPLORER) {
                        val wc = explorerState.workingCopy
                        if (wc == null) {
                            LaunchedEffect(Unit) { navController.popBackStack() }
                        } else {
                            WorkingCopyExplorerScreen(
                                state = explorerState,
                                onBack = { navController.popBackStack() },
                                onRefresh = { remote -> viewModel.refreshExplorer(remote) },
                                onNavigateSubPath = viewModel::navigateToSubPath,
                                onFilterChange = viewModel::setExplorerFilter,
                                onSearchChange = viewModel::setExplorerSearch,
                                onOpenCommitScreen = { navController.navigate(Routes.COMMIT) },
                                onUpdateTarget = { file -> viewModel.updateTarget(wc, file) },
                                onOpenDiff = { file ->
                                    viewModel.loadWorkingCopyDiff(file)
                                    navController.navigate(Routes.DIFF)
                                },
                                onOpenLog = { path, title ->
                                    viewModel.loadLog(
                                        targetOrUrl = path,
                                        title = title,
                                        workingCopyPath = wc.localPath,
                                        repositoryRoot = wc.repositoryRoot
                                    )
                                    navController.navigate(Routes.LOG)
                                },
                                onOpenBlame = { path, title ->
                                    viewModel.loadBlame(path, title)
                                    navController.navigate(Routes.BLAME)
                                },
                                onOpenConflict = { item ->
                                    viewModel.loadConflict(item)
                                    navController.navigate(Routes.CONFLICT)
                                },
                                onRevert = { files -> viewModel.revertTargets(wc, files) },
                                onAdd = { files -> viewModel.addTargets(wc, files) },
                                onDelete = { files -> viewModel.deleteTargets(wc, files) },
                                onCleanup = { viewModel.cleanupWorkingCopy(wc) },
                                onBranchOrTag = { dest, msg ->
                                    viewModel.branchOrTag(wc.repositoryUrl, dest, msg, wcIdToRefresh = wc.id)
                                },
                                onSwitch = { url, rev -> viewModel.switchWorkingCopy(wc, url, rev) },
                                onMerge = { src, r1, r2, dry -> viewModel.mergeIntoWorkingCopy(wc, src, r1, r2, dry) },
                                onRelocate = { newUrl -> viewModel.relocateWorkingCopy(wc, newUrl) },
                                onLock = { file, msg, steal -> viewModel.lockFile(wc, file, msg, steal) },
                                onUnlock = { file, brk -> viewModel.unlockFile(wc, file, brk) },
                                onAddToIgnore = { file -> viewModel.addToIgnore(wc, file) },
                                onExport = { src, name -> viewModel.exportItem(src, name, wc.storageLocation) },
                                onCreatePatch = { file ->
                                    viewModel.createPatchFile(file) { patchFile ->
                                        runCatching {
                                            context.startActivity(
                                                viewModel.storageManager.createShareFileIntent(patchFile, "Share SVN Patch")
                                            )
                                        }
                                    }
                                },
                                onOpenExternal = ::openExternalFile,
                                onOpenRepoBrowser = { url ->
                                    viewModel.browseRepo(url)
                                    navController.navigate(Routes.REPO_BROWSER)
                                },
                                onOpenWorkspaceEditor = { file ->
                                    viewModel.openWorkspaceEditor(wc, file)
                                    navController.navigate(Routes.WORKSPACE_EDITOR)
                                },
                                onCreateLocalItem = { sub, name, isDir ->
                                    viewModel.createLocalFileOrFolder(wc, sub, name, isDir)
                                },
                                onSaveFileContent = { file, content ->
                                    viewModel.saveTextFileContent(wc, file, content)
                                },
                                onLoadProperties = { file -> viewModel.loadProperties(file) },
                                onSetProperty = { file, name, value -> viewModel.setProperty(wc, file, name, value) }
                            )
                        }
                    }

                    composable(Routes.WORKSPACE_EDITOR) {
                        val wc = workspaceEditorState.workingCopy
                        if (wc == null) {
                            LaunchedEffect(Unit) { navController.popBackStack() }
                        } else {
                            WorkspaceEditorScreen(
                                state = workspaceEditorState,
                                onBack = { navController.popBackStack() },
                                onToggleSidebar = viewModel::toggleEditorSidebar,
                                onSidebarSearchChange = viewModel::setEditorSidebarSearch,
                                onRefreshTree = viewModel::refreshWorkspaceTree,
                                onToggleFolder = viewModel::toggleEditorFolder,
                                onOpenFile = { file -> viewModel.openFileInEditor(file, autoHideSidebar = true) },
                                onSelectTab = viewModel::selectEditorTab,
                                onCloseTab = viewModel::closeEditorTab,
                                onUpdateContent = viewModel::updateActiveTabContent,
                                onSaveActiveTab = { viewModel.saveEditorTab() },
                                onSaveAllTabs = viewModel::saveAllEditorTabs,
                                onToggleWordWrap = viewModel::toggleEditorWordWrap,
                                onDiffActiveFile = { file ->
                                    viewModel.loadWorkingCopyDiff(file)
                                    navController.navigate(Routes.DIFF)
                                },
                                onOpenCommit = {
                                    viewModel.openWorkingCopy(wc.id)
                                    navController.navigate(Routes.COMMIT)
                                },
                                onCreateItem = viewModel::createItemInWorkspaceEditor
                            )
                        }
                    }

                    composable(Routes.COMMIT) {
                        val wc = explorerState.workingCopy
                        if (wc == null) {
                            LaunchedEffect(Unit) { navController.popBackStack() }
                        } else {
                            CommitScreen(
                                workingCopy = wc,
                                allItems = explorerState.allItems,
                                recentMessages = recentMessages,
                                defaultShowUnversioned = settings.showUnversionedInCommit,
                                onBack = { navController.popBackStack() },
                                onPreviewDiff = { file ->
                                    viewModel.loadWorkingCopyDiff(file)
                                    navController.navigate(Routes.DIFF)
                                },
                                onCommit = { targets, msg, keepLocks ->
                                    viewModel.commitTargets(wc, targets, msg, keepLocks)
                                }
                            )
                        }
                    }

                    composable(Routes.DIFF) {
                        DiffViewerScreen(
                            state = diffState,
                            settings = settings,
                            onBack = { navController.popBackStack() },
                            onChangeStyle = { style ->
                                viewModel.updateSettings { it.copy(diffViewStyle = style) }
                            },
                            onChangeWinMergeOrientation = { orientation ->
                                viewModel.updateSettings { it.copy(winMergeOrientation = orientation) }
                            },
                            onToggleWrap = {
                                viewModel.updateSettings { it.copy(diffWordWrap = !it.diffWordWrap) }
                            },
                            onShareRawDiff = { raw -> shareText(diffState.title, raw) }
                        )
                    }

                    composable(Routes.LOG) {
                        LogViewerScreen(
                            state = logState,
                            onBack = { navController.popBackStack() },
                            onSearchChange = viewModel::setLogSearch,
                            onDiffRevision = { target, r1, r2, label ->
                                viewModel.loadRevisionDiff(target, r1, r2, label)
                                navController.navigate(Routes.DIFF)
                            },
                            onUpdateToRevision = explorerState.workingCopy?.let { wc ->
                                { rev -> viewModel.updateTarget(wc, File(wc.localPath), revision = rev) }
                            }
                        )
                    }

                    composable(Routes.BLAME) {
                        BlameViewerScreen(
                            state = blameState,
                            onBack = { navController.popBackStack() },
                            onInspectRevisionDiff = { rev ->
                                viewModel.loadRevisionDiff(blameState.targetOrUrl, rev - 1, rev, "r$rev")
                                navController.navigate(Routes.DIFF)
                            }
                        )
                    }

                    composable(Routes.CONFLICT) {
                        val wc = explorerState.workingCopy
                        val item = conflictState.item
                        ConflictResolverScreen(
                            state = conflictState,
                            onBack = { navController.popBackStack() },
                            onResolve = { choice, edited ->
                                if (wc != null && item != null) {
                                    viewModel.resolveConflict(wc, File(item.path), choice, edited) {
                                        navController.popBackStack()
                                    }
                                }
                            }
                        )
                    }

                    composable(Routes.REPO_BROWSER) {
                        RepoBrowserScreen(
                            state = repoBrowserState,
                            bookmarks = bookmarks,
                            settings = settings,
                            hasSharedStorageAccess = hasSharedStorageAccess,
                            onBrowseUrl = viewModel::browseRepo,
                            onAddBookmark = viewModel::addBookmark,
                            onRemoveBookmark = viewModel::removeBookmark,
                            onPreviewFile = viewModel::previewRemoteFile,
                            onDismissPreview = viewModel::dismissRemotePreview,
                            onRemoteMkdir = viewModel::remoteMkdir,
                            onRemoteDelete = viewModel::remoteDelete,
                            onBranchOrTag = { src, dest, msg -> viewModel.branchOrTag(src, dest, msg) },
                            onCheckoutUrl = { url, name, loc, rev, depth, custom ->
                                viewModel.checkoutRepository(url, name, loc, rev, depth, custom)
                            },
                            onShowRemoteLog = { url, title ->
                                viewModel.loadLog(targetOrUrl = url, title = title)
                                navController.navigate(Routes.LOG)
                            },
                            onRequestSharedPermission = ::requestSharedPermission
                        )
                    }

                    composable(Routes.ACTIVITY) {
                        ActivityScreen(
                            activities = activities,
                            onClearAll = viewModel::clearActivities
                        )
                    }

                    composable(Routes.SETTINGS) {
                        SettingsScreen(
                            settings = settings,
                            updateState = appUpdateState,
                            hasSharedStorageAccess = hasSharedStorageAccess,
                            appPrivatePath = viewModel.storageManager.appPrivateWorkingCopiesDir().absolutePath,
                            savedCredentials = savedCredentials,
                            trustedCertificates = trustedCerts,
                            onUpdateSettings = viewModel::updateSettings,
                            onCheckForUpdates = { viewModel.checkForAppUpdate(silent = false) },
                            onOpenUpdateDialog = viewModel::openUpdateDialog,
                            onRequestSharedStoragePermission = ::requestSharedPermission,
                            onRemoveCredential = viewModel::removeCredential,
                            onRemoveCertificate = viewModel::removeTrustedCertificate,
                            onClearAllSecurity = viewModel::clearAllCredentials
                        )
                    }
                }
            }
        }

        // Global TortoiseSVN live progress modal
        activeOperation?.let { op ->
            TortoiseOperationProgressDialog(
                state = op,
                onCancel = viewModel::cancelActiveOperation,
                onCleanupAndResume = viewModel::triggerCleanupAndResume,
                onDismiss = viewModel::dismissActiveOperation
            )
        }

        // Global interactive Credentials & SSL verification prompts
        AuthAndSslPromptHost(
            request = pendingAuth,
            onSubmitCredentials = viewModel::submitCredentials,
            onSubmitSslDecision = viewModel::submitSslDecision
        )

        // Global In-App APK Update dialog
        if (appUpdateState.showUpdateDialog && appUpdateState.availableRelease != null) {
            val release = appUpdateState.availableRelease!!
            val downloaded = appUpdateState.downloadedApkFile
            AppUpdateDialog(
                currentVersionName = appUpdateState.currentVersionName,
                release = release,
                isDownloading = appUpdateState.isDownloading,
                isInstalling = appUpdateState.isInstalling,
                awaitingConfirmation = appUpdateState.awaitingInstallConfirmation,
                downloadedBytes = appUpdateState.downloadedBytes,
                totalBytes = appUpdateState.totalBytes,
                downloadedFileExists = downloaded != null && downloaded.exists(),
                errorMessage = appUpdateState.errorMessage,
                onDownloadAndInstall = {
                    viewModel.downloadUpdateApk(onReadyToInstall = ::installApkFile)
                },
                onInstallDownloaded = {
                    downloaded?.let(::installApkFile)
                },
                onReopenConfirmation = {
                    val confirm = appUpdateState.pendingConfirmIntent
                    if (confirm != null) {
                        runCatching { context.startActivity(Intent(confirm)) }
                            .onFailure { viewModel.emitMessage("설치 확인 창을 열지 못했습니다: ${it.message}") }
                    }
                },
                onCancelDownload = viewModel::cancelUpdateDownload,
                onOpenReleasePage = {
                    if (release.releasePageUrl.isNotBlank()) {
                        openUrlInBrowser(release.releasePageUrl)
                    }
                },
                onDismiss = viewModel::dismissUpdateDialog
            )
        }
    }
}
