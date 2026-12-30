package com.droidsvn.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.droidsvn.app.core.highlight.CodeHighlightPalette
import com.droidsvn.app.core.highlight.CodeHighlighter
import com.droidsvn.app.model.SvnBlameLine
import com.droidsvn.app.ui.components.Formatters
import com.droidsvn.app.ui.viewmodel.BlameUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlameViewerScreen(
    state: BlameUiState,
    onBack: () -> Unit,
    onInspectRevisionDiff: (rev: Long) -> Unit
) {
    var selectedLine by remember { mutableStateOf<SvnBlameLine?>(null) }
    val hScroll = rememberScrollState()
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val palette = if (isDark) CodeHighlightPalette.Dark else CodeHighlightPalette.Light
    val language = remember(state.targetOrUrl) { CodeHighlighter.detectLanguage(state.targetOrUrl) }

    val minRev = remember(state.lines) { state.lines.minOfOrNull { it.revision } ?: 1L }
    val maxRev = remember(state.lines) { state.lines.maxOfOrNull { it.revision } ?: 1L }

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
                            text = "${state.lines.size} lines • ${language.displayName} • Tap any line for details",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            )
        }
    ) { padding ->
        when {
            state.isLoading -> {
                Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            state.error != null -> {
                Box(modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(state.error, color = MaterialTheme.colorScheme.error)
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                ) {
                    items(state.lines, key = { it.lineNumber }) { line ->
                        val ageFraction = if (maxRev > minRev) {
                            ((line.revision - minRev).toFloat() / (maxRev - minRev).toFloat()).coerceIn(0f, 1f)
                        } else 0.5f
                        val heatColor = Color(
                            red = 0.12f + 0.15f * ageFraction,
                            green = 0.45f + 0.35f * ageFraction,
                            blue = 0.78f - 0.30f * ageFraction,
                            alpha = 0.85f
                        )
                        val highlighted = remember(line.content, language, palette) {
                            CodeHighlighter.highlight(line.content, language, palette)
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedLine = line }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .height(20.dp)
                                    .background(heatColor)
                            )
                            Text(
                                text = "r${line.revision}",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                textAlign = TextAlign.End,
                                modifier = Modifier.width(42.dp).padding(end = 4.dp)
                            )
                            Text(
                                text = line.author.take(8),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.width(56.dp)
                            )
                            Text(
                                text = line.lineNumber.toString(),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                textAlign = TextAlign.End,
                                modifier = Modifier.width(28.dp).padding(end = 6.dp)
                            )
                            Text(
                                text = highlighted,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                softWrap = false,
                                maxLines = 1,
                                modifier = Modifier
                                    .weight(1f)
                                    .horizontalScroll(hScroll)
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f))
                    }
                }
            }
        }
    }

    selectedLine?.let { line ->
        AlertDialog(
            onDismissRequest = { selectedLine = null },
            title = { Text("Line ${line.lineNumber} • r${line.revision}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Author: ${line.author}", style = MaterialTheme.typography.bodyMedium)
                    Text("Date: ${Formatters.formatDateTime(line.dateMillis)}", style = MaterialTheme.typography.bodySmall)
                    Text(
                        text = line.content,
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            confirmButton = {
                if (line.revision > 1) {
                    TextButton(onClick = {
                        val rev = line.revision
                        selectedLine = null
                        onInspectRevisionDiff(rev)
                    }) {
                        Text("Diff r${line.revision - 1}:r${line.revision}")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedLine = null }) { Text("Close") }
            }
        )
    }
}
