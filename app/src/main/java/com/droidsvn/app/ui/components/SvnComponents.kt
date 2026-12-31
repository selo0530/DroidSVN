package com.droidsvn.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.droidsvn.app.R
import com.droidsvn.app.core.svn.AuthPromptRequest
import com.droidsvn.app.core.svn.CredentialsResponse
import com.droidsvn.app.core.svn.SslDecision
import com.droidsvn.app.model.SvnFileStatusType
import com.droidsvn.app.model.SvnOperationEvent
import com.droidsvn.app.ui.theme.LocalSvnColors

@Composable
fun statusColorFor(status: SvnFileStatusType): Color {
    val colors = LocalSvnColors.current
    return when (status) {
        SvnFileStatusType.NORMAL -> colors.statusNormal
        SvnFileStatusType.MODIFIED -> colors.statusModified
        SvnFileStatusType.ADDED -> colors.statusAdded
        SvnFileStatusType.DELETED, SvnFileStatusType.MISSING -> colors.statusDeleted
        SvnFileStatusType.CONFLICTED -> colors.statusConflicted
        SvnFileStatusType.UNVERSIONED -> colors.statusUnversioned
        SvnFileStatusType.IGNORED -> colors.statusIgnored
        SvnFileStatusType.REPLACED -> colors.statusReplaced
        SvnFileStatusType.OBSTRUCTED, SvnFileStatusType.EXTERNAL, SvnFileStatusType.INCOMPLETE -> colors.statusConflicted
    }
}

/**
 * TortoiseSVN-inspired File/Folder Icon with crisp corner overlay status badge
 * (Green check = Normal, Red ! = Modified, Yellow triangle = Conflict, Blue + = Added, etc.)
 */
@Composable
fun SvnStatusOverlayIcon(
    isDirectory: Boolean,
    status: SvnFileStatusType,
    isLocked: Boolean = false,
    size: Dp = 40.dp,
    modifier: Modifier = Modifier
) {
    val badgeColor = statusColorFor(status)
    val badgeIcon = when (status) {
        SvnFileStatusType.NORMAL -> Icons.Default.Check
        SvnFileStatusType.MODIFIED -> Icons.Default.PriorityHigh
        SvnFileStatusType.ADDED -> Icons.Default.Add
        SvnFileStatusType.DELETED, SvnFileStatusType.MISSING -> Icons.Default.Close
        SvnFileStatusType.CONFLICTED -> Icons.Default.Warning
        SvnFileStatusType.UNVERSIONED -> Icons.Default.HelpOutline
        SvnFileStatusType.IGNORED -> Icons.Default.Remove
        SvnFileStatusType.REPLACED -> Icons.Default.SwapHoriz
        else -> Icons.Default.ErrorOutline
    }

    Box(modifier = modifier.size(size)) {
        Icon(
            imageVector = if (isDirectory) Icons.Default.Folder else Icons.Default.Description,
            contentDescription = null,
            tint = if (isDirectory) Color(0xFFE5A93B) else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .size(size * 0.82f)
                .align(Alignment.CenterStart)
        )

        // TortoiseSVN bottom-right status overlay badge
        Box(
            modifier = Modifier
                .size(size * 0.44f)
                .align(Alignment.BottomEnd)
                .clip(CircleShape)
                .background(badgeColor)
                .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = badgeIcon,
                contentDescription = status.displayLabel,
                tint = Color.White,
                modifier = Modifier.size(size * 0.28f)
            )
        }

        // Optional TortoiseSVN lock overlay at top-right
        if (isLocked) {
            Box(
                modifier = Modifier
                    .size(size * 0.36f)
                    .align(Alignment.TopEnd)
                    .clip(CircleShape)
                    .background(LocalSvnColors.current.statusLocked)
                    .border(1.dp, MaterialTheme.colorScheme.surface, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = "Locked",
                    tint = Color.White,
                    modifier = Modifier.size(size * 0.22f)
                )
            }
        }
    }
}

