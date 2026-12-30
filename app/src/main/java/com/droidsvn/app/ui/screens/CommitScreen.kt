package com.droidsvn.app.ui.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Difference
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.droidsvn.app.model.SvnFileStatusType
import com.droidsvn.app.model.SvnStatusItem
import com.droidsvn.app.model.WorkingCopy
import com.droidsvn.app.ui.components.SvnStatusOverlayIcon
import com.droidsvn.app.ui.components.statusColorFor
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommitScreen(
    workingCopy: WorkingCopy,
    allItems: List<SvnStatusItem>,
    recentMessages: List<String>,
    defaultShowUnversioned: Boolean,
    onBack: () -> Unit,
    onPreviewDiff: (File) -> Unit,
    onCommit: (targets: List<File>, message: String, keepLocks: Boolean) -> Unit
) {
    var message by remember { mutableStateOf("") }
    var showUnversioned by remember { mutableStateOf(defaultShowUnversioned) }
    var keepLocks by remember { mutableStateOf(false) }
    var showRecentSheet by remember { mutableStateOf(false) }

    val candidateItems = remember(allItems, showUnversioned) {
        allItems.filter { item ->
            item.effectiveStatus.isActionableChange ||
                (showUnversioned && item.effectiveStatus == SvnFileStatusType.UNVERSIONED)
        }
    }

    val selectedMap = remember(workingCopy.id, candidateItems) {
        mutableStateMapOf<String, Boolean>().apply {
            candidateItems.forEach { item ->
                // TortoiseSVN behavior: versioned changes selected by default, unversioned unchecked by default
                put(item.path, item.effectiveStatus.isActionableChange && item.effectiveStatus != SvnFileStatusType.CONFLICTED)
            }
        }
    }

    val selectedItems = candidateItems.filter { selectedMap[it.path] == true }
    val hasSelectedConflict = selectedItems.any { it.effectiveStatus == SvnFileStatusType.CONFLICTED }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Column {
                        Text("SVN Commit", fontWeight = FontWeight.Bold)
                        Text(
                            text = "${workingCopy.name} (${workingCopy.relativeBranch})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    if (recentMessages.isNotEmpty()) {
                        TextButton(onClick = { showRecentSheet = true }) {
                            Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Recent")
                        }
                    }
                }
            )
        },
        bottomBar = {
            Surface(tonalElevation = 4.dp, shadowElevation = 6.dp) {
                Column(modifier = Modifier.padding(14.dp)) {
                    if (hasSelectedConflict) {
                        Text(
                            text = "Resolve conflicted files before committing.",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                    }
                    Button(
                        onClick = {
                            onCommit(
                                selectedItems.map { File(it.path) },
                                message.trim(),
                                keepLocks
                            )
                            onBack()
                        },
                        enabled = selectedItems.isNotEmpty() && !hasSelectedConflict,
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(vertical = 12.dp)
                    ) {
                        Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Commit ${selectedItems.size} file(s)")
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
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it },
                    label = { Text("Commit message") },
                    placeholder = { Text("Describe what changed and why...") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = showUnversioned, onCheckedChange = { showUnversioned = it })
                        Text("Show unversioned", style = MaterialTheme.typography.bodySmall)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = keepLocks, onCheckedChange = { keepLocks = it })
                        Text("Keep locks", style = MaterialTheme.typography.bodySmall)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Changes (${selectedItems.size}/${candidateItems.size} selected)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row {
                        TextButton(onClick = {
                            candidateItems.forEach { selectedMap[it.path] = true }
                        }) { Text("All") }
                        TextButton(onClick = {
                            candidateItems.forEach { selectedMap[it.path] = false }
                        }) { Text("None") }
                    }
                }
            }

            HorizontalDivider()

            if (candidateItems.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "No modified files to commit.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(candidateItems, key = { it.path }) { item ->
                        val checked = selectedMap[item.path] == true
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedMap[item.path] = !checked }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { selectedMap[item.path] = it }
                            )
                            SvnStatusOverlayIcon(
                                isDirectory = item.isDirectory,
                                status = item.effectiveStatus,
                                isLocked = item.isLocked,
                                size = 34.dp
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.relativePath,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = item.effectiveStatus.displayLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = statusColorFor(item.effectiveStatus)
                                )
                            }
                            if (!item.isDirectory && item.effectiveStatus != SvnFileStatusType.UNVERSIONED) {
                                IconButton(onClick = { onPreviewDiff(File(item.path)) }) {
                                    Icon(Icons.Default.Difference, contentDescription = "View Diff", modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    }
                }
            }
        }
    }

    if (showRecentSheet) {
        ModalBottomSheet(onDismissRequest = { showRecentSheet = false }) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(
                    text = "Recent Commit Messages",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))
                recentMessages.forEach { msg ->
                    Surface(
                        onClick = {
                            message = msg
                            showRecentSheet = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        ListItem(
                            headlineContent = { Text(msg, maxLines = 3, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                    HorizontalDivider()
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}
