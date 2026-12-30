package com.droidsvn.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.WrapText
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.ViewColumn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.droidsvn.app.core.highlight.CodeHighlightPalette
import com.droidsvn.app.core.highlight.CodeHighlighter
import com.droidsvn.app.core.highlight.CodeLanguage
import com.droidsvn.app.core.svn.DiffParser
import com.droidsvn.app.model.AppSettings
import com.droidsvn.app.model.DiffFile
import com.droidsvn.app.model.DiffLine
import com.droidsvn.app.model.DiffLineType
import com.droidsvn.app.model.DiffViewStyle
import com.droidsvn.app.model.WinMergeCell
import com.droidsvn.app.model.WinMergeOrientation
import com.droidsvn.app.model.WinMergeRow
import com.droidsvn.app.model.WinMergeRowType
import com.droidsvn.app.ui.components.StatusPill
import com.droidsvn.app.ui.theme.LocalSvnColors
import com.droidsvn.app.ui.viewmodel.DiffUiState
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiffViewerScreen(
    state: DiffUiState,
    settings: AppSettings,
    onBack: () -> Unit,
    onChangeStyle: (DiffViewStyle) -> Unit,
    onChangeWinMergeOrientation: (WinMergeOrientation) -> Unit,
    onToggleWrap: () -> Unit,
    onShareRawDiff: (String) -> Unit
) {
    val colors = LocalSvnColors.current
    val scope = rememberCoroutineScope()
    val files = state.result?.files.orEmpty()
    var selectedFileIndex by remember(files) { mutableIntStateOf(0) }
    val activeFile = files.getOrNull(selectedFileIndex)

    val winMergeRows = remember(activeFile) {
        activeFile?.let { DiffParser.buildWinMergeRows(it) }.orEmpty()
    }
    val diffBlockIndices = remember(winMergeRows) {
        buildList {
            var inBlock = false
            winMergeRows.forEachIndexed { idx, row ->
                val isDiff = row.type == WinMergeRowType.MODIFIED ||
                    row.type == WinMergeRowType.ADDED ||
                    row.type == WinMergeRowType.REMOVED
                if (isDiff && !inBlock) {
                    add(idx)
                    inBlock = true
                } else if (!isDiff) {
                    inBlock = false
                }
            }
        }
    }
    var currentDiffCursor by remember(activeFile) { mutableIntStateOf(-1) }
    var syncTopBottomScroll by remember { mutableStateOf(true) }

    val sideBySideListState = rememberLazyListState()
    val topPaneListState = rememberLazyListState()
    val bottomPaneListState = rememberLazyListState()

    fun jumpToDiff(delta: Int) {
        if (diffBlockIndices.isEmpty()) return
        val next = when {
            currentDiffCursor < 0 -> if (delta >= 0) 0 else diffBlockIndices.lastIndex
            else -> (currentDiffCursor + delta).coerceIn(0, diffBlockIndices.lastIndex)
        }
        currentDiffCursor = next
        val targetRow = diffBlockIndices[next]
        scope.launch {
            if (settings.winMergeOrientation == WinMergeOrientation.SIDE_BY_SIDE) {
                sideBySideListState.animateScrollToItem(targetRow)
            } else {
                topPaneListState.animateScrollToItem(targetRow)
                bottomPaneListState.animateScrollToItem(targetRow)
            }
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
                        Text(
                            text = state.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = state.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            state.result?.let { res ->
                                StatusPill("+${res.totalAdditions}", colors.statusNormal)
                                StatusPill("-${res.totalDeletions}", colors.statusModified)
                            }
                        }
                    }
                },
                actions = {
                    IconButton(onClick = onToggleWrap) {
                        Icon(
                            Icons.AutoMirrored.Filled.WrapText,
                            contentDescription = "Toggle Word Wrap",
                            tint = if (settings.diffWordWrap) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    state.result?.rawDiff?.takeIf { it.isNotBlank() }?.let { raw ->
                        IconButton(onClick = { onShareRawDiff(raw) }) {
                            Icon(Icons.Default.Share, contentDescription = "Share Patch")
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
            // Style & WinMerge Layout Control Bar
            Surface(
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Primary toggle: Git Diff vs WinMerge
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.weight(1f)) {
                            DiffViewStyle.entries.forEachIndexed { idx, style ->
                                SegmentedButton(
                                    selected = settings.diffViewStyle == style,
                                    onClick = { onChangeStyle(style) },
                                    shape = SegmentedButtonDefaults.itemShape(idx, DiffViewStyle.entries.size),
                                    label = { Text(style.label, style = MaterialTheme.typography.labelMedium) }
                                )
                            }
                        }

                        // WinMerge orientation option: 좌우 (Side-by-Side) vs 상하 (Top-Bottom)
                        if (settings.diffViewStyle == DiffViewStyle.WINMERGE) {
                            SingleChoiceSegmentedButtonRow {
                                WinMergeOrientation.entries.forEachIndexed { idx, orientation ->
                                    SegmentedButton(
                                        selected = settings.winMergeOrientation == orientation,
                                        onClick = { onChangeWinMergeOrientation(orientation) },
                                        shape = SegmentedButtonDefaults.itemShape(idx, WinMergeOrientation.entries.size),
                                        icon = {
                                            Icon(
                                                imageVector = if (orientation == WinMergeOrientation.SIDE_BY_SIDE) {
                                                    Icons.Default.ViewColumn
                                                } else {
                                                    Icons.Default.ViewAgenda
                                                },
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
                                        label = { Text(orientation.label, style = MaterialTheme.typography.labelMedium) }
                                    )
                                }
                            }
                        }
                    }

                    // WinMerge navigation bar (Prev/Next diff block + Top/Bottom sync scroll toggle)
                    if (settings.diffViewStyle == DiffViewStyle.WINMERGE && winMergeRows.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = if (diffBlockIndices.isEmpty()) "0 diffs"
                                    else "Diff ${(currentDiffCursor + 1).coerceAtLeast(1)} / ${diffBlockIndices.size}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                IconButton(
                                    onClick = { jumpToDiff(-1) },
                                    enabled = diffBlockIndices.isNotEmpty(),
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Previous Diff")
                                }
                                IconButton(
                                    onClick = { jumpToDiff(1) },
                                    enabled = diffBlockIndices.isNotEmpty(),
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Next Diff")
                                }
                            }

                            if (settings.winMergeOrientation == WinMergeOrientation.TOP_BOTTOM) {
                                FilterChip(
                                    selected = syncTopBottomScroll,
                                    onClick = { syncTopBottomScroll = !syncTopBottomScroll },
                                    leadingIcon = {
                                        Icon(
                                            if (syncTopBottomScroll) Icons.Default.Link else Icons.Default.LinkOff,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = {
                                        Text(
                                            if (syncTopBottomScroll) "스크롤 동기화" else "개별 스크롤",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                )
                            }
                        }
                    }

                    // File selector chips for multi-file diffs
                    if (files.size > 1) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            itemsIndexed(files) { idx, diffFile ->
                                FilterChip(
                                    selected = idx == selectedFileIndex,
                                    onClick = { selectedFileIndex = idx },
                                    label = {
                                        Text(
                                            "${diffFile.path.substringAfterLast('/')} (+${diffFile.additions}/-${diffFile.deletions})",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                )
                            }
                        }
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
                files.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = "No differences found.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                settings.diffViewStyle == DiffViewStyle.GIT_UNIFIED -> {
                    GitUnifiedDiffView(
                        files = files,
                        fontSizeSp = settings.diffFontSizeSp,
                        wordWrap = settings.diffWordWrap,
                        showLineNumbers = settings.showLineNumbers
                    )
                }
                settings.winMergeOrientation == WinMergeOrientation.SIDE_BY_SIDE -> {
                    WinMergeSideBySideView(
                        filePath = activeFile?.path.orEmpty(),
                        rows = winMergeRows,
                        listState = sideBySideListState,
                        fontSizeSp = settings.diffFontSizeSp,
                        wordWrap = settings.diffWordWrap,
                        showLineNumbers = settings.showLineNumbers
                    )
                }
                else -> {
                    WinMergeTopBottomView(
                        filePath = activeFile?.path.orEmpty(),
                        rows = winMergeRows,
                        topListState = topPaneListState,
                        bottomListState = bottomPaneListState,
                        syncScroll = syncTopBottomScroll,
                        fontSizeSp = settings.diffFontSizeSp,
                        wordWrap = settings.diffWordWrap,
                        showLineNumbers = settings.showLineNumbers
                    )
                }
            }
        }
    }
}

@Composable
private fun GitUnifiedDiffView(
    files: List<DiffFile>,
    fontSizeSp: Int,
    wordWrap: Boolean,
    showLineNumbers: Boolean
) {
    val hScroll = rememberScrollState()
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val palette = if (isDark) CodeHighlightPalette.Dark else CodeHighlightPalette.Light

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        files.forEach { file ->
            val language = CodeHighlighter.detectLanguage(file.path)
            item(key = "hdr_${file.path}") {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${file.path} (${language.displayName})",
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "+${file.additions} -${file.deletions}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            itemsIndexed(
                file.lines.filterNot { it.type == DiffLineType.FILE_HEADER },
                key = { idx, _ -> "${file.path}_$idx" }
            ) { _, line ->
                GitDiffLineRow(
                    line = line,
                    language = language,
                    palette = palette,
                    fontSizeSp = fontSizeSp,
                    wordWrap = wordWrap,
                    showLineNumbers = showLineNumbers,
                    hScrollState = hScroll
                )
            }
        }
    }
}

@Composable
private fun GitDiffLineRow(
    line: DiffLine,
    language: CodeLanguage,
    palette: CodeHighlightPalette,
    fontSizeSp: Int,
    wordWrap: Boolean,
    showLineNumbers: Boolean,
    hScrollState: androidx.compose.foundation.ScrollState
) {
    val colors = LocalSvnColors.current
    val (bg, fg, prefix) = when (line.type) {
        DiffLineType.ADDED -> Triple(colors.diffAddedBg, colors.diffAddedText, "+")
        DiffLineType.REMOVED -> Triple(colors.diffRemovedBg, colors.diffRemovedText, "-")
        DiffLineType.HUNK_HEADER -> Triple(colors.diffHunkBg, colors.diffHunkText, "")
        DiffLineType.META -> Triple(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f), MaterialTheme.colorScheme.onSurfaceVariant, "")
        else -> Triple(Color.Transparent, MaterialTheme.colorScheme.onSurface, " ")
    }

    val isCodeLine = line.type == DiffLineType.CONTEXT ||
        line.type == DiffLineType.ADDED ||
        line.type == DiffLineType.REMOVED

    val styledLine = remember(line.content, line.type, language, palette, fg) {
        buildAnnotatedString {
            if (prefix.isNotEmpty()) {
                pushStyle(SpanStyle(color = fg, fontWeight = FontWeight.Bold))
                append(prefix)
                pop()
            }
            val codeStart = length
            append(line.content)
            if (isCodeLine && language != CodeLanguage.PLAIN) {
                CodeHighlighter.analyze(line.content, language).forEach { span ->
                    val s = (codeStart + span.start).coerceIn(codeStart, length)
                    val e = (codeStart + span.end).coerceIn(s, length)
                    if (e > s) addStyle(palette.styleFor(span.type), s, e)
                }
            }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(bg)
            .padding(vertical = 1.5.dp, horizontal = 6.dp),
        verticalAlignment = Alignment.Top
    ) {
        if (showLineNumbers && line.type != DiffLineType.HUNK_HEADER && line.type != DiffLineType.META) {
            Text(
                text = line.oldLineNumber?.toString().orEmpty(),
                fontFamily = FontFamily.Monospace,
                fontSize = (fontSizeSp - 1).coerceAtLeast(9).sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                textAlign = TextAlign.End,
                modifier = Modifier.width(30.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = line.newLineNumber?.toString().orEmpty(),
                fontFamily = FontFamily.Monospace,
                fontSize = (fontSizeSp - 1).coerceAtLeast(9).sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                textAlign = TextAlign.End,
                modifier = Modifier.width(30.dp)
            )
            Spacer(Modifier.width(6.dp))
        }

        val textModifier = if (wordWrap) {
            Modifier.weight(1f)
        } else {
            Modifier
                .weight(1f)
                .horizontalScroll(hScrollState)
        }

        Text(
            text = styledLine,
            color = fg,
            fontFamily = FontFamily.Monospace,
            fontSize = fontSizeSp.sp,
            lineHeight = (fontSizeSp + 5).sp,
            softWrap = wordWrap,
            maxLines = if (wordWrap) Int.MAX_VALUE else 1,
            modifier = textModifier
        )
    }
}

/**
 * WinMerge Side-by-Side (좌우 분할) View:
 * Left pane = Original / BASE, Right pane = Modified / WORKING,
 * plus WinMerge Location Overview Bar on the far right edge.
 */
@Composable
private fun WinMergeSideBySideView(
    filePath: String,
    rows: List<WinMergeRow>,
    listState: LazyListState,
    fontSizeSp: Int,
    wordWrap: Boolean,
    showLineNumbers: Boolean
) {
    val sharedHScroll = rememberScrollState()
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val palette = if (isDark) CodeHighlightPalette.Dark else CodeHighlightPalette.Light
    val language = remember(filePath) { CodeHighlighter.detectLanguage(filePath) }

    Column(modifier = Modifier.fillMaxSize()) {
        // Dual pane header bar
        Surface(color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Text(
                    text = "BASE (원본) • ${filePath.substringAfterLast('/')}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                )
                VerticalDivider(modifier = Modifier.height(16.dp))
                Text(
                    text = "WORKING (수정본)",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                )
                Spacer(Modifier.width(10.dp))
            }
        }
        HorizontalDivider()

        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                itemsIndexed(rows, key = { idx, _ -> "wm_lr_$idx" }) { _, row ->
                    if (row.type == WinMergeRowType.HUNK_DIVIDER) {
                        WinMergeHunkDivider(row.hunkHeader.orEmpty(), fontSizeSp)
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(androidx.compose.foundation.layout.IntrinsicSize.Min)
                        ) {
                            WinMergePaneCell(
                                cell = row.left,
                                rowType = row.type,
                                isLeftPane = true,
                                language = language,
                                palette = palette,
                                fontSizeSp = fontSizeSp,
                                wordWrap = wordWrap,
                                showLineNumbers = showLineNumbers,
                                hScrollState = sharedHScroll,
                                modifier = Modifier.weight(1f).fillMaxHeight()
                            )
                            VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            WinMergePaneCell(
                                cell = row.right,
                                rowType = row.type,
                                isLeftPane = false,
                                language = language,
                                palette = palette,
                                fontSizeSp = fontSizeSp,
                                wordWrap = wordWrap,
                                showLineNumbers = showLineNumbers,
                                hScrollState = sharedHScroll,
                                modifier = Modifier.weight(1f).fillMaxHeight()
                            )
                        }
                    }
                }
            }

            // WinMerge Location Overview Bar (minimap strip)
            WinMergeLocationOverviewBar(
                rows = rows,
                modifier = Modifier.width(10.dp).fillMaxHeight()
            )
        }
    }
}

/**
 * WinMerge Top-Bottom (상하 분할) View:
 * Top pane = Original / BASE, Bottom pane = Modified / WORKING,
 * with synchronized vertical scrolling (toggleable) for effortless mobile portrait reading!
 */
@Composable
private fun WinMergeTopBottomView(
    filePath: String,
    rows: List<WinMergeRow>,
    topListState: LazyListState,
    bottomListState: LazyListState,
    syncScroll: Boolean,
    fontSizeSp: Int,
    wordWrap: Boolean,
    showLineNumbers: Boolean
) {
    val topHScroll = rememberScrollState()
    val bottomHScroll = rememberScrollState()
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val palette = if (isDark) CodeHighlightPalette.Dark else CodeHighlightPalette.Light
    val language = remember(filePath) { CodeHighlighter.detectLanguage(filePath) }

    // Bidirectional synchronized vertical scrolling between Top (BASE) and Bottom (WORKING) panes
    LaunchedEffect(topListState, bottomListState, syncScroll) {
        if (!syncScroll) return@LaunchedEffect
        snapshotFlow { topListState.firstVisibleItemIndex to topListState.firstVisibleItemScrollOffset }
            .distinctUntilChanged()
            .collect { (idx, offset) ->
                if (topListState.isScrollInProgress && !bottomListState.isScrollInProgress) {
                    bottomListState.scrollToItem(idx, offset)
                }
            }
    }
    LaunchedEffect(topListState, bottomListState, syncScroll) {
        if (!syncScroll) return@LaunchedEffect
        snapshotFlow { bottomListState.firstVisibleItemIndex to bottomListState.firstVisibleItemScrollOffset }
            .distinctUntilChanged()
            .collect { (idx, offset) ->
                if (bottomListState.isScrollInProgress && !topListState.isScrollInProgress) {
                    topListState.scrollToItem(idx, offset)
                }
            }
    }

    Row(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
            // TOP PANE: Original / BASE
            Surface(color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "▲ 원본 (BASE) • ${filePath.substringAfterLast('/')}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
            LazyColumn(
                state = topListState,
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
                itemsIndexed(rows, key = { idx, _ -> "wm_top_$idx" }) { _, row ->
                    if (row.type == WinMergeRowType.HUNK_DIVIDER) {
                        WinMergeHunkDivider(row.hunkHeader.orEmpty(), fontSizeSp)
                    } else {
                        WinMergePaneCell(
                            cell = row.left,
                            rowType = row.type,
                            isLeftPane = true,
                            language = language,
                            palette = palette,
                            fontSizeSp = fontSizeSp,
                            wordWrap = wordWrap,
                            showLineNumbers = showLineNumbers,
                            hScrollState = topHScroll,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Center split divider bar
            HorizontalDivider(thickness = 2.dp, color = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))

            // BOTTOM PANE: Modified / WORKING
            Surface(color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f), modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "▼ 수정본 (WORKING) • ${filePath.substringAfterLast('/')}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
            LazyColumn(
                state = bottomListState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                itemsIndexed(rows, key = { idx, _ -> "wm_bot_$idx" }) { _, row ->
                    if (row.type == WinMergeRowType.HUNK_DIVIDER) {
                        WinMergeHunkDivider(row.hunkHeader.orEmpty(), fontSizeSp)
                    } else {
                        WinMergePaneCell(
                            cell = row.right,
                            rowType = row.type,
                            isLeftPane = false,
                            language = language,
                            palette = palette,
                            fontSizeSp = fontSizeSp,
                            wordWrap = wordWrap,
                            showLineNumbers = showLineNumbers,
                            hScrollState = bottomHScroll,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        WinMergeLocationOverviewBar(
            rows = rows,
            modifier = Modifier.width(10.dp).fillMaxHeight()
        )
    }
}

@Composable
private fun WinMergeHunkDivider(header: String, fontSizeSp: Int) {
    val colors = LocalSvnColors.current
    Surface(color = colors.diffHunkBg, modifier = Modifier.fillMaxWidth()) {
        Text(
            text = header,
            color = colors.diffHunkText,
            fontFamily = FontFamily.Monospace,
            fontSize = (fontSizeSp - 1).coerceAtLeast(10).sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun WinMergePaneCell(
    cell: WinMergeCell?,
    rowType: WinMergeRowType,
    isLeftPane: Boolean,
    language: CodeLanguage,
    palette: CodeHighlightPalette,
    fontSizeSp: Int,
    wordWrap: Boolean,
    showLineNumbers: Boolean,
    hScrollState: androidx.compose.foundation.ScrollState,
    modifier: Modifier = Modifier
) {
    val colors = LocalSvnColors.current
    val bgColor = when {
        cell == null -> colors.winMergeEmptySlotBg
        rowType == WinMergeRowType.MODIFIED -> colors.winMergeModifiedBg
        rowType == WinMergeRowType.REMOVED && isLeftPane -> colors.diffRemovedBg
        rowType == WinMergeRowType.ADDED && !isLeftPane -> colors.diffAddedBg
        else -> Color.Transparent
    }
    val fgColor = when {
        cell == null -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
        rowType == WinMergeRowType.REMOVED && isLeftPane -> colors.diffRemovedText
        rowType == WinMergeRowType.ADDED && !isLeftPane -> colors.diffAddedText
        else -> MaterialTheme.colorScheme.onSurface
    }

    Row(
        modifier = modifier
            .background(bgColor)
            .padding(vertical = 1.5.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.Top
    ) {
        if (showLineNumbers) {
            Text(
                text = cell?.lineNumber?.toString() ?: " ",
                fontFamily = FontFamily.Monospace,
                fontSize = (fontSizeSp - 2).coerceAtLeast(9).sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                textAlign = TextAlign.End,
                modifier = Modifier.width(26.dp)
            )
            Spacer(Modifier.width(4.dp))
        }

        val styledText = remember(cell, language, palette, colors.winMergeModifiedInlineBg) {
            if (cell == null) {
                buildAnnotatedString { append(" ") }
            } else {
                buildAnnotatedString {
                    append(cell.text.ifEmpty { " " })
                    if (language != CodeLanguage.PLAIN && cell.text.isNotEmpty()) {
                        CodeHighlighter.analyze(cell.text, language).forEach { span ->
                            val s = span.start.coerceIn(0, cell.text.length)
                            val e = span.end.coerceIn(s, cell.text.length)
                            if (e > s) addStyle(palette.styleFor(span.type), s, e)
                        }
                    }
                    cell.highlightSpans.forEach { span ->
                        val s = span.start.coerceIn(0, cell.text.length)
                        val e = span.endExclusive.coerceIn(s, cell.text.length)
                        if (e > s) {
                            addStyle(
                                SpanStyle(
                                    background = colors.winMergeModifiedInlineBg,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                start = s,
                                end = e
                            )
                        }
                    }
                }
            }
        }

        val textModifier = if (wordWrap) {
            Modifier.weight(1f)
        } else {
            Modifier
                .weight(1f)
                .horizontalScroll(hScrollState)
        }

        Text(
            text = styledText,
            color = fgColor,
            fontFamily = FontFamily.Monospace,
            fontSize = fontSizeSp.sp,
            lineHeight = (fontSizeSp + 4).sp,
            softWrap = wordWrap,
            maxLines = if (wordWrap) Int.MAX_VALUE else 1,
            modifier = textModifier
        )
    }
}

@Composable
private fun WinMergeLocationOverviewBar(
    rows: List<WinMergeRow>,
    modifier: Modifier = Modifier
) {
    val colors = LocalSvnColors.current
    val bgTrack = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    Canvas(modifier = modifier.background(bgTrack)) {
        if (rows.isEmpty()) return@Canvas
        val rowHeight = (size.height / rows.size.toFloat()).coerceAtLeast(2f)
        rows.forEachIndexed { idx, row ->
            val color = when (row.type) {
                WinMergeRowType.MODIFIED -> colors.statusConflicted
                WinMergeRowType.ADDED -> colors.statusNormal
                WinMergeRowType.REMOVED -> colors.statusModified
                else -> null
            }
            if (color != null) {
                val y = (idx.toFloat() / rows.size.toFloat()) * size.height
                drawRect(
                    color = color,
                    topLeft = Offset(1f, y),
                    size = Size(size.width - 2f, rowHeight)
                )
            }
        }
    }
}
