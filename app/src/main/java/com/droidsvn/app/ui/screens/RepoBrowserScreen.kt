package com.droidsvn.app.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.droidsvn.app.model.AppSettings
import com.droidsvn.app.model.StorageLocation
import com.droidsvn.app.model.SvnBookmark
import com.droidsvn.app.model.SvnDepth
import com.droidsvn.app.model.SvnRepoEntry
import com.droidsvn.app.ui.components.Formatters
import com.droidsvn.app.ui.viewmodel.RepoBrowserUiState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun RepoBrowserScreen(
    state: RepoBrowserUiState,
    bookmarks: List<SvnBookmark>,
    settings: AppSettings,
    hasSharedStorageAccess: Boolean,
    onBrowseUrl: (String, Boolean) -> Unit,
    onAddBookmark: (String, String) -> Unit,
    onRemoveBookmark: (String) -> Unit,
    onPreviewFile: (SvnRepoEntry) -> Unit,
    onDismissPreview: () -> Unit,
    onRemoteMkdir: (parentUrl: String, folderName: String, message: String) -> Unit,
    onRemoteDelete: (url: String, parentUrl: String, message: String) -> Unit,
    onBranchOrTag: (sourceUrl: String, destUrl: String, message: String) -> Unit,
    onCheckoutUrl: (url: String, folderName: String, storageLocation: StorageLocation, rev: Long?, depth: SvnDepth, customSharedPath: String?) -> Unit,
    onShowRemoteLog: (url: String, title: String) -> Unit,
    onRequestSharedPermission: () -> Unit
) {
    var urlInput by remember(state.currentUrl) { mutableStateOf(state.currentUrl) }
    var showMkdirDialog by remember { mutableStateOf(false) }
    var checkoutTargetUrl by remember { mutableStateOf<String?>(null) }
    var branchSourceUrl by remember { mutableStateOf<String?>(null) }
    var deleteTarget by remember { mutableStateOf<SvnRepoEntry?>(null) }

    val canGoUp = remember(state.currentUrl) {
        val afterScheme = state.currentUrl.substringAfter("://", "")
        afterScheme.count { it == '/' } >= 2
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Repo Browser", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    if (canGoUp) {
                        IconButton(onClick = {
                            val parent = state.currentUrl.trimEnd('/').substringBeforeLast('/')
                            onBrowseUrl(parent, false)
                        }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Up one level")
                        }
                    }
                },
                actions = {
                    if (state.currentUrl.isNotBlank()) {
                        IconButton(onClick = { showMkdirDialog = true }) {
                            Icon(Icons.Default.CreateNewFolder, contentDescription = "Create Remote Folder")
                        }
                        IconButton(onClick = {
                            onAddBookmark(state.currentUrl.substringAfterLast('/'), state.currentUrl)
                        }) {
                            Icon(Icons.Default.BookmarkAdd, contentDescription = "Bookmark URL")
                        }
                        IconButton(onClick = { onBrowseUrl(state.currentUrl, false) }) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    placeholder = { Text("https://svn.example.com/repo") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = { onBrowseUrl(urlInput, true) },
                    enabled = urlInput.isNotBlank(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp)
                ) {
                    Icon(Icons.Default.Search, contentDescription = "Browse")
                }
            }

            if (bookmarks.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(bookmarks, key = { it.id }) { bm ->
                        AssistChip(
                            onClick = { onBrowseUrl(bm.url, false) },
                            leadingIcon = { Icon(Icons.Default.Bookmark, null, modifier = Modifier.size(16.dp)) },
                            label = { Text(bm.name, maxLines = 1) }
                        )
                    }
                }
            }

            HorizontalDivider()

            when {
                state.isLoading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                state.error != null -> {
                    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(state.error, color = MaterialTheme.colorScheme.error)
                    }
                }
                state.currentUrl.isBlank() -> {
                    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = "Enter any http://, https://, svn://, svn+ssh://, or file:// Subversion URL above to browse the remote tree without checking out.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                state.entries.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Remote directory is empty.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                else -> {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(state.entries, key = { it.url }) { entry ->
                            var menuOpen by remember { mutableStateOf(false) }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .combinedClickable(
                                        onClick = {
                                            if (entry.isDirectory) onBrowseUrl(entry.url, false)
                                            else onPreviewFile(entry)
                                        },
                                        onLongClick = { menuOpen = true }
                                    )
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (entry.isDirectory) Icons.Default.Folder else Icons.Default.Description,
                                    contentDescription = null,
                                    tint = if (entry.isDirectory) Color(0xFFE5A93B) else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(30.dp)
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = entry.name,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (entry.hasLock) {
                                            Icon(Icons.Default.Lock, contentDescription = "Locked", modifier = Modifier.size(14.dp))
                                        }
                                    }
                                    Text(
                                        text = buildString {
                                            append("r${entry.revision}")
                                            if (entry.author.isNotBlank()) append(" • ${entry.author}")
                                            if (entry.dateMillis > 0) append(" • ${Formatters.formatCompactDate(entry.dateMillis)}")
                                            if (!entry.isDirectory) append(" • ${Formatters.formatFileSize(entry.sizeBytes)}")
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Box {
                                    IconButton(onClick = { menuOpen = true }) {
                                        Icon(Icons.Default.MoreVert, contentDescription = "Remote Actions")
                                    }
                                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                        if (entry.isDirectory) {
                                            DropdownMenuItem(
                                                text = { Text("SVN Checkout...") },
                                                leadingIcon = { Icon(Icons.Default.CloudDownload, null) },
                                                onClick = { menuOpen = false; checkoutTargetUrl = entry.url }
                                            )
                                        }
                                        DropdownMenuItem(
                                            text = { Text("Show Log") },
                                            leadingIcon = { Icon(Icons.Default.History, null) },
                                            onClick = { menuOpen = false; onShowRemoteLog(entry.url, "Log: ${entry.name}") }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Branch / Tag...") },
                                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.CallSplit, null) },
                                            onClick = { menuOpen = false; branchSourceUrl = entry.url }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                                            leadingIcon = { Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error) },
                                            onClick = { menuOpen = false; deleteTarget = entry }
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(modifier = Modifier.padding(start = 56.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                        }
                    }
                }
            }
        }
    }

    // Remote file preview dialog
    if (state.previewTitle != null) {
        val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
        val highlightedPreview = remember(state.previewTitle, state.previewContent, isDark) {
            com.droidsvn.app.core.highlight.CodeHighlighter.highlight(
                text = state.previewContent.orEmpty(),
                fileNameOrPath = state.previewTitle,
                isDarkTheme = isDark
            )
        }
        AlertDialog(
            onDismissRequest = onDismissPreview,
            title = { Text(state.previewTitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = highlightedPreview,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    )
                }
            },
            confirmButton = { TextButton(onClick = onDismissPreview) { Text("Close") } }
        )
    }

    if (showMkdirDialog) {
        var folder by remember { mutableStateOf("") }
        var msg by remember { mutableStateOf("Create remote folder") }
        AlertDialog(
            onDismissRequest = { showMkdirDialog = false },
            title = { Text("Create Remote Folder") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = folder, onValueChange = { folder = it }, label = { Text("Folder name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = msg, onValueChange = { msg = it }, label = { Text("Commit message") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = { onRemoteMkdir(state.currentUrl, folder, msg); showMkdirDialog = false },
                    enabled = folder.isNotBlank()
                ) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showMkdirDialog = false }) { Text("Cancel") } }
        )
    }

    deleteTarget?.let { entry ->
        var msg by remember { mutableStateOf("Delete ${entry.name}") }
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete Remote Item") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Permanently delete '${entry.name}' in repository?")
                    OutlinedTextField(value = msg, onValueChange = { msg = it }, label = { Text("Commit message") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = { onRemoteDelete(entry.url, state.currentUrl, msg); deleteTarget = null }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Cancel") } }
        )
    }

    checkoutTargetUrl?.let { url ->
        CheckoutDialog(
            initialUrl = url,
            defaultUseShared = settings.useSharedStorageDefault && hasSharedStorageAccess,
            sharedBasePath = settings.sharedStorageBasePath,
            hasSharedStorageAccess = hasSharedStorageAccess,
            onRequestSharedPermission = onRequestSharedPermission,
            onDismiss = { checkoutTargetUrl = null },
            onConfirm = { u, name, loc, rev, depth, custom ->
                checkoutTargetUrl = null
                onCheckoutUrl(u, name, loc, rev, depth, custom)
            }
        )
    }

    branchSourceUrl?.let { src ->
        BranchTagDialog(
            currentUrl = src,
            onDismiss = { branchSourceUrl = null },
            onConfirm = { dest, msg ->
                branchSourceUrl = null
                onBranchOrTag(src, dest, msg)
            }
        )
    }
}
