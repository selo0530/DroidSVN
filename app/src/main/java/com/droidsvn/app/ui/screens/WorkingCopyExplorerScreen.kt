package com.droidsvn.app.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.CallMerge
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Difference
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.droidsvn.app.model.SvnFileStatusType
import com.droidsvn.app.model.SvnStatusItem
import com.droidsvn.app.model.WorkingCopy
import com.droidsvn.app.ui.components.Formatters
import com.droidsvn.app.ui.components.StatusPill
import com.droidsvn.app.ui.components.SvnStatusOverlayIcon
import com.droidsvn.app.ui.components.statusColorFor
import com.droidsvn.app.ui.theme.LocalSvnColors
import com.droidsvn.app.ui.viewmodel.ExplorerFilter
import com.droidsvn.app.ui.viewmodel.ExplorerUiState
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun WorkingCopyExplorerScreen(
    state: ExplorerUiState,
    onBack: () -> Unit,
    onRefresh: (checkRemote: Boolean) -> Unit,
    onNavigateSubPath: (String) -> Unit,
    onFilterChange: (ExplorerFilter) -> Unit,
    onSearchChange: (String) -> Unit,
    onOpenCommitScreen: () -> Unit,
    onUpdateTarget: (File) -> Unit,
    onOpenDiff: (File) -> Unit,
    onOpenLog: (targetPath: String, title: String) -> Unit,
    onOpenBlame: (targetPath: String, title: String) -> Unit,
    onOpenConflict: (SvnStatusItem) -> Unit,
    onRevert: (List<File>) -> Unit,
    onAdd: (List<File>) -> Unit,
    onDelete: (List<File>) -> Unit,
    onCleanup: () -> Unit,
    onBranchOrTag: (destUrl: String, message: String) -> Unit,
    onSwitch: (targetUrl: String, rev: Long?) -> Unit,
    onMerge: (sourceUrl: String, startRev: Long, endRev: Long, dryRun: Boolean) -> Unit,
    onRelocate: (newUrl: String) -> Unit,
    onLock: (File, String, Boolean) -> Unit,
    onUnlock: (File, Boolean) -> Unit,
    onAddToIgnore: (File) -> Unit,
    onExport: (String, String) -> Unit,
    onCreatePatch: (File) -> Unit,
    onOpenExternal: (File) -> Unit,
    onOpenRepoBrowser: (String) -> Unit,
    onOpenWorkspaceEditor: (File?) -> Unit,
    onCreateLocalItem: (parentSubPath: String, name: String, isDir: Boolean) -> Unit,
    onSaveFileContent: (File, String) -> Unit,
    onLoadProperties: suspend (File) -> Map<String, String>,
    onSetProperty: (File, String, String?) -> Unit
) {
    val wc = state.workingCopy ?: return
    val visibleItems = remember(state.allItems, state.currentSubPath, state.filter, state.searchQuery) {
        state.visibleEntries()
    }

    var showSearch by remember { mutableStateOf(false) }
    var contextTarget by remember { mutableStateOf<SvnStatusItem?>(null) }
    var showWcActionsSheet by remember { mutableStateOf(false) }
    var showBranchDialog by remember { mutableStateOf(false) }
    var showSwitchDialog by remember { mutableStateOf(false) }
    var showMergeDialog by remember { mutableStateOf(false) }
    var showRelocateDialog by remember { mutableStateOf(false) }
    var showNewItemDialog by remember { mutableStateOf<Boolean?>(null) } // true=folder, false=file
    var editingFile by remember { mutableStateOf<File?>(null) }
    var propertiesTarget by remember { mutableStateOf<File?>(null) }
    var lockTarget by remember { mutableStateOf<File?>(null) }

    val currentDirFile = remember(wc.localPath, state.currentSubPath) {
        if (state.currentSubPath.isBlank()) File(wc.localPath) else File(wc.localPath, state.currentSubPath)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = {
                        if (state.currentSubPath.isNotBlank()) {
                            val parent = state.currentSubPath.substringBeforeLast('/', "")
                            onNavigateSubPath(parent)
                        } else {
                            onBack()
                        }
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Column {
                        Text(
                            text = wc.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${wc.relativeBranch} • r${wc.revision}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { onOpenWorkspaceEditor(null) }) {
                        Icon(Icons.Default.Code, contentDescription = "VS Code Workspace Editor")
                    }
                    IconButton(onClick = { showSearch = !showSearch; if (!showSearch) onSearchChange("") }) {
                        Icon(if (showSearch) Icons.Default.Close else Icons.Default.Search, contentDescription = "Search")
                    }
                    IconButton(onClick = { onRefresh(true) }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Check Remote Status")
                    }
                    IconButton(onClick = { showWcActionsSheet = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "TortoiseSVN Menu")
                    }
                }
            )
        },
        bottomBar = {
            // Sticky one-handed TortoiseSVN bottom action dock
            Surface(
                tonalElevation = 4.dp,
                shadowElevation = 6.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { onUpdateTarget(currentDirFile) },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(vertical = 10.dp)
                    ) {
                        Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Update")
                    }
                    Button(
                        onClick = onOpenCommitScreen,
                        modifier = Modifier.weight(1.25f),
                        contentPadding = PaddingValues(vertical = 10.dp)
                    ) {
                        Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        val count = wc.summary.totalChangedCount
                        Text(if (count > 0) "Commit ($count)" else "Commit")
                    }
                    OutlinedButton(
                        onClick = { showWcActionsSheet = true },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Text("SVN ▾")
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (showSearch) {
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = { Text("Filter files by name or path...") },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }

            // Breadcrumb bar
            BreadcrumbBar(
                rootName = wc.name,
                subPath = state.currentSubPath,
                onNavigate = onNavigateSubPath
            )

            // Status filter chips
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(ExplorerFilter.entries) { filter ->
                    val badgeCount = when (filter) {
                        ExplorerFilter.CHANGED -> wc.summary.totalChangedCount
                        ExplorerFilter.CONFLICTED -> wc.summary.conflictedCount
                        ExplorerFilter.UNVERSIONED -> wc.summary.unversionedCount
                        else -> null
                    }
                    FilterChip(
                        selected = state.filter == filter,
                        onClick = { onFilterChange(filter) },
                        label = {
                            Text(
                                if (badgeCount != null && badgeCount > 0) "${filter.label} ($badgeCount)"
                                else filter.label
                            )
                        }
                    )
                }
            }

            if (state.error != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = state.error,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            PullToRefreshBox(
                isRefreshing = state.isLoading,
                onRefresh = { onRefresh(false) },
                modifier = Modifier.weight(1f)
            ) {
                if (visibleItems.isEmpty() && !state.isLoading) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (state.filter == ExplorerFilter.ALL) "Folder is empty" else "No ${state.filter.label.lowercase()} items",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Long-press any file or tap 'SVN ▾' for TortoiseSVN actions.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        items(visibleItems, key = { it.path }) { item ->
                            ExplorerFileRow(
                                item = item,
                                showRelativePath = state.filter != ExplorerFilter.ALL || state.searchQuery.isNotBlank(),
                                onClick = {
                                    when {
                                        item.isDirectory -> onNavigateSubPath(item.relativePath)
                                        item.effectiveStatus == SvnFileStatusType.CONFLICTED -> onOpenConflict(item)
                                        item.effectiveStatus == SvnFileStatusType.MODIFIED -> onOpenDiff(File(item.path))
                                        else -> onOpenWorkspaceEditor(File(item.path))
                                    }
                                },
                                onLongClick = { contextTarget = item },
                                onMoreClick = { contextTarget = item }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 68.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                            )
                        }
                    }
                }
            }
        }
    }

    // TortoiseSVN Context Sheet for a tapped/long-pressed File or Folder
    contextTarget?.let { item ->
        val file = File(item.path)
        TortoiseContextBottomSheet(
            title = item.name,
            subtitle = "${item.effectiveStatus.displayLabel} • ${item.relativePath}",
            status = item.effectiveStatus,
            isDirectory = item.isDirectory,
            isLocked = item.isLocked,
            onDismiss = { contextTarget = null },
            onUpdate = { contextTarget = null; onUpdateTarget(file) },
            onCommit = { contextTarget = null; onOpenCommitScreen() },
            onShowLog = { contextTarget = null; onOpenLog(item.path, "Log: ${item.name}") },
            onDiff = { contextTarget = null; onOpenDiff(file) },
            onRevert = { contextTarget = null; onRevert(listOf(file)) },
            onAdd = { contextTarget = null; onAdd(listOf(file)) },
            onDelete = { contextTarget = null; onDelete(listOf(file)) },
            onResolveConflict = { contextTarget = null; onOpenConflict(item) },
            onBlame = { contextTarget = null; onOpenBlame(item.path, "Blame: ${item.name}") },
            onLockToggle = {
                contextTarget = null
                if (item.isLocked) onUnlock(file, false) else lockTarget = file
            },
            onIgnore = { contextTarget = null; onAddToIgnore(file) },
            onProperties = { contextTarget = null; propertiesTarget = file },
            onEdit = { contextTarget = null; onOpenWorkspaceEditor(file) },
            onOpenExternal = { contextTarget = null; onOpenExternal(file) },
            onCreatePatch = { contextTarget = null; onCreatePatch(file) }
        )
    }

    // Working-Copy Level TortoiseSVN Action Hub Sheet
    if (showWcActionsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showWcActionsSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "TortoiseSVN Actions • ${wc.name}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = wc.repositoryUrl,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(14.dp))

                // Primary 4-button TortoiseSVN quick grid
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickActionTile(Icons.Default.CloudDownload, "Update", Modifier.weight(1f)) {
                        showWcActionsSheet = false; onUpdateTarget(currentDirFile)
                    }
                    QuickActionTile(Icons.Default.Upload, "Commit", Modifier.weight(1f)) {
                        showWcActionsSheet = false; onOpenCommitScreen()
                    }
                    QuickActionTile(Icons.Default.History, "Show Log", Modifier.weight(1f)) {
                        showWcActionsSheet = false; onOpenLog(wc.localPath, "Log: ${wc.name}")
                    }
                    QuickActionTile(Icons.Default.Difference, "Diff All", Modifier.weight(1f)) {
                        showWcActionsSheet = false; onOpenDiff(currentDirFile)
                    }
                }

                Spacer(Modifier.height(12.dp))
                HorizontalDivider()

                SheetActionItem(Icons.Default.Code, "Open Workspace Code Editor", "VS Code-style collapsible file tree & multi-tab editor") {
                    showWcActionsSheet = false; onOpenWorkspaceEditor(null)
                }

                SheetActionItem(Icons.Default.Undo, "Revert All Local Changes", "Discard uncommitted edits in current folder") {
                    showWcActionsSheet = false; onRevert(listOf(currentDirFile))
                }
                SheetActionItem(Icons.AutoMirrored.Filled.CallSplit, "Branch / Tag...", "Copy working copy or URL to branches/ or tags/") {
                    showWcActionsSheet = false; showBranchDialog = true
                }
                SheetActionItem(Icons.Default.SwapHoriz, "Switch...", "Switch working copy to another branch or tag") {
                    showWcActionsSheet = false; showSwitchDialog = true
                }
                SheetActionItem(Icons.AutoMirrored.Filled.CallMerge, "Merge...", "Merge revision range from another branch") {
                    showWcActionsSheet = false; showMergeDialog = true
                }
                SheetActionItem(Icons.AutoMirrored.Filled.CompareArrows, "Relocate...", "Change repository root URL") {
                    showWcActionsSheet = false; showRelocateDialog = true
                }
                SheetActionItem(Icons.Default.Build, "Cleanup", "Release stale locks and repair working copy state") {
                    showWcActionsSheet = false; onCleanup()
                }
                SheetActionItem(Icons.Default.FindInPage, "Open in Repo Browser", "Inspect remote repository tree") {
                    showWcActionsSheet = false; onOpenRepoBrowser(wc.repositoryUrl)
                }
                SheetActionItem(Icons.Default.FileDownload, "Export / Create Patch", "Save unified patch of all local modifications") {
                    showWcActionsSheet = false; onCreatePatch(currentDirFile)
                }
                HorizontalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { showWcActionsSheet = false; showNewItemDialog = false },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.NoteAdd, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("New File")
                    }
                    OutlinedButton(
                        onClick = { showWcActionsSheet = false; showNewItemDialog = true },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.CreateNewFolder, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("New Folder")
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    // Dialogs for Branch/Tag, Switch, Merge, Relocate, New Item, Lock, Properties, Text Editor
    if (showBranchDialog) {
        BranchTagDialog(
            currentUrl = wc.repositoryUrl,
            onDismiss = { showBranchDialog = false },
            onConfirm = { destUrl, msg ->
                showBranchDialog = false
                onBranchOrTag(destUrl, msg)
            }
        )
    }
    if (showSwitchDialog) {
        SwitchDialog(
            currentUrl = wc.repositoryUrl,
            onDismiss = { showSwitchDialog = false },
            onConfirm = { targetUrl, rev ->
                showSwitchDialog = false
                onSwitch(targetUrl, rev)
            }
        )
    }
    if (showMergeDialog) {
        MergeDialog(
            defaultSourceUrl = wc.repositoryUrl,
            onDismiss = { showMergeDialog = false },
            onConfirm = { src, r1, r2, dry ->
                showMergeDialog = false
                onMerge(src, r1, r2, dry)
            }
        )
    }
    if (showRelocateDialog) {
        RelocateDialog(
            currentUrl = wc.repositoryUrl,
            onDismiss = { showRelocateDialog = false },
            onConfirm = { newUrl ->
                showRelocateDialog = false
                onRelocate(newUrl)
            }
        )
    }
    showNewItemDialog?.let { isDir ->
        var itemName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewItemDialog = null },
            title = { Text(if (isDir) "New Folder" else "New File") },
            text = {
                OutlinedTextField(
                    value = itemName,
                    onValueChange = { itemName = it },
                    label = { Text(if (isDir) "Folder name" else "File name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreateLocalItem(state.currentSubPath, itemName, isDir)
                        showNewItemDialog = null
                    },
                    enabled = itemName.isNotBlank()
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewItemDialog = null }) { Text("Cancel") }
            }
        )
    }
    lockTarget?.let { file ->
        var lockMsg by remember { mutableStateOf("") }
        var steal by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { lockTarget = null },
            title = { Text("Get Lock: ${file.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = lockMsg,
                        onValueChange = { lockMsg = it },
                        label = { Text("Lock comment") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = steal, onCheckedChange = { steal = it })
                        Text("Steal existing lock", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(onClick = { onLock(file, lockMsg, steal); lockTarget = null }) { Text("Lock") }
            },
            dismissButton = {
                TextButton(onClick = { lockTarget = null }) { Text("Cancel") }
            }
        )
    }
    editingFile?.let { file ->
        QuickFileEditorDialog(
            file = file,
            onOpenExternal = { editingFile = null; onOpenExternal(file) },
            onSave = { content ->
                onSaveFileContent(file, content)
                editingFile = null
            },
            onDismiss = { editingFile = null }
        )
    }
    propertiesTarget?.let { file ->
        PropertiesDialog(
            file = file,
            onLoadProperties = onLoadProperties,
            onSetProperty = { name, value -> onSetProperty(file, name, value) },
            onDismiss = { propertiesTarget = null }
        )
    }
}

