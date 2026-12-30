package com.droidsvn.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.WrapText
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Difference
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MenuOpen
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.droidsvn.app.core.highlight.CodeHighlightPalette
import com.droidsvn.app.core.highlight.CodeHighlighter
import com.droidsvn.app.model.SvnFileStatusType
import com.droidsvn.app.ui.components.statusColorFor
import com.droidsvn.app.ui.viewmodel.EditorTab
import com.droidsvn.app.ui.viewmodel.WorkspaceEditorUiState
import com.droidsvn.app.ui.viewmodel.WorkspaceTreeNode
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkspaceEditorScreen(
    state: WorkspaceEditorUiState,
    onBack: () -> Unit,
    onToggleSidebar: (Boolean?) -> Unit,
    onSidebarSearchChange: (String) -> Unit,
    onRefreshTree: () -> Unit,
    onToggleFolder: (String) -> Unit,
    onOpenFile: (File) -> Unit,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onUpdateContent: (String) -> Unit,
    onSaveActiveTab: () -> Unit,
    onSaveAllTabs: () -> Unit,
    onToggleWordWrap: () -> Unit,
    onDiffActiveFile: (File) -> Unit,
    onOpenCommit: () -> Unit,
    onCreateItem: (parentDirPath: String, name: String, isDir: Boolean) -> Unit
) {
    val wc = state.workingCopy ?: return
    val activeTab = state.activeTab
    var showFindBar by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var pendingCloseDirtyTab by remember { mutableStateOf<EditorTab?>(null) }
    var createDialogMode by remember { mutableStateOf<Boolean?>(null) } // true = folder, false = file

    val statusByPath = remember(state.visibleTreeNodes) {
        state.visibleTreeNodes.associate { it.path to it.status }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                        IconButton(onClick = { onToggleSidebar(null) }) {
                            Icon(
                                imageVector = if (state.isSidebarVisible) Icons.Default.MenuOpen else Icons.Default.Menu,
                                contentDescription = if (state.isSidebarVisible) "Hide File Tree Sidebar" else "Show File Tree Sidebar"
                            )
                        }
                    }
                },
                title = {
                    Column {
                        Text(
                            text = activeTab?.fileName ?: wc.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = activeTab?.relativePath ?: "${wc.name} • Workspace Editor",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    if (activeTab != null) {
                        IconButton(onClick = { showFindBar = !showFindBar; if (!showFindBar) findQuery = "" }) {
                            Icon(Icons.Default.Search, contentDescription = "Find in file")
                        }
                        IconButton(
                            onClick = onSaveActiveTab,
                            enabled = activeTab.isDirty
                        ) {
                            Icon(
                                Icons.Default.Save,
                                contentDescription = "Save file",
                                tint = if (activeTab.isDirty) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            )
                        }
                        IconButton(onClick = {
                            if (activeTab.isDirty) onSaveActiveTab()
                            onDiffActiveFile(File(activeTab.filePath))
                        }) {
                            Icon(Icons.Default.Difference, contentDescription = "Diff Active File")
                        }
                    }
                    IconButton(onClick = {
                        if (state.hasUnsavedChanges) onSaveAllTabs()
                        onOpenCommit()
                    }) {
                        Icon(Icons.Default.Upload, contentDescription = "SVN Commit")
                    }
                }
            )
        },
        bottomBar = {
            // VS Code-style compact bottom status bar
            Surface(
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "${wc.relativeBranch} (r${wc.revision})",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                        if (activeTab != null) {
                            val st = statusByPath[activeTab.filePath] ?: SvnFileStatusType.NORMAL
                            Text(
                                text = if (activeTab.isDirty) "Unsaved • ${st.displayLabel}" else st.displayLabel,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (activeTab != null && !activeTab.isBinaryOrLarge) {
                            val lineCount = activeTab.content.count { it == '\n' } + 1
                            val lang = remember(activeTab.fileName) {
                                CodeHighlighter.detectLanguage(activeTab.fileName)
                            }
                            Text(
                                text = "Ln $lineCount • ${lang.displayName} • UTF-8",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.WrapText,
                            contentDescription = "Toggle Word Wrap",
                            modifier = Modifier
                                .size(18.dp)
                                .clickable { onToggleWordWrap() },
                            tint = if (state.wordWrap) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.7f)
                        )
                    }
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Main Editor Column (Tabs + Optional Find Bar + Code Editor Surface)
            Column(modifier = Modifier.fillMaxSize()) {
                // VS Code Open File Tabs Strip
                if (state.openTabs.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            items(state.openTabs, key = { it.filePath }) { tab ->
                                val isActive = tab.filePath == activeTab?.filePath
                                val tabStatus = statusByPath[tab.filePath] ?: SvnFileStatusType.NORMAL
                                EditorTabChip(
                                    tab = tab,
                                    isActive = isActive,
                                    status = tabStatus,
                                    onSelect = { onSelectTab(tab.filePath) },
                                    onClose = {
                                        if (tab.isDirty) pendingCloseDirtyTab = tab
                                        else onCloseTab(tab.filePath)
                                    }
                                )
                            }
                        }
                    }
                    HorizontalDivider()
                }

                // Quick Find-in-File bar
                if (showFindBar && activeTab != null) {
                    val matchCount = remember(activeTab.content, findQuery) {
                        if (findQuery.isBlank()) 0
                        else Regex.escape(findQuery).toRegex(RegexOption.IGNORE_CASE).findAll(activeTab.content).count()
                    }
                    Surface(tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = findQuery,
                                onValueChange = { findQuery = it },
                                placeholder = { Text("Find in ${activeTab.fileName}...") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "$matchCount",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            IconButton(onClick = { showFindBar = false; findQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Close find")
                            }
                        }
                    }
                    HorizontalDivider()
                }

                // Editor Body or Welcome Empty State
                if (activeTab == null) {
                    Box(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Code,
                                contentDescription = null,
                                modifier = Modifier.size(56.dp),
                                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                            )
                            Text(
                                text = "No Open Files",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Open a file from the Explorer sidebar tree to start editing in tabs.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            if (!state.isSidebarVisible) {
                                Button(onClick = { onToggleSidebar(true) }) {
                                    Icon(Icons.Default.Menu, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Show File Tree Sidebar")
                                }
                            }
                        }
                    }
                } else {
                    CodeEditorSurface(
                        tab = activeTab,
                        wordWrap = state.wordWrap,
                        onContentChange = onUpdateContent,
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    )
                }
            }

            // Dim scrim when sidebar is expanded so tapping outside hides the sidebar cleanly
            AnimatedVisibility(
                visible = state.isSidebarVisible,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.32f))
                        .clickable { onToggleSidebar(false) }
                )
            }

            // Collapsible VS Code Explorer File Tree Sidebar
            AnimatedVisibility(
                visible = state.isSidebarVisible,
                enter = slideInHorizontally(initialOffsetX = { -it }),
                exit = slideOutHorizontally(targetOffsetX = { -it })
            ) {
                Surface(
                    tonalElevation = 6.dp,
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(0.78f)
                ) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            // Sidebar header: EXPLORER + New File / New Folder / Refresh / Collapse
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "EXPLORER",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.sp
                                    )
                                    Text(
                                        text = wc.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { createDialogMode = false },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Default.NoteAdd, contentDescription = "New File", modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { createDialogMode = true },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Default.CreateNewFolder, contentDescription = "New Folder", modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = onRefreshTree,
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = "Refresh Tree", modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { onToggleSidebar(false) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Default.MenuOpen, contentDescription = "Hide Sidebar", modifier = Modifier.size(18.dp))
                                }
                            }

                            OutlinedTextField(
                                value = state.sidebarSearch,
                                onValueChange = onSidebarSearchChange,
                                placeholder = { Text("Search files...", style = MaterialTheme.typography.bodySmall) },
                                singleLine = true,
                                leadingIcon = { Icon(Icons.Default.Search, null, modifier = Modifier.size(16.dp)) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            )

                            HorizontalDivider()

                            LazyColumn(
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                contentPadding = PaddingValues(vertical = 6.dp)
                            ) {
                                items(state.visibleTreeNodes, key = { it.path }) { node ->
                                    SidebarTreeRow(
                                        node = node,
                                        isActiveFile = node.path == activeTab?.filePath,
                                        onClick = {
                                            if (node.isDirectory) onToggleFolder(node.path)
                                            else onOpenFile(File(node.path))
                                        }
                                    )
                                }
                            }
                        }
                        VerticalDivider()
                    }
                }
            }
        }
    }

    // Unsaved changes guard when closing a dirty tab
    pendingCloseDirtyTab?.let { tab ->
        AlertDialog(
            onDismissRequest = { pendingCloseDirtyTab = null },
            title = { Text("Unsaved Changes") },
            text = { Text("Save changes to '${tab.fileName}' before closing tab?") },
            confirmButton = {
                Button(onClick = {
                    onSelectTab(tab.filePath)
                    onSaveActiveTab()
                    onCloseTab(tab.filePath)
                    pendingCloseDirtyTab = null
                }) { Text("Save & Close") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        onCloseTab(tab.filePath)
                        pendingCloseDirtyTab = null
                    }) { Text("Discard", color = MaterialTheme.colorScheme.error) }
                    TextButton(onClick = { pendingCloseDirtyTab = null }) { Text("Cancel") }
                }
            }
        )
    }

    createDialogMode?.let { isDir ->
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { createDialogMode = null },
            title = { Text(if (isDir) "New Folder in ${wc.name}" else "New File in ${wc.name}") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(if (isDir) "Relative folder path (e.g. src/utils)" else "Relative file path (e.g. src/App.kt)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreateItem(wc.localPath, name.trim(), isDir)
                        createDialogMode = null
                    },
                    enabled = name.isNotBlank()
                ) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { createDialogMode = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun EditorTabChip(
    tab: EditorTab,
    isActive: Boolean,
    status: SvnFileStatusType,
    onSelect: () -> Unit,
    onClose: () -> Unit
) {
    val bg = if (isActive) MaterialTheme.colorScheme.surface else Color.Transparent
    val accent = MaterialTheme.colorScheme.primary
    val statusTint = if (status == SvnFileStatusType.NORMAL) MaterialTheme.colorScheme.onSurface else statusColorFor(status)

    Surface(
        color = bg,
        modifier = Modifier
            .clickable(onClick = onSelect)
            .height(40.dp)
    ) {
        Column(verticalArrangement = Arrangement.SpaceBetween) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = tab.fileName,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                    color = statusTint,
                    maxLines = 1
                )
                if (status != SvnFileStatusType.NORMAL) {
                    Text(
                        text = status.code,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = statusTint
                    )
                }
                if (tab.isDirty) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close ${tab.fileName}",
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(if (isActive) accent else Color.Transparent)
            )
        }
    }
}