@Composable
fun StatusPill(
    label: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(0.5.dp, color.copy(alpha = 0.35f))
    ) {
        Text(
            text = label,
            color = color,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun DroidSvnLogoBadge(size: Dp = 44.dp, modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(id = R.drawable.ic_launcher_foreground),
        contentDescription = "DroidSVN Logo",
        modifier = modifier.size(size)
    )
}

data class ActiveOperationState(
    val title: String,
    val subtitle: String,
    val isRunning: Boolean,
    val events: List<SvnOperationEvent>,
    val errorMessage: String? = null,
    val resultSummary: String? = null,
    val cleanupRecoveryLabel: String? = null
)

/**
 * TortoiseSVN-style live progress modal adapted for mobile:
 * Streams A/U/D/G/C events live, keeps screen awake during active transfers,
 * lets user cancel mid-flight, and offers one-tap Cleanup & Resume when E155004 occurs.
 */
@Composable
fun TortoiseOperationProgressDialog(
    state: ActiveOperationState,
    onCancel: () -> Unit,
    onCleanupAndResume: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(view, state.isRunning) {
        val previous = view.keepScreenOn
        if (state.isRunning) {
            view.keepScreenOn = true
        }
        onDispose {
            view.keepScreenOn = previous
        }
    }

    val listState = rememberLazyListState()
    LaunchedEffect(state.events.size) {
        if (state.events.isNotEmpty()) {
            listState.animateScrollToItem(state.events.lastIndex)
        }
    }

    Dialog(
        onDismissRequest = { if (!state.isRunning) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !state.isRunning,
            dismissOnClickOutside = !state.isRunning,
            usePlatformDefaultWidth = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .padding(vertical = 16.dp),
            shape = RoundedCornerShape(20.dp),
            tonalElevation = 6.dp,
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (state.isRunning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.5.dp
                        )
                    } else if (state.errorMessage != null) {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(26.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = LocalSvnColors.current.statusNormal,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = state.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (state.isRunning) {
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                Spacer(Modifier.height(12.dp))

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = 280.dp)
                ) {
                    if (state.events.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (state.isRunning) "Contacting Subversion repository..." else "No file events reported.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(state.events) { event ->
                                OperationEventRow(event)
                            }
                        }
                    }
                }

                if (state.errorMessage != null) {
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = state.errorMessage,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                } else if (state.resultSummary != null) {
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        color = LocalSvnColors.current.statusNormal.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = state.resultSummary,
                            color = LocalSvnColors.current.statusNormal,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (state.isRunning) {
                        OutlinedButton(onClick = onCancel) {
                            Text("Cancel")
                        }
                    } else {
                        val recoveryLabel = state.cleanupRecoveryLabel
                        if (state.errorMessage != null && recoveryLabel != null && onCleanupAndResume != null) {
                            TextButton(onClick = onDismiss) {
                                Text("닫기")
                            }
                            Button(onClick = onCleanupAndResume) {
                                Text(recoveryLabel)
                            }
                        } else {
                            Button(onClick = onDismiss) {
                                Text("OK")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun OperationEventRow(event: SvnOperationEvent) {
    val colors = LocalSvnColors.current
    val badgeColor = when {
        event.isError -> MaterialTheme.colorScheme.error
        event.isConflict || event.actionCode == "C" -> colors.statusConflicted
        event.actionCode == "A" -> colors.statusAdded
        event.actionCode == "D" -> colors.statusDeleted
        event.actionCode == "U" || event.actionCode == "G" -> colors.statusNormal
        event.actionCode == "M" -> colors.statusModified
        event.actionCode == "OK" -> colors.statusNormal
        else -> MaterialTheme.colorScheme.primary
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = event.actionCode,
            color = badgeColor,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.width(34.dp)
        )
        Text(
            text = event.actionLabel,
            color = badgeColor,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.width(72.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = if (event.isError) event.path else event.path.substringAfterLast('/'),
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            maxLines = if (event.isError) 2 else 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
fun AuthAndSslPromptHost(
    request: AuthPromptRequest?,
    onSubmitCredentials: (CredentialsResponse?) -> Unit,
    onSubmitSslDecision: (SslDecision) -> Unit
) {
    when (request) {
        is AuthPromptRequest.Credentials -> {
            var username by remember(request) { mutableStateOf(request.suggestedUsername) }
            var password by remember(request) { mutableStateOf("") }
            var sshKeyPath by remember(request) { mutableStateOf("") }
            var saveCredentials by remember(request) { mutableStateOf(true) }

            AlertDialog(
                onDismissRequest = { onSubmitCredentials(null) },
                icon = { Icon(Icons.Default.Lock, contentDescription = null) },
                title = { Text(if (request.isSsh) "SVN+SSH Authentication" else "SVN Authentication") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = request.realm,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (request.previousAttemptFailed) {
                            Text(
                                text = "Authentication failed. Please check your username and password.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it },
                            label = { Text("Username") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text(if (request.isSsh) "Password / Passphrase" else "Password") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (request.isSsh) {
                            OutlinedTextField(
                                value = sshKeyPath,
                                onValueChange = { sshKeyPath = it },
                                label = { Text("SSH Private Key Path (optional)") },
                                placeholder = { Text("/storage/emulated/0/.ssh/id_rsa") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = saveCredentials, onCheckedChange = { saveCredentials = it })
                            Text(
                                text = "Save credentials securely (Android Keystore)",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            onSubmitCredentials(
                                CredentialsResponse(
                                    username = username.trim(),
                                    password = password,
                                    sshKeyPath = sshKeyPath.trim().ifBlank { null },
                                    sshPassphrase = if (sshKeyPath.isNotBlank()) password else null,
                                    saveCredentials = saveCredentials
                                )
                            )
                        },
                        enabled = username.isNotBlank()
                    ) {
                        Text("Sign In")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { onSubmitCredentials(null) }) {
                        Text("Cancel")
                    }
                }
            )
        }

        is AuthPromptRequest.SslCertificate -> {
            AlertDialog(
                onDismissRequest = { onSubmitSslDecision(SslDecision.REJECT) },
                icon = {
                    Icon(
                        Icons.Default.Security,
                        contentDescription = null,
                        tint = LocalSvnColors.current.statusConflicted
                    )
                },
                title = { Text("Verify SSL Certificate") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = request.reason,
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text("Host: ${request.realm}", style = MaterialTheme.typography.labelMedium)
                        Text("Subject: ${request.subject}", style = MaterialTheme.typography.bodySmall)
                        Text("Issuer: ${request.issuer}", style = MaterialTheme.typography.bodySmall)
                        Text("Valid: ${request.validFrom} - ${request.validUntil}", style = MaterialTheme.typography.bodySmall)
                        Text(
                            text = "SHA-256:\n${request.fingerprint}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                },
                confirmButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { onSubmitSslDecision(SslDecision.ACCEPT_TEMPORARY) }) {
                            Text("Once")
                        }
                        Button(
                            onClick = { onSubmitSslDecision(SslDecision.ACCEPT_PERMANENT) },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                        ) {
                            Text("Trust")
                        }
                    }
                },
                dismissButton = {
                    TextButton(onClick = { onSubmitSslDecision(SslDecision.REJECT) }) {
                        Text("Reject")
                    }
                }
            )
        }

        null -> Unit
    }
}

@Composable
fun AppUpdateDialog(
    currentVersionName: String,
    release: com.droidsvn.app.core.update.AppReleaseInfo,
    isDownloading: Boolean,
    isInstalling: Boolean,
    awaitingConfirmation: Boolean,
    downloadedBytes: Long,
    totalBytes: Long,
    downloadedFileExists: Boolean,
    errorMessage: String?,
    onDownloadAndInstall: () -> Unit,
    onInstallDownloaded: () -> Unit,
    onReopenConfirmation: () -> Unit,
    onCancelDownload: () -> Unit,
    onOpenReleasePage: () -> Unit,
    onDismiss: () -> Unit
) {
    val progress = if (totalBytes > 0L) {
        (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
    } else -1f
    val busy = isDownloading || isInstalling

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        icon = { DroidSvnLogoBadge(size = 42.dp) },
        title = {
            Column {
                Text(
                    text = "새 버전 업데이트 (${release.tagName})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "현재 v$currentVersionName → 최신 v${release.versionName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (release.releaseNotes.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp)
                    ) {
                        LazyColumn(modifier = Modifier.padding(10.dp)) {
                            item {
                                Text(
                                    text = release.releaseNotes,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
                if (release.apkSizeBytes > 0L) {
                    Text(
                        text = "APK 크기: ${Formatters.formatFileSize(release.apkSizeBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (isDownloading) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (progress >= 0f) {
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = "다운로드 중... ${Formatters.formatFileSize(downloadedBytes)} / ${Formatters.formatFileSize(totalBytes)} (${(progress * 100).toInt()}%)",
                                style = MaterialTheme.typography.labelSmall
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Text(
                                text = "다운로드 중... ${Formatters.formatFileSize(downloadedBytes)}",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                } else if (isInstalling) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text(
                            text = if (awaitingConfirmation) {
                                "시스템 설치 확인을 기다리는 중... 승인하면 자동으로 설치 후 재시작됩니다."
                            } else {
                                "자동 설치 진행 중... 완료되면 앱이 자동으로 재시작됩니다."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                if (errorMessage != null) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            when {
                isDownloading -> {
                    OutlinedButton(onClick = onCancelDownload) {
                        Text("취소")
                    }
                }
                awaitingConfirmation -> {
                    Button(onClick = onReopenConfirmation) {
                        Text("설치 확인 다시 열기")
                    }
                }
                isInstalling -> {
                    Button(onClick = {}, enabled = false) {
                        Text("설치 중...")
                    }
                }
                downloadedFileExists -> {
                    Button(onClick = onInstallDownloaded) {
                        Text("지금 설치")
                    }
                }
                !release.apkDownloadUrl.isNullOrBlank() -> {
                    Button(onClick = onDownloadAndInstall) {
                        Text("다운로드 및 자동 설치")
                    }
                }
                release.releasePageUrl.isNotBlank() -> {
                    Button(onClick = onOpenReleasePage) {
                        Text("릴리즈 페이지 열기")
                    }
                }
            }
        },
        dismissButton = {
            if (!busy) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (!release.apkDownloadUrl.isNullOrBlank() && release.releasePageUrl.isNotBlank()) {
                        TextButton(onClick = onOpenReleasePage) { Text("웹에서 보기") }
                    }
                    TextButton(onClick = onDismiss) { Text("나중에") }
                }
            }
        }
    )
}