@Composable
private fun BreadcrumbBar(
    rootName: String,
    subPath: String,
    onNavigate: (String) -> Unit
) {
    val segments = remember(subPath) {
        if (subPath.isBlank()) emptyList() else subPath.split('/').filter { it.isNotBlank() }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TextButton(
            onClick = { onNavigate("") },
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
        ) {
            Icon(Icons.Default.Home, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(rootName, style = MaterialTheme.typography.labelLarge)
        }
        segments.forEachIndexed { index, segment ->
            Icon(
                Icons.Default.ChevronRight,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val targetPath = segments.take(index + 1).joinToString("/")
            TextButton(
                onClick = { onNavigate(targetPath) },
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = segment,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (index == segments.lastIndex) FontWeight.Bold else FontWeight.Normal
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ExplorerFileRow(
    item: SvnStatusItem,
    showRelativePath: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMoreClick: () -> Unit
) {
    val status = item.effectiveStatus
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SvnStatusOverlayIcon(
            isDirectory = item.isDirectory,
            status = status,
            isLocked = item.isLocked,
            size = 42.dp
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (showRelativePath) item.relativePath else item.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (status.isActionableChange) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = status.displayLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColorFor(status),
                    fontWeight = FontWeight.SemiBold
                )
                if (item.committedRevision > 0) {
                    Text(
                        text = "r${item.committedRevision}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!item.author.isNullOrBlank()) {
                    Text(
                        text = item.author,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!item.isDirectory && item.sizeBytes > 0) {
                    Text(
                        text = Formatters.formatFileSize(item.sizeBytes),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (item.remoteTextStatus != null) {
                    StatusPill(label = "Remote: ${item.remoteTextStatus.displayLabel}", color = LocalSvnColors.current.statusAdded)
                }
            }
        }
        IconButton(onClick = onMoreClick) {
            Icon(Icons.Default.MoreVert, contentDescription = "SVN Actions")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TortoiseContextBottomSheet(
    title: String,
    subtitle: String,
    status: SvnFileStatusType,
    isDirectory: Boolean,
    isLocked: Boolean,
    onDismiss: () -> Unit,
    onUpdate: () -> Unit,
    onCommit: () -> Unit,
    onShowLog: () -> Unit,
    onDiff: () -> Unit,
    onRevert: () -> Unit,
    onAdd: () -> Unit,
    onDelete: () -> Unit,
    onResolveConflict: () -> Unit,
    onBlame: () -> Unit,
    onLockToggle: () -> Unit,
    onIgnore: () -> Unit,
    onProperties: () -> Unit,
    onEdit: () -> Unit,
    onOpenExternal: () -> Unit,
    onCreatePatch: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SvnStatusOverlayIcon(isDirectory = isDirectory, status = status, isLocked = isLocked, size = 38.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickActionTile(Icons.Default.CloudDownload, "Update", Modifier.weight(1f), onUpdate)
                QuickActionTile(Icons.Default.Upload, "Commit", Modifier.weight(1f), onCommit)
                QuickActionTile(Icons.Default.History, "Show Log", Modifier.weight(1f), onShowLog)
                QuickActionTile(Icons.Default.Difference, "Diff", Modifier.weight(1f), onDiff)
            }

            Spacer(Modifier.height(10.dp))
            HorizontalDivider()

            if (status == SvnFileStatusType.CONFLICTED) {
                SheetActionItem(Icons.Default.Warning, "Resolve Conflict...", "Compare Mine / Theirs / Base or edit inline", onResolveConflict)
            }
            if (status == SvnFileStatusType.UNVERSIONED) {
                SheetActionItem(Icons.Default.Add, "Add to SVN", "Schedule file/folder for version control", onAdd)
                SheetActionItem(Icons.Default.VisibilityOff, "Add to svn:ignore", "Ignore this item in parent folder", onIgnore)
            }
            if (status.isActionableChange) {
                SheetActionItem(Icons.Default.Undo, "Revert", "Restore to pristine BASE revision", onRevert)
            }
            if (!isDirectory) {
                if (status != SvnFileStatusType.UNVERSIONED) {
                    SheetActionItem(Icons.Default.FindInPage, "Blame (Annotate)", "Inspect revision & author per line", onBlame)
                    SheetActionItem(
                        if (isLocked) Icons.Default.LockOpen else Icons.Default.Lock,
                        if (isLocked) "Release Lock" else "Get Lock",
                        if (isLocked) "Unlock this file in repository" else "Lock file to prevent concurrent edits",
                        onLockToggle
                    )
                }
                SheetActionItem(Icons.Default.Edit, "Quick Edit in DroidSVN", "View or edit text file directly", onEdit)
                SheetActionItem(Icons.AutoMirrored.Filled.OpenInNew, "Open in External App", "Open with installed code editor or viewer", onOpenExternal)
            }
            SheetActionItem(Icons.Default.Info, "SVN Properties", "Inspect or modify svn:* properties", onProperties)
            SheetActionItem(Icons.Default.FileDownload, "Create Patch", "Generate .patch unified diff file", onCreatePatch)
            SheetActionItem(Icons.Default.Delete, "SVN Delete", "Schedule item for deletion", onDelete)
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

@Composable
private fun SheetActionItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(onClick = onClick, color = MaterialTheme.colorScheme.surface) {
        ListItem(
            headlineContent = { Text(title, fontWeight = FontWeight.Medium) },
            supportingContent = { Text(subtitle, style = MaterialTheme.typography.bodySmall) },
            leadingContent = { Icon(icon, contentDescription = null) }
        )
    }
}

@Composable
fun BranchTagDialog(
    currentUrl: String,
    onDismiss: () -> Unit,
    onConfirm: (destUrl: String, message: String) -> Unit
) {
    var isTag by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var destUrl by remember(currentUrl) { mutableStateOf(Formatters.suggestBranchDestination(currentUrl, false, "feature-1")) }
    var message by remember { mutableStateOf("Create branch") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Branch / Tag") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !isTag,
                        onClick = {
                            isTag = false
                            destUrl = Formatters.suggestBranchDestination(currentUrl, false, name.ifBlank { "feature-1" })
                            message = "Create branch ${name.ifBlank { "feature-1" }}"
                        },
                        label = { Text("Branch") }
                    )
                    FilterChip(
                        selected = isTag,
                        onClick = {
                            isTag = true
                            destUrl = Formatters.suggestBranchDestination(currentUrl, true, name.ifBlank { "v1.0.0" })
                            message = "Create tag ${name.ifBlank { "v1.0.0" }}"
                        },
                        label = { Text("Tag") }
                    )
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        destUrl = Formatters.suggestBranchDestination(currentUrl, isTag, it.ifBlank { if (isTag) "v1.0.0" else "feature-1" })
                        message = if (isTag) "Create tag $it" else "Create branch $it"
                    },
                    label = { Text(if (isTag) "Tag name" else "Branch name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = destUrl,
                    onValueChange = { destUrl = it },
                    label = { Text("To path (Destination URL)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it },
                    label = { Text("Commit log message") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(destUrl.trim(), message.trim()) },
                enabled = destUrl.isNotBlank() && message.isNotBlank()
            ) { Text("Create") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun SwitchDialog(
    currentUrl: String,
    onDismiss: () -> Unit,
    onConfirm: (targetUrl: String, rev: Long?) -> Unit
) {
    var targetUrl by remember { mutableStateOf(currentUrl) }
    var revText by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("SVN Switch") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = targetUrl,
                    onValueChange = { targetUrl = it },
                    label = { Text("To URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = revText,
                    onValueChange = { revText = it.filter { c -> c.isDigit() } },
                    label = { Text("Revision (blank = HEAD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(targetUrl.trim(), revText.toLongOrNull()) }, enabled = targetUrl.isNotBlank()) {
                Text("Switch")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun MergeDialog(
    defaultSourceUrl: String,
    onDismiss: () -> Unit,
    onConfirm: (sourceUrl: String, startRev: Long, endRev: Long, dryRun: Boolean) -> Unit
) {
    var sourceUrl by remember { mutableStateOf(defaultSourceUrl) }
    var startRev by remember { mutableStateOf("1") }
    var endRev by remember { mutableStateOf("2") }
    var dryRun by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("SVN Merge Revision Range") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = sourceUrl,
                    onValueChange = { sourceUrl = it },
                    label = { Text("URL to merge from") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = startRev,
                        onValueChange = { startRev = it.filter { c -> c.isDigit() } },
                        label = { Text("From rev") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = endRev,
                        onValueChange = { endRev = it.filter { c -> c.isDigit() } },
                        label = { Text("To rev") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = dryRun, onCheckedChange = { dryRun = it })
                    Text("Test merge first (Dry run)", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            val r1 = startRev.toLongOrNull()
            val r2 = endRev.toLongOrNull()
            Button(
                onClick = { if (r1 != null && r2 != null) onConfirm(sourceUrl.trim(), r1, r2, dryRun) },
                enabled = sourceUrl.isNotBlank() && r1 != null && r2 != null
            ) { Text(if (dryRun) "Test Merge" else "Merge") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun RelocateDialog(
    currentUrl: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var newUrl by remember { mutableStateOf(currentUrl) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("SVN Relocate") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Use Relocate only when the repository server host/protocol has changed.", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = newUrl,
                    onValueChange = { newUrl = it },
                    label = { Text("New URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(newUrl.trim()) }, enabled = newUrl.isNotBlank()) { Text("Relocate") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun QuickFileEditorDialog(
    file: File,
    onOpenExternal: () -> Unit,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember(file) { mutableStateOf(runCatching { file.readText() }.getOrDefault("")) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(file.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp),
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                )
                TextButton(onClick = onOpenExternal) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open in external editor")
                }
            }
        },
        confirmButton = { Button(onClick = { onSave(text) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
private fun PropertiesDialog(
    file: File,
    onLoadProperties: suspend (File) -> Map<String, String>,
    onSetProperty: (String, String?) -> Unit,
    onDismiss: () -> Unit
) {
    var props by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var propName by remember { mutableStateOf("svn:ignore") }
    var propVal by remember { mutableStateOf("") }

    LaunchedEffect(file) {
        props = onLoadProperties(file)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("SVN Properties: ${file.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (props.isEmpty()) {
                    Text("No SVN properties set on this item.", style = MaterialTheme.typography.bodySmall)
                } else {
                    props.forEach { (k, v) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(k, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                Text(v, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                            }
                            IconButton(onClick = {
                                onSetProperty(k, null)
                                props = props - k
                            }) {
                                Icon(Icons.Default.Delete, contentDescription = "Remove property", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
                HorizontalDivider()
                OutlinedTextField(
                    value = propName,
                    onValueChange = { propName = it },
                    label = { Text("Property name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = propVal,
                    onValueChange = { propVal = it },
                    label = { Text("Property value") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSetProperty(propName.trim(), propVal)
                    props = props + (propName.trim() to propVal)
                    propVal = ""
                },
                enabled = propName.isNotBlank()
            ) { Text("Set Property") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
