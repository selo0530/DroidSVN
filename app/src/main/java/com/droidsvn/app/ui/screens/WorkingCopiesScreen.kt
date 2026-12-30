package com.droidsvn.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.droidsvn.app.model.AppSettings
import com.droidsvn.app.model.StorageLocation
import com.droidsvn.app.model.SvnDepth
import com.droidsvn.app.model.WorkingCopy
import com.droidsvn.app.ui.components.DroidSvnLogoBadge
import com.droidsvn.app.ui.components.Formatters
import com.droidsvn.app.ui.components.StatusPill
import com.droidsvn.app.ui.theme.LocalSvnColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkingCopiesScreen(
    workingCopies: List<WorkingCopy>,
    settings: AppSettings,
    hasSharedStorageAccess: Boolean,
    availableUpdate: com.droidsvn.app.core.update.AppReleaseInfo?,
    onOpenUpdateDialog: () -> Unit,
    onOpenWorkingCopy: (WorkingCopy) -> Unit,
    onOpenCodeEditor: (WorkingCopy) -> Unit,
    onUpdateWorkingCopy: (WorkingCopy) -> Unit,
    onCommitWorkingCopy: (WorkingCopy) -> Unit,
    onShowLog: (WorkingCopy) -> Unit,
    onCleanup: (WorkingCopy) -> Unit,
    onCleanupAndUpdate: (WorkingCopy) -> Unit,
    onRemoveWorkingCopy: (WorkingCopy, Boolean) -> Unit,
    onCheckout: (url: String, folderName: String, storageLocation: StorageLocation, rev: Long?, depth: SvnDepth, customSharedPath: String?) -> Unit,
    onImportExisting: (path: String, displayName: String?) -> Unit,
    onCreateDemoSandbox: () -> Unit,
    onRefreshAll: () -> Unit,
    onRequestSharedStoragePermission: () -> Unit
) {
    var showCheckoutDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var wcPendingRemove by remember { mutableStateOf<WorkingCopy?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DroidSvnLogoBadge(size = 34.dp)
                        Column {
                            Text(
                                text = "DroidSVN",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Working Copies",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { showImportDialog = true }) {
                        Icon(Icons.Default.FolderOpen, contentDescription = "Open Existing Working Copy")
                    }
                    IconButton(onClick = onRefreshAll) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh All")
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showCheckoutDialog = true },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("SVN Checkout") }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (availableUpdate != null) {
                Surface(
                    onClick = onOpenUpdateDialog,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Default.CloudDownload,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "새 버전 업데이트 (${availableUpdate.tagName})",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "탭하여 변경 내역 확인 및 APK 업데이트",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                        }
                        Text(
                            text = "업데이트",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            if (workingCopies.isEmpty()) {
                EmptyWorkingCopiesView(
                    modifier = Modifier.fillMaxSize(),
                    onCheckoutClick = { showCheckoutDialog = true },
                    onImportClick = { showImportDialog = true },
                    onCreateDemoClick = onCreateDemoSandbox
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 8.dp,
                        bottom = 96.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(workingCopies, key = { it.id }) { wc ->
                        WorkingCopyCard(
                            wc = wc,
                            onOpen = { onOpenWorkingCopy(wc) },
                            onOpenCodeEditor = { onOpenCodeEditor(wc) },
                            onUpdate = { onUpdateWorkingCopy(wc) },
                            onCommit = { onCommitWorkingCopy(wc) },
                            onShowLog = { onShowLog(wc) },
                            onCleanup = { onCleanup(wc) },
                            onCleanupAndUpdate = { onCleanupAndUpdate(wc) },
                            onDelete = { wcPendingRemove = wc }
                        )
                    }

                    item {
                        OutlinedButton(
                            onClick = onCreateDemoSandbox,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Science, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Create Local Sandbox Demo Repo")
                        }
                    }
                }
            }
        }
    }

    if (showCheckoutDialog) {
        CheckoutDialog(
            defaultUseShared = settings.useSharedStorageDefault && hasSharedStorageAccess,
            sharedBasePath = settings.sharedStorageBasePath,
            hasSharedStorageAccess = hasSharedStorageAccess,
            onRequestSharedPermission = onRequestSharedStoragePermission,
            onDismiss = { showCheckoutDialog = false },
            onConfirm = { url, name, location, rev, depth, customPath ->
                showCheckoutDialog = false
                onCheckout(url, name, location, rev, depth, customPath)
            }
        )
    }

    if (showImportDialog) {
        ImportWorkingCopyDialog(
            defaultPath = settings.sharedStorageBasePath,
            hasSharedStorageAccess = hasSharedStorageAccess,
            onRequestSharedPermission = onRequestSharedStoragePermission,
            onDismiss = { showImportDialog = false },
            onConfirm = { path, name ->
                showImportDialog = false
                onImportExisting(path, name)
            }
        )
    }

    wcPendingRemove?.let { target ->
        var deleteFiles by remember(target) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { wcPendingRemove = null },
            title = { Text("Remove Working Copy") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Remove '${target.name}' from DroidSVN?")
                    Text(
                        text = target.localPath,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = deleteFiles, onCheckedChange = { deleteFiles = it })
                        Text(
                            text = "Also delete local files on disk",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRemoveWorkingCopy(target, deleteFiles)
                        wcPendingRemove = null
                    }
                ) {
                    Text(if (deleteFiles) "Delete" else "Remove")
                }
            },
            dismissButton = {
                TextButton(onClick = { wcPendingRemove = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun EmptyWorkingCopiesView(
    modifier: Modifier,
    onCheckoutClick: () -> Unit,
    onImportClick: () -> Unit,
    onCreateDemoClick: () -> Unit
) {
    Box(
        modifier = modifier.padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            DroidSvnLogoBadge(size = 84.dp)
            Text(
                text = "Welcome to DroidSVN",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "TortoiseSVN-inspired Subversion client for Android.\nCheckout a repository, open an existing local working copy, or spin up an offline sandbox repo to try it right away.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            Button(
                onClick = onCheckoutClick,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.CloudDownload, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("SVN Checkout from URL")
            }
            OutlinedButton(
                onClick = onImportClick,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.FolderOpen, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Open Existing Local Working Copy")
            }
            TextButton(onClick = onCreateDemoClick) {
                Icon(Icons.Default.Science, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Try Offline Local Demo Repository")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorkingCopyCard(
    wc: WorkingCopy,
    onOpen: () -> Unit,
    onOpenCodeEditor: () -> Unit,
    onUpdate: () -> Unit,
    onCommit: () -> Unit,
    onShowLog: () -> Unit,
    onCleanup: () -> Unit,
    onCleanupAndUpdate: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = LocalSvnColors.current
    var menuExpanded by remember { mutableStateOf(false) }

    Card(
        onClick = onOpen,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (wc.summary.conflictedCount > 0) 1.5.dp else 0.75.dp,
            color = if (wc.summary.conflictedCount > 0) colors.statusConflicted else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = wc.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        StatusPill(
                            label = "r${wc.revision}",
                            color = MaterialTheme.colorScheme.primary
                        )
                        StatusPill(
                            label = if (wc.storageLocation == StorageLocation.SHARED_PUBLIC) "Shared" else "App",
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = wc.repositoryUrl,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${wc.relativeBranch} • Synced ${Formatters.formatRelativeTime(wc.lastSyncedAt)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "More options")
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Open in Code Editor") },
                            leadingIcon = { Icon(Icons.Default.Code, null) },
                            onClick = { menuExpanded = false; onOpenCodeEditor() }
                        )
                        DropdownMenuItem(
                            text = { Text("SVN Update") },
                            leadingIcon = { Icon(Icons.Default.CloudDownload, null) },
                            onClick = { menuExpanded = false; onUpdate() }
                        )
                        DropdownMenuItem(
                            text = { Text("SVN Commit...") },
                            leadingIcon = { Icon(Icons.Default.Upload, null) },
                            onClick = { menuExpanded = false; onCommit() }
                        )
                        DropdownMenuItem(
                            text = { Text("Show Log") },
                            leadingIcon = { Icon(Icons.Default.History, null) },
                            onClick = { menuExpanded = false; onShowLog() }
                        )
                        DropdownMenuItem(
                            text = { Text("Cleanup") },
                            leadingIcon = { Icon(Icons.Default.CheckCircle, null) },
                            onClick = { menuExpanded = false; onCleanup() }
                        )
                        DropdownMenuItem(
                            text = { Text("Cleanup & Update") },
                            leadingIcon = { Icon(Icons.Default.Refresh, null) },
                            onClick = { menuExpanded = false; onCleanupAndUpdate() }
                        )
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text("Remove", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = { Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error) },
                            onClick = { menuExpanded = false; onDelete() }
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (wc.summary.isClean) {
                    StatusPill(label = "Clean", color = colors.statusNormal)
                } else {
                    if (wc.summary.conflictedCount > 0) {
                        StatusPill(label = "${wc.summary.conflictedCount} Conflicted", color = colors.statusConflicted)
                    }
                    if (wc.summary.modifiedCount > 0) {
                        StatusPill(label = "${wc.summary.modifiedCount} Modified", color = colors.statusModified)
                    }
                    if (wc.summary.addedCount > 0) {
                        StatusPill(label = "${wc.summary.addedCount} Added", color = colors.statusAdded)
                    }
                    if (wc.summary.deletedCount > 0) {
                        StatusPill(label = "${wc.summary.deletedCount} Deleted", color = colors.statusDeleted)
                    }
                    if (wc.summary.unversionedCount > 0) {
                        StatusPill(label = "${wc.summary.unversionedCount} Unversioned", color = colors.statusUnversioned)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onUpdate,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Update")
                }
                Button(
                    onClick = onCommit,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (wc.summary.totalChangedCount > 0) "Commit (${wc.summary.totalChangedCount})" else "Commit"
                    )
                }
                OutlinedButton(
                    onClick = onOpenCodeEditor,
                    contentPadding = PaddingValues(horizontal = 11.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Default.Code, contentDescription = "Open in Code Editor", modifier = Modifier.size(18.dp))
                }
                OutlinedButton(
                    onClick = onShowLog,
                    contentPadding = PaddingValues(horizontal = 11.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Default.History, contentDescription = "Show Log", modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CheckoutDialog(
    initialUrl: String = "",
    defaultUseShared: Boolean,
    sharedBasePath: String,
    hasSharedStorageAccess: Boolean,
    onRequestSharedPermission: () -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (url: String, folderName: String, storageLocation: StorageLocation, rev: Long?, depth: SvnDepth, customSharedPath: String?) -> Unit
) {
    var url by remember { mutableStateOf(initialUrl) }
    var folderName by remember {
        mutableStateOf(initialUrl.trimEnd('/').substringAfterLast('/'))
    }
    var revisionText by remember { mutableStateOf("") }
    var depth by remember { mutableStateOf(SvnDepth.INFINITY) }
    var storageLocation by remember {
        mutableStateOf(if (defaultUseShared) StorageLocation.SHARED_PUBLIC else StorageLocation.APP_PRIVATE)
    }
    var sharedDir by remember { mutableStateOf(sharedBasePath) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("SVN Checkout") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = url,
                    onValueChange = {
                        url = it
                        if (folderName.isBlank()) {
                            folderName = it.trimEnd('/').substringAfterLast('/')
                        }
                    },
                    label = { Text("URL of repository") },
                    placeholder = { Text("https://svn.example.com/repo/trunk") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = folderName,
                    onValueChange = { folderName = it },
                    label = { Text("Checkout folder name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = revisionText,
                    onValueChange = { revisionText = it.filter { c -> c.isDigit() } },
                    label = { Text("Revision (blank = HEAD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Storage location", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = storageLocation == StorageLocation.APP_PRIVATE,
                        onClick = { storageLocation = StorageLocation.APP_PRIVATE },
                        label = { Text("App Storage") }
                    )
                    FilterChip(
                        selected = storageLocation == StorageLocation.SHARED_PUBLIC,
                        onClick = { storageLocation = StorageLocation.SHARED_PUBLIC },
                        label = { Text("Shared Storage") }
                    )
                }

                if (storageLocation == StorageLocation.SHARED_PUBLIC) {
                    if (!hasSharedStorageAccess) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "All Files Access permission is needed for Shared Storage.",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = onRequestSharedPermission) {
                                    Text("Grant")
                                }
                            }
                        }
                    }
                    OutlinedTextField(
                        value = sharedDir,
                        onValueChange = { sharedDir = it },
                        label = { Text("Shared base directory") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Text("Checkout depth", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SvnDepth.entries.forEach { d ->
                        FilterChip(
                            selected = depth == d,
                            onClick = { depth = d },
                            label = { Text(d.name.lowercase().replaceFirstChar { it.uppercase() }) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        url.trim(),
                        folderName.trim(),
                        storageLocation,
                        revisionText.toLongOrNull(),
                        depth,
                        if (storageLocation == StorageLocation.SHARED_PUBLIC) sharedDir else null
                    )
                },
                enabled = url.isNotBlank() &&
                    (storageLocation == StorageLocation.APP_PRIVATE || hasSharedStorageAccess)
            ) {
                Text("Checkout")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun ImportWorkingCopyDialog(
    defaultPath: String,
    hasSharedStorageAccess: Boolean,
    onRequestSharedPermission: () -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (path: String, displayName: String?) -> Unit
) {
    var path by remember { mutableStateOf(defaultPath) }
    var name by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Storage, contentDescription = null) },
        title = { Text("Open Existing Working Copy") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Point to any folder on your device containing an existing .svn working copy (compatible with TortoiseSVN 1.7+).",
                    style = MaterialTheme.typography.bodySmall
                )
                if (!hasSharedStorageAccess) {
                    OutlinedButton(
                        onClick = onRequestSharedPermission,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Grant All Files Access for Shared Folders")
                    }
                }
                OutlinedTextField(
                    value = path,
                    onValueChange = { path = it },
                    label = { Text("Working copy directory path") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Display name (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(path, name.ifBlank { null }) },
                enabled = path.isNotBlank()
            ) {
                Text("Open")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
