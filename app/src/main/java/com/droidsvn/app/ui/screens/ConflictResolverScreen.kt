package com.droidsvn.app.ui.screens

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.droidsvn.app.model.ConflictResolutionChoice
import com.droidsvn.app.ui.theme.LocalSvnColors
import com.droidsvn.app.ui.viewmodel.ConflictUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConflictResolverScreen(
    state: ConflictUiState,
    onBack: () -> Unit,
    onResolve: (choice: ConflictResolutionChoice, editedContent: String?) -> Unit
) {
    val item = state.item
    var activeTab by remember { mutableIntStateOf(0) }
    var editedWorking by remember(state.workingContent) { mutableStateOf(state.workingContent) }
    val tabs = listOf("Quick Resolve", "Mine vs Theirs", "Manual Editor")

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
                        Text("Resolve Conflict", fontWeight = FontWeight.Bold)
                        Text(
                            text = item?.relativePath ?: "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            )
        }
    ) { padding ->
        if (state.isLoading || item == null) {
            Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            TabRow(selectedTabIndex = activeTab) {
                tabs.forEachIndexed { idx, label ->
                    Tab(
                        selected = activeTab == idx,
                        onClick = { activeTab = idx },
                        text = { Text(label) }
                    )
                }
            }

            when (activeTab) {
                0 -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            color = LocalSvnColors.current.statusConflicted.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = LocalSvnColors.current.statusConflicted
                                )
                                Text(
                                    text = "Choose how to resolve '${item.name}', or inspect both versions and edit manually.",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }

                        ConflictResolutionChoice.entries.forEach { choice ->
                            Card(
                                onClick = {
                                    onResolve(
                                        choice,
                                        if (choice == ConflictResolutionChoice.WORKING) editedWorking else null
                                    )
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(choice.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            choice.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }

                1 -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ConflictSnippetCard("Mine (Local Working Copy)", state.mineContent)
                        ConflictSnippetCard("Theirs (Incoming Repository)", state.theirsContent)
                        ConflictSnippetCard("Base (Common Ancestor)", state.baseContent)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onResolve(ConflictResolutionChoice.MINE_FULL, null) },
                                modifier = Modifier.weight(1f)
                            ) { Text("Use Mine") }
                            Button(
                                onClick = { onResolve(ConflictResolutionChoice.THEIRS_FULL, null) },
                                modifier = Modifier.weight(1f)
                            ) { Text("Use Theirs") }
                        }
                    }
                }

                else -> {
                    val hasMarkers = editedWorking.contains("<<<<<<<") || editedWorking.contains(">>>>>>>")
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (hasMarkers) {
                            Text(
                                text = "Conflict markers (<<<<<<< / ======= / >>>>>>>) are still present. Remove them before marking resolved.",
                                style = MaterialTheme.typography.labelSmall,
                                color = LocalSvnColors.current.statusConflicted
                            )
                        }
                        OutlinedTextField(
                            value = editedWorking,
                            onValueChange = { editedWorking = it },
                            label = { Text("Resolved file content") },
                            textStyle = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        )
                        Button(
                            onClick = { onResolve(ConflictResolutionChoice.WORKING, editedWorking) },
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(vertical = 12.dp)
                        ) {
                            Text("Save & Mark Resolved")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConflictSnippetCard(title: String, content: String) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(
                text = content.ifBlank { "(empty)" },
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                lineHeight = 15.sp
            )
        }
    }
}
