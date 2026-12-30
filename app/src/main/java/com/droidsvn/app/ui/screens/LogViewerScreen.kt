package com.droidsvn.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Difference
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.droidsvn.app.model.SvnChangedPath
import com.droidsvn.app.model.SvnLogEntry
import com.droidsvn.app.ui.components.Formatters
import com.droidsvn.app.ui.components.StatusPill
import com.droidsvn.app.ui.theme.LocalSvnColors
import com.droidsvn.app.ui.viewmodel.LogUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogViewerScreen(
    state: LogUiState,
    onBack: () -> Unit,
    onSearchChange: (String) -> Unit,
    onDiffRevision: (urlOrPath: String, startRev: Long, endRev: Long, displayName: String) -> Unit,
    onUpdateToRevision: ((Long) -> Unit)?
) {
    val filtered = remember(state.entries, state.searchQuery) {
        val q = state.searchQuery.trim().lowercase()
        if (q.isEmpty()) state.entries
        else state.entries.filter { entry ->
            entry.revision.toString().contains(q) ||
                entry.author.lowercase().contains(q) ||
                entry.message.lowercase().contains(q) ||
                entry.changedPaths.any { it.path.lowercase().contains(q) }
        }
    }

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
                        Text(state.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = "${filtered.size} revision(s)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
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
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("Search revision, author, message, or path...") },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            )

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
                filtered.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("No log entries found.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filtered, key = { it.revision }) { entry ->
                            LogEntryCard(
                                entry = entry,
                                repositoryRoot = state.repositoryRoot,
                                fallbackTarget = state.targetOrUrl,
                                onDiffWholeRevision = {
                                    if (entry.revision > 1) {
                                        onDiffRevision(
                                            state.targetOrUrl,
                                            entry.revision - 1,
                                            entry.revision,
                                            "r${entry.revision}"
                                        )
                                    }
                                },
                                onDiffChangedPath = { cp ->
                                    if (entry.revision > 1) {
                                        val target = if (!state.repositoryRoot.isNullOrBlank()) {
                                            state.repositoryRoot.trimEnd('/') + cp.path
                                        } else {
                                            state.targetOrUrl
                                        }
                                        onDiffRevision(
                                            target,
                                            entry.revision - 1,
                                            entry.revision,
                                            cp.path.substringAfterLast('/')
                                        )
                                    }
                                },
                                onUpdateToRevision = onUpdateToRevision
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LogEntryCard(
    entry: SvnLogEntry,
    repositoryRoot: String?,
    fallbackTarget: String,
    onDiffWholeRevision: () -> Unit,
    onDiffChangedPath: (SvnChangedPath) -> Unit,
    onUpdateToRevision: ((Long) -> Unit)?
) {
    var expanded by remember { mutableStateOf(false) }
    val colors = LocalSvnColors.current

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusPill(label = "r${entry.revision}", color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.author,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${Formatters.formatDateTime(entry.dateMillis)} (${Formatters.formatRelativeTime(entry.dateMillis)})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = "Expand changed paths"
                )
            }

            Spacer(Modifier.height(8.dp))
            Text(
                text = entry.message.ifBlank { "(no commit message)" },
                style = MaterialTheme.typography.bodyMedium
            )

            if (entry.changedPaths.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "${entry.changedPaths.size} changed path(s) • Tap to inspect",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable { expanded = !expanded }
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(top = 10.dp)) {
                    HorizontalDivider()
                    Spacer(Modifier.height(8.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (entry.revision > 1) {
                            OutlinedButton(
                                onClick = onDiffWholeRevision,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.Difference, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Diff r${entry.revision - 1}:r${entry.revision}", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        if (onUpdateToRevision != null) {
                            OutlinedButton(
                                onClick = { onUpdateToRevision(entry.revision) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.CloudDownload, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Update to r${entry.revision}", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    entry.changedPaths.forEach { cp ->
                        val color = when (cp.type) {
                            'A' -> colors.statusAdded
                            'D' -> colors.statusDeleted
                            'R' -> colors.statusReplaced
                            else -> colors.statusModified
                        }
                        Surface(
                            onClick = { onDiffChangedPath(cp) },
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = cp.type.toString(),
                                    color = color,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = cp.path,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (entry.revision > 1 && (!repositoryRoot.isNullOrBlank() || fallbackTarget.isNotBlank())) {
                                    Icon(
                                        Icons.Default.Difference,
                                        contentDescription = "Diff file",
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
