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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import androidx.compose.ui.unit.dp
import com.droidsvn.app.model.ActivityRecord
import com.droidsvn.app.model.AppSettings
import com.droidsvn.app.model.DiffViewStyle
import com.droidsvn.app.model.SavedCredentialSummary
import com.droidsvn.app.model.ThemeMode
import com.droidsvn.app.model.TrustedCertificateSummary
import com.droidsvn.app.model.WinMergeOrientation
import com.droidsvn.app.ui.components.DroidSvnLogoBadge
import com.droidsvn.app.ui.components.Formatters
import com.droidsvn.app.ui.components.OperationEventRow
import com.droidsvn.app.ui.components.StatusPill
import com.droidsvn.app.ui.theme.LocalSvnColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivityScreen(
    activities: List<ActivityRecord>,
    onClearAll: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Activity Log", fontWeight = FontWeight.Bold) },
                actions = {
                    if (activities.isNotEmpty()) {
                        IconButton(onClick = onClearAll) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = "Clear Activity History")
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (activities.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No SVN operations recorded yet. Checkouts, updates, commits, and merges will appear here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(activities, key = { it.id }) { record ->
                    ActivityRecordCard(record)
                }
            }
        }
    }
}

@Composable
private fun ActivityRecordCard(record: ActivityRecord) {
    var expanded by remember { mutableStateOf(false) }
    val colors = LocalSvnColors.current

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (record.success) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                    contentDescription = null,
                    tint = if (record.success) colors.statusNormal else MaterialTheme.colorScheme.error
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${record.operationName} • ${record.targetName}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = Formatters.formatDateTime(record.completedAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (record.events.isNotEmpty()) {
                    Icon(
                        if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = "Expand events"
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            Text(
                text = record.summary,
                style = MaterialTheme.typography.bodySmall,
                color = if (record.success) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error
            )

            AnimatedVisibility(visible = expanded && record.events.isNotEmpty()) {
                Column(
                    modifier = Modifier.padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    HorizontalDivider()
                    Spacer(Modifier.height(4.dp))
                    record.events.forEach { ev -> OperationEventRow(ev) }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    updateState: com.droidsvn.app.ui.viewmodel.AppUpdateUiState,
    hasSharedStorageAccess: Boolean,
    appPrivatePath: String,
    savedCredentials: List<SavedCredentialSummary>,
    trustedCertificates: List<TrustedCertificateSummary>,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onCheckForUpdates: () -> Unit,
    onOpenUpdateDialog: () -> Unit,
    onRequestSharedStoragePermission: () -> Unit,
    onRemoveCredential: (String) -> Unit,
    onRemoveCertificate: (String) -> Unit,
    onClearAllSecurity: () -> Unit
) {
    var sharedPathDraft by remember(settings.sharedStorageBasePath) { mutableStateOf(settings.sharedStorageBasePath) }
    var repoSlugDraft by remember(settings.updateRepoSlug) { mutableStateOf(settings.updateRepoSlug) }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Settings", fontWeight = FontWeight.Bold) })
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Brand header + Version badge
            Card(shape = RoundedCornerShape(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    DroidSvnLogoBadge(size = 52.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("DroidSVN", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            StatusPill(
                                label = "v${updateState.currentVersionName} (${updateState.currentVersionCode})",
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(
                            text = "TortoiseSVN-inspired Android Subversion client\nPowered by SVNKit 1.10 (http/https/svn/svn+ssh/file)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // App Update Checker & Self-Updater
            SettingsSectionHeader(Icons.Default.CheckCircle, "앱 업데이트 (APK 새 버전 확인)")
            Card(shape = RoundedCornerShape(14.dp)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("현재 설치 버전: v${updateState.currentVersionName}", fontWeight = FontWeight.Medium)
                            val subtitle = updateState.statusMessage
                                ?: updateState.lastCheckedAt?.let { "마지막 확인: ${Formatters.formatRelativeTime(it)}" }
                                ?: "GitHub Releases에서 새 APK 버전을 확인합니다."
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (updateState.availableRelease != null) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (updateState.availableRelease != null) {
                            StatusPill(
                                label = updateState.availableRelease.tagName,
                                color = LocalSvnColors.current.statusNormal
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onCheckForUpdates,
                            enabled = !updateState.isChecking && !updateState.isDownloading && !updateState.isInstalling,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (updateState.isChecking) "확인 중..." else "새 버전 확인")
                        }
                        if (updateState.availableRelease != null) {
                            Button(
                                onClick = onOpenUpdateDialog,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("업데이트 설치")
                            }
                        }
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("앱 시작 시 자동 업데이트 확인", fontWeight = FontWeight.Medium)
                            Text("새 릴리즈가 있으면 홈 화면에 알림 배너 표시", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = settings.autoCheckUpdates,
                            onCheckedChange = { enabled ->
                                onUpdateSettings { it.copy(autoCheckUpdates = enabled) }
                            }
                        )
                    }

                    OutlinedTextField(
                        value = repoSlugDraft,
                        onValueChange = {
                            repoSlugDraft = it
                            onUpdateSettings { s -> s.copy(updateRepoSlug = it.trim()) }
                        },
                        label = { Text("GitHub 업데이트 저장소 (owner/repo)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Storage Settings
            SettingsSectionHeader(Icons.Default.Storage, "Storage & Working Copies")
            Card(shape = RoundedCornerShape(14.dp)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("All Files Access (Shared Storage)", fontWeight = FontWeight.Medium)
                            Text(
                                text = "Allows sharing working copies with external Android IDEs & editors",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusPill(
                            label = if (hasSharedStorageAccess) "Granted" else "Not granted",
                            color = if (hasSharedStorageAccess) LocalSvnColors.current.statusNormal else LocalSvnColors.current.statusConflicted
                        )
                    }
                    if (!hasSharedStorageAccess) {
                        Button(onClick = onRequestSharedStoragePermission, modifier = Modifier.fillMaxWidth()) {
                            Text("Grant All Files Access Permission")
                        }
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Default to Shared Storage", fontWeight = FontWeight.Medium)
                            Text("Use public directory by default on checkout", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = settings.useSharedStorageDefault,
                            onCheckedChange = { enabled ->
                                onUpdateSettings { it.copy(useSharedStorageDefault = enabled) }
                            }
                        )
                    }

                    OutlinedTextField(
                        value = sharedPathDraft,
                        onValueChange = {
                            sharedPathDraft = it
                            onUpdateSettings { s -> s.copy(sharedStorageBasePath = it) }
                        },
                        label = { Text("Shared storage base folder") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(
                        text = "App-private folder:\n$appPrivatePath",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Diff Viewer Settings (Git Diff & WinMerge Side-by-Side / Top-Bottom)
            SettingsSectionHeader(Icons.Default.Storage, "Diff Viewer & Appearance")
            Card(shape = RoundedCornerShape(14.dp)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Default Diff Style", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DiffViewStyle.entries.forEach { style ->
                            FilterChip(
                                selected = settings.diffViewStyle == style,
                                onClick = { onUpdateSettings { it.copy(diffViewStyle = style) } },
                                label = { Text(style.label) }
                            )
                        }
                    }

                    Text("WinMerge Split Layout", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WinMergeOrientation.entries.forEach { orientation ->
                            FilterChip(
                                selected = settings.winMergeOrientation == orientation,
                                onClick = { onUpdateSettings { it.copy(winMergeOrientation = orientation) } },
                                label = {
                                    Text(
                                        if (orientation == WinMergeOrientation.SIDE_BY_SIDE) "좌우 (Side-by-Side)"
                                        else "상하 (Top-Bottom)"
                                    )
                                }
                            )
                        }
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Word wrap in Diff viewer")
                        Switch(
                            checked = settings.diffWordWrap,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(diffWordWrap = v) } }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Show line numbers")
                        Switch(
                            checked = settings.showLineNumbers,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(showLineNumbers = v) } }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Show unversioned files in Commit")
                        Switch(
                            checked = settings.showUnversionedInCommit,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(showUnversionedInCommit = v) } }
                        )
                    }

                    HorizontalDivider()
                    Text("Theme", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = { onUpdateSettings { it.copy(themeMode = mode) } },
                                label = { Text(mode.label) }
                            )
                        }
                    }
                }
            }

            // Saved Credentials & SSL Certificates
            SettingsSectionHeader(Icons.Default.Key, "Saved Credentials (Encrypted)")
            Card(shape = RoundedCornerShape(14.dp)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (savedCredentials.isEmpty()) {
                        Text("No saved SVN credentials.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        savedCredentials.forEach { cred ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(cred.username, fontWeight = FontWeight.SemiBold)
                                    Text(cred.realm, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(onClick = { onRemoveCredential(cred.realm) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Remove credential")
                                }
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }

            SettingsSectionHeader(Icons.Default.Security, "Trusted SSL Certificates")
            Card(shape = RoundedCornerShape(14.dp)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (trustedCertificates.isEmpty()) {
                        Text("No permanently trusted self-signed certificates.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        trustedCertificates.forEach { cert ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(cert.realm, fontWeight = FontWeight.SemiBold)
                                    Text(cert.fingerprint.take(36) + "...", style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
                                }
                                IconButton(onClick = { onRemoveCertificate(cert.realm) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Remove certificate")
                                }
                            }
                            HorizontalDivider()
                        }
                    }
                    if (savedCredentials.isNotEmpty() || trustedCertificates.isNotEmpty()) {
                        OutlinedButton(onClick = onClearAllSecurity, modifier = Modifier.fillMaxWidth()) {
                            Text("Clear All Saved Credentials & Certificates", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SettingsSectionHeader(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
    }
}