@Composable
private fun SidebarTreeRow(
    node: WorkspaceTreeNode,
    isActiveFile: Boolean,
    onClick: () -> Unit
) {
    val bg = if (isActiveFile) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f) else Color.Transparent
    val statusColor = if (node.status == SvnFileStatusType.NORMAL) {
        MaterialTheme.colorScheme.onSurface
    } else {
        statusColorFor(node.status)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(bg)
            .clickable(onClick = onClick)
            .padding(
                start = (10 + node.depth * 14).dp,
                end = 10.dp,
                top = 7.dp,
                bottom = 7.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (node.isDirectory) {
            Icon(
                imageVector = if (node.isExpanded) Icons.Default.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Icon(
                imageVector = if (node.isExpanded) Icons.Default.FolderOpen else Icons.Default.Folder,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = Color(0xFFE5A93B)
            )
        } else {
            Spacer(Modifier.width(16.dp))
            Icon(
                imageVector = Icons.Default.Description,
                contentDescription = null,
                modifier = Modifier.size(17.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Text(
            text = node.name,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (isActiveFile || node.status.isActionableChange) FontWeight.SemiBold else FontWeight.Normal,
            color = statusColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        if (node.status != SvnFileStatusType.NORMAL) {
            Text(
                text = node.status.code,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = statusColor
            )
        }
    }
}

@Composable
private fun CodeEditorSurface(
    tab: EditorTab,
    wordWrap: Boolean,
    onContentChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val vScroll = rememberScrollState()
    val hScroll = rememberScrollState()
    val lineCount = remember(tab.content) { tab.content.count { it == '\n' } + 1 }
    val lineNumbersText = remember(lineCount) {
        (1..lineCount).joinToString("\n")
    }

    val editorTextStyle = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontSize = 13.sp,
        lineHeight = 20.sp,
        color = MaterialTheme.colorScheme.onSurface
    )

    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val language = remember(tab.fileName) { CodeHighlighter.detectLanguage(tab.fileName) }
    val palette = if (isDark) CodeHighlightPalette.Dark else CodeHighlightPalette.Light
    val visualTransformation = remember(language, palette, tab.isBinaryOrLarge) {
        if (tab.isBinaryOrLarge) androidx.compose.ui.text.input.VisualTransformation.None
        else CodeHighlighter.createVisualTransformation(language, palette)
    }

    Row(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surface)
            .verticalScroll(vScroll)
            .padding(vertical = 8.dp)
    ) {
        // Monospace Line Number Gutter
        Text(
            text = lineNumbersText,
            style = editorTextStyle.copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                textAlign = TextAlign.End
            ),
            modifier = Modifier
                .width(44.dp)
                .padding(end = 8.dp)
        )

        VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

        val fieldModifier = if (wordWrap) {
            Modifier
                .weight(1f)
                .padding(horizontal = 10.dp)
        } else {
            Modifier
                .weight(1f)
                .horizontalScroll(hScroll)
                .padding(horizontal = 10.dp)
        }

        BasicTextField(
            value = tab.content,
            onValueChange = { if (!tab.isBinaryOrLarge) onContentChange(it) },
            readOnly = tab.isBinaryOrLarge,
            textStyle = editorTextStyle,
            visualTransformation = visualTransformation,
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            modifier = fieldModifier
        )
    }
}
