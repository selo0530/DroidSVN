package com.droidsvn.app.core.update

import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

@Serializable
data class AppReleaseInfo(
    val versionName: String,
    val versionCode: Int? = null,
    val tagName: String = "v$versionName",
    val title: String = "DroidSVN $versionName",
    val releaseNotes: String = "",
    val publishedAt: String = "",
    val apkDownloadUrl: String? = null,
    val apkFileName: String = "DroidSVN-$versionName-release.apk",
    val apkSizeBytes: Long = 0L,
    val releasePageUrl: String = ""
)

sealed class UpdateCheckResult {
    data class UpToDate(val currentVersion: String) : UpdateCheckResult()
    data class UpdateAvailable(val release: AppReleaseInfo) : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

sealed class UpdateInstallState {
    data object Idle : UpdateInstallState()
    data class Installing(val targetVersion: String) : UpdateInstallState()
    data class AwaitingConfirmation(
        val targetVersion: String,
        val confirmIntent: Intent
    ) : UpdateInstallState()
    data class Failed(val message: String) : UpdateInstallState()
}

object UpdateInstallBus {
    private val _state = MutableStateFlow<UpdateInstallState>(UpdateInstallState.Idle)
    val state: StateFlow<UpdateInstallState> = _state.asStateFlow()

    fun update(newState: UpdateInstallState) {
        _state.value = newState
    }

    fun reset() {
        _state.value = UpdateInstallState.Idle
    }
}

data class ApkVerificationResult(
    val packageName: String,
    val versionName: String,
    val versionCode: Long
)

@Serializable
private data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("published_at") val publishedAt: String = "",
    val assets: List<GitHubAssetDto> = emptyList()
)

@Serializable
private data class GitHubAssetDto(
    val name: String = "",
    val size: Long = 0L,
    @SerialName("browser_download_url") val browserDownloadUrl: String = ""
)

@Serializable
private data class FallbackVersionManifestDto(
    val versionName: String = "",
    val versionCode: Int? = null,
    val title: String = "",
    val releaseNotes: String = "",
    val publishedAt: String = "",
    val apkUrl: String? = null,
    val apkFileName: String? = null,
    val apkSizeBytes: Long = 0L,
    val releasePageUrl: String = ""
)

object VersionComparator {
    fun normalize(raw: String): String =
        raw.trim().removePrefix("v").removePrefix("V").substringBefore('-').substringBefore('+')

    fun compare(v1: String, v2: String): Int {
        val p1 = normalize(v1).split('.').map { it.toIntOrNull() ?: 0 }
        val p2 = normalize(v2).split('.').map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(p1.size, p2.size)
        for (i in 0 until maxLen) {
            val a = p1.getOrElse(i) { 0 }
            val b = p2.getOrElse(i) { 0 }
            if (a != b) return a.compareTo(b)
        }
        return 0
    }

    fun isNewer(
        remoteVersionName: String,
        remoteVersionCode: Int?,
        currentVersionName: String,
        currentVersionCode: Int
    ): Boolean {
        if (remoteVersionCode != null && remoteVersionCode > currentVersionCode) {
            return true
        }
        if (remoteVersionName.isBlank()) return false
        return compare(remoteVersionName, currentVersionName) > 0
    }
}

class AppUpdateManager(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }
    private val updaterPrefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    suspend fun checkForUpdate(
        currentVersionName: String,
        currentVersionCode: Int,
        repoSlug: String = DEFAULT_REPO_SLUG
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val cleanSlug = repoSlug.trim().trim('/')
        if (cleanSlug.isBlank() || !cleanSlug.contains('/')) {
            return@withContext UpdateCheckResult.Error("Invalid GitHub repository format (expected owner/repo)")
        }

        val manifestUrl = "https://raw.githubusercontent.com/$cleanSlug/main/version.json"
        val releaseApiUrl = "https://api.github.com/repos/$cleanSlug/releases/latest"

        // Fetch fallback manifest helper
        fun fetchManifestRelease(): AppReleaseInfo? {
            val resp = httpGetString(manifestUrl, currentVersionName)
            if (resp.statusCode != 200 || resp.body == null) return null
            val dto = runCatching { json.decodeFromString<FallbackVersionManifestDto>(resp.body) }.getOrNull()
                ?: return null
            val ver = VersionComparator.normalize(dto.versionName)
            if (ver.isBlank()) return null
            return AppReleaseInfo(
                versionName = ver,
                versionCode = dto.versionCode,
                tagName = "v$ver",
                title = dto.title.ifBlank { "DroidSVN v$ver" },
                releaseNotes = dto.releaseNotes.trim(),
                publishedAt = dto.publishedAt,
                apkDownloadUrl = dto.apkUrl?.takeIf { it.isNotBlank() },
                apkFileName = dto.apkFileName?.takeIf { it.isNotBlank() } ?: "DroidSVN-$ver-release.apk",
                apkSizeBytes = dto.apkSizeBytes,
                releasePageUrl = dto.releasePageUrl.ifBlank { "https://github.com/$cleanSlug/releases" }
            )
        }

        // 1. Primary: GitHub Releases latest API
        val releaseResp = httpGetString(releaseApiUrl, currentVersionName)
        if (releaseResp.statusCode == 200 && releaseResp.body != null) {
            val ghResult = parseGitHubRelease(
                body = releaseResp.body,
                currentVersionName = currentVersionName,
                currentVersionCode = currentVersionCode
            )
            if (ghResult is UpdateCheckResult.UpdateAvailable) {
                // If the GitHub Release has no uploaded binary asset, enrich with direct apkUrl from version.json!
                if (ghResult.release.apkDownloadUrl.isNullOrBlank()) {
                    val manifest = fetchManifestRelease()
                    if (manifest != null &&
                        !manifest.apkDownloadUrl.isNullOrBlank() &&
                        VersionComparator.compare(manifest.versionName, ghResult.release.versionName) >= 0
                    ) {
                        return@withContext UpdateCheckResult.UpdateAvailable(
                            ghResult.release.copy(
                                versionName = manifest.versionName,
                                versionCode = manifest.versionCode,
                                tagName = manifest.tagName,
                                apkDownloadUrl = manifest.apkDownloadUrl,
                                apkFileName = manifest.apkFileName,
                                apkSizeBytes = manifest.apkSizeBytes.takeIf { it > 0L } ?: ghResult.release.apkSizeBytes
                            )
                        )
                    }
                }
                return@withContext ghResult
            }
            if (ghResult is UpdateCheckResult.UpToDate) {
                // Also check if version.json has a newer hotfix release with a direct APK URL
                val manifest = fetchManifestRelease()
                if (manifest != null &&
                    VersionComparator.isNewer(manifest.versionName, manifest.versionCode, currentVersionName, currentVersionCode)
                ) {
                    return@withContext UpdateCheckResult.UpdateAvailable(manifest)
                }
                return@withContext ghResult
            }
        }

        // 2. Fallback: raw version.json on main branch (when no GitHub Release exists or rate-limited)
        val manifest = fetchManifestRelease()
        if (manifest != null) {
            return@withContext if (
                VersionComparator.isNewer(manifest.versionName, manifest.versionCode, currentVersionName, currentVersionCode)
            ) {
                UpdateCheckResult.UpdateAvailable(manifest)
            } else {
                UpdateCheckResult.UpToDate(currentVersionName)
            }
        }

        if (releaseResp.statusCode == 404) {
            return@withContext UpdateCheckResult.UpToDate(currentVersionName)
        }

        UpdateCheckResult.Error(
            releaseResp.error ?: "Update check failed (HTTP ${releaseResp.statusCode})"
        )
    }

    suspend fun downloadApk(
        release: AppReleaseInfo,
        currentVersionName: String,
        cancelFlag: AtomicBoolean = AtomicBoolean(false),
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> }
    ): File = withContext(Dispatchers.IO) {
        val downloadUrl = release.apkDownloadUrl?.takeIf { it.isNotBlank() }
            ?: error("No direct APK download URL is attached to this release.")

        val updatesDir = updatesDirectory().apply {
            mkdirs()
            // Clean previous cached APKs
            listFiles()?.forEach { it.delete() }
        }
        val safeFileName = release.apkFileName
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .let { if (it.endsWith(".apk", ignoreCase = true)) it else "$it.apk" }
        val targetFile = File(updatesDir, safeFileName)
        val tempFile = File(updatesDir, "$safeFileName.part")

        val conn = openFollowingRedirects(downloadUrl, currentVersionName, acceptHeader = "*/*")
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                error("APK download failed (HTTP $code)")
            }
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: release.apkSizeBytes
            var downloaded = 0L
            conn.inputStream.use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        if (cancelFlag.get()) {
                            tempFile.delete()
                            error("Download cancelled")
                        }
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        onProgress(downloaded, total)
                    }
                    output.flush()
                }
            }

            if (!isValidApkZipHeader(tempFile)) {
                tempFile.delete()
                error("Downloaded file is not a valid Android APK package.")
            }

            if (targetFile.exists()) targetFile.delete()
            check(tempFile.renameTo(targetFile)) { "Failed to finalize downloaded APK file." }
            targetFile
        } finally {
            conn.disconnect()
        }
    }

    fun canRequestPackageInstalls(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun createUnknownSourcesPermissionIntent(): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }

    fun createInstallApkIntent(apkFile: File): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    /**
     * Verifies that the downloaded APK belongs to DroidSVN, has a strictly newer versionCode,
     * and is signed with the exact same release certificate as the currently installed app.
     */
    @Suppress("DEPRECATION")
    fun verifyApkForSelfUpdate(
        apkFile: File,
        expectedVersionName: String? = null
    ): ApkVerificationResult {
        require(apkFile.exists() && apkFile.length() > 1024L) {
            "다운로드된 APK 파일을 찾을 수 없습니다."
        }
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val nextInfo = pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
            ?: error("다운로드된 APK 패키지를 읽을 수 없습니다.")
        val ownInfo = pm.getPackageInfo(context.packageName, flags)

        if (nextInfo.packageName != ownInfo.packageName) {
            error("패키지 이름이 일치하지 않습니다 (${nextInfo.packageName}).")
        }

        val ownCode = packageVersionCode(ownInfo)
        val nextCode = packageVersionCode(nextInfo)
        if (nextCode <= ownCode) {
            error("설치할 APK 버전($nextCode)이 현재 버전($ownCode)보다 높지 않습니다.")
        }

        val nextVersionName = nextInfo.versionName.orEmpty()
        if (!expectedVersionName.isNullOrBlank() &&
            nextVersionName.isNotBlank() &&
            VersionComparator.normalize(nextVersionName) != VersionComparator.normalize(expectedVersionName)
        ) {
            error("APK 버전($nextVersionName)이 릴리즈 버전($expectedVersionName)과 일치하지 않습니다.")
        }

        val ownSigners = extractSignerDigests(ownInfo)
        val nextSigners = extractSignerDigests(nextInfo)
        if (ownSigners.isEmpty() || ownSigners != nextSigners) {
            error("APK 서명 인증서가 현재 설치된 앱과 일치하지 않아 자동 업데이트할 수 없습니다.")
        }

        return ApkVerificationResult(
            packageName = nextInfo.packageName,
            versionName = nextVersionName.ifBlank { expectedVersionName.orEmpty() },
            versionCode = nextCode
        )
    }

    /**
     * Installs the verified APK using Android's PackageInstaller session API:
     * - On Android 12+ (API 31+), requests USER_ACTION_NOT_REQUIRED so once DroidSVN is the
     *   installer-of-record, updates apply silently without confirmation prompts.
     * - Commits with a PendingIntent targeting the main Activity (with BAL opt-in on API 34+)
     *   plus ACTION_MY_PACKAGE_REPLACED receiver fallback so the app restarts automatically.
     */
    suspend fun installApkWithSession(
        apkFile: File,
        currentVersionName: String,
        expectedVersionName: String? = null,
        resultActivityClass: Class<*>
    ) = withContext(Dispatchers.IO) {
        val verified = verifyApkForSelfUpdate(apkFile, expectedVersionName)
        val targetVersion = verified.versionName.ifBlank { expectedVersionName.orEmpty() }

        abandonOldSessions()

        UpdateInstallBus.update(UpdateInstallState.Installing(targetVersion))
        updaterPrefs.edit()
            .putString(KEY_UPDATE_FROM, currentVersionName)
            .putString(KEY_UPDATE_TARGET, targetVersion)
            .putBoolean(KEY_PENDING_AUTO_RESTART, true)
            .commit()

        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(apkFile.length())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                setPackageSource(PackageInstaller.PACKAGE_SOURCE_OTHER)
            }
        }

        var sessionId = -1
        var committed = false
        try {
            sessionId = installer.createSession(params)
            installer.openSession(sessionId).use { session ->
                FileInputStream(apkFile).use { input ->
                    session.openWrite("droidsvn-update.apk", 0L, apkFile.length()).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                        }
                        session.fsync(output)
                    }
                }

                val callbackIntent = Intent(context, resultActivityClass).apply {
                    action = ACTION_PACKAGE_INSTALL_STATUS
                    setPackage(context.packageName)
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP
                    )
                }
                val mutableFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    PendingIntent.FLAG_MUTABLE
                } else {
                    0
                }
                val pendingIntentFlags = PendingIntent.FLAG_UPDATE_CURRENT or mutableFlag
                val pendingIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    val options = ActivityOptions.makeBasic()
                        .setPendingIntentCreatorBackgroundActivityStartMode(
                            ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                        )
                        .toBundle()
                    PendingIntent.getActivity(context, sessionId, callbackIntent, pendingIntentFlags, options)
                } else {
                    PendingIntent.getActivity(context, sessionId, callbackIntent, pendingIntentFlags)
                }

                session.commit(pendingIntent.intentSender)
                committed = true
            }
        } catch (e: Exception) {
            if (sessionId >= 0 && !committed) {
                runCatching { installer.abandonSession(sessionId) }
            }
            clearPendingUpdateFlags()
            val msg = e.message?.takeIf { it.isNotBlank() } ?: "업데이트 설치 세션을 시작하지 못했습니다."
            UpdateInstallBus.update(UpdateInstallState.Failed(msg))
            throw e
        }
    }

    /**
     * Handles PackageInstaller status callbacks delivered to MainActivity.
     * Returns true if the intent was a PackageInstaller callback.
     */
    fun handleInstallStatusIntent(
        intent: Intent?,
        launcherContext: Context = context
    ): Boolean {
        if (intent == null || intent.action != ACTION_PACKAGE_INSTALL_STATUS) return false
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val statusMessage = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
        val targetVersion = updaterPrefs.getString(KEY_UPDATE_TARGET, "").orEmpty()

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmIntent = extractParcelableIntent(intent, Intent.EXTRA_INTENT)
                if (confirmIntent == null) {
                    clearPendingUpdateFlags()
                    UpdateInstallBus.update(UpdateInstallState.Failed("시스템 설치 확인 창을 열 수 없습니다."))
                    return true
                }
                UpdateInstallBus.update(
                    UpdateInstallState.AwaitingConfirmation(
                        targetVersion = targetVersion,
                        confirmIntent = confirmIntent
                    )
                )
                runCatching {
                    val launch = Intent(confirmIntent)
                    if (launcherContext === context) {
                        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    launcherContext.startActivity(launch)
                }.onFailure {
                    UpdateInstallBus.update(
                        UpdateInstallState.Failed("설치 확인 화면을 열지 못했습니다: ${it.message}")
                    )
                }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                // New process has launched MainActivity via PendingIntent; clear pending flag and temp files.
                updaterPrefs.edit().putBoolean(KEY_PENDING_AUTO_RESTART, false).commit()
                cleanupAfterUpdate()
                UpdateInstallBus.reset()
            }
            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                clearPendingUpdateFlags()
                UpdateInstallBus.update(UpdateInstallState.Failed("업데이트 설치가 취소되었습니다."))
            }
            PackageInstaller.STATUS_FAILURE_STORAGE -> {
                clearPendingUpdateFlags()
                UpdateInstallBus.update(UpdateInstallState.Failed("기기 저장 공간이 부족하여 업데이트할 수 없습니다."))
            }
            PackageInstaller.STATUS_FAILURE_CONFLICT,
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> {
                clearPendingUpdateFlags()
                UpdateInstallBus.update(
                    UpdateInstallState.Failed(
                        "패키지 또는 서명이 호환되지 않습니다${statusMessage?.let { " ($it)" }.orEmpty()}"
                    )
                )
            }
            else -> {
                clearPendingUpdateFlags()
                UpdateInstallBus.update(
                    UpdateInstallState.Failed(
                        statusMessage?.takeIf { it.isNotBlank() }
                            ?: "업데이트 설치에 실패했습니다 (상태 코드: $status)"
                    )
                )
            }
        }
        return true
    }

    /**
     * Called from ACTION_MY_PACKAGE_REPLACED after Android finishes replacing DroidSVN.
     * Cleans up cached APKs/sessions and relaunches MainActivity if not already triggered.
     */
    fun onPackageReplaced() {
        cleanupAfterUpdate()
        val shouldRestart = updaterPrefs.getBoolean(KEY_PENDING_AUTO_RESTART, false)
        if (!shouldRestart) return
        updaterPrefs.edit().putBoolean(KEY_PENDING_AUTO_RESTART, false).commit()
        val launchIntent = createAppLaunchIntent() ?: return
        runCatching {
            context.startActivity(launchIntent)
        }
    }

    /**
     * Consumes the saved pre-update version marker on app startup and returns a user-facing
     * confirmation message if the app was just upgraded.
     */
    fun consumePostUpdateMessage(currentVersionName: String): String? {
        val from = updaterPrefs.getString(KEY_UPDATE_FROM, "").orEmpty()
        if (from.isBlank()) return null
        if (VersionComparator.normalize(from) == VersionComparator.normalize(currentVersionName)) {
            return null
        }
        clearPendingUpdateFlags()
        cleanupAfterUpdate()
        return "DroidSVN v$from → v$currentVersionName 자동 업데이트 완료!"
    }

    fun cleanupAfterUpdate() {
        runCatching {
            updatesDirectory().listFiles()?.forEach { it.delete() }
        }
        abandonOldSessions()
    }

    private fun clearPendingUpdateFlags() {
        updaterPrefs.edit()
            .remove(KEY_UPDATE_FROM)
            .remove(KEY_UPDATE_TARGET)
            .remove(KEY_PENDING_AUTO_RESTART)
            .commit()
    }

    private fun abandonOldSessions() {
        runCatching {
            val installer = context.packageManager.packageInstaller
            installer.mySessions.forEach { info ->
                runCatching { installer.abandonSession(info.sessionId) }
            }
        }
    }

    private fun createAppLaunchIntent(): Intent? {
        return context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
        }
    }

    private fun updatesDirectory(): File = File(context.cacheDir, "updates")

    @Suppress("DEPRECATION")
    private fun extractParcelableIntent(source: Intent, key: String): Intent? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            source.getParcelableExtra(key, Intent::class.java)
        } else {
            source.getParcelableExtra(key)
        }
    }

    @Suppress("DEPRECATION")
    private fun packageVersionCode(info: PackageInfo): Long {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            info.versionCode.toLong()
        }
    }

    @Suppress("DEPRECATION")
    private fun extractSignerDigests(info: PackageInfo): Set<String> {
        val signatures: List<Signature> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val certs = info.signingInfo?.apkContentsSigners?.toList().orEmpty()
            certs.ifEmpty { info.signatures?.toList().orEmpty() }
        } else {
            info.signatures?.toList().orEmpty()
        }
        return signatures.mapTo(LinkedHashSet()) { sig ->
            sha256Hex(sig.toByteArray())
        }
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it) }

    private fun parseGitHubRelease(
        body: String,
        currentVersionName: String,
        currentVersionCode: Int
    ): UpdateCheckResult {
        val dto = runCatching { json.decodeFromString<GitHubReleaseDto>(body) }.getOrElse {
            return UpdateCheckResult.Error("Failed to parse release info: ${it.message}")
        }
        val remoteVersion = VersionComparator.normalize(dto.tagName.ifBlank { dto.name })
        if (!VersionComparator.isNewer(remoteVersion, null, currentVersionName, currentVersionCode)) {
            return UpdateCheckResult.UpToDate(currentVersionName)
        }
        val apkAsset = dto.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
        val info = AppReleaseInfo(
            versionName = remoteVersion,
            tagName = dto.tagName.ifBlank { "v$remoteVersion" },
            title = dto.name.ifBlank { "DroidSVN v$remoteVersion" },
            releaseNotes = dto.body.trim(),
            publishedAt = dto.publishedAt,
            apkDownloadUrl = apkAsset?.browserDownloadUrl?.takeIf { it.isNotBlank() },
            apkFileName = apkAsset?.name?.takeIf { it.isNotBlank() } ?: "DroidSVN-$remoteVersion-release.apk",
            apkSizeBytes = apkAsset?.size ?: 0L,
            releasePageUrl = dto.htmlUrl
        )
        return UpdateCheckResult.UpdateAvailable(info)
    }

    private data class HttpResponse(val statusCode: Int, val body: String?, val error: String? = null)

    private fun httpGetString(urlString: String, currentVersion: String): HttpResponse {
        return try {
            val conn = openFollowingRedirects(urlString, currentVersion, acceptHeader = "application/vnd.github+json, application/json")
            try {
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val text = stream?.bufferedReader()?.use { it.readText() }
                HttpResponse(code, text)
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            HttpResponse(-1, null, e.message ?: e.javaClass.simpleName)
        }
    }

    private fun openFollowingRedirects(
        urlString: String,
        currentVersion: String,
        acceptHeader: String = "*/*"
    ): HttpURLConnection {
        var currentUrl = urlString
        var redirects = 0
        while (redirects < 6) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 60_000
                instanceFollowRedirects = false
                setRequestProperty("Accept", acceptHeader)
                setRequestProperty("User-Agent", "DroidSVN/$currentVersion (Android)")
            }
            val code = conn.responseCode
            if (code in setOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) error("Redirect without Location header")
                currentUrl = URL(URL(currentUrl), location).toString()
                redirects++
            } else {
                return conn
            }
        }
        error("Too many HTTP redirects")
    }

    private fun isValidApkZipHeader(file: File): Boolean {
        if (!file.exists() || file.length() < 1024) return false
        return runCatching {
            file.inputStream().use { input ->
                val header = ByteArray(4)
                input.read(header) == 4 &&
                    header[0] == 0x50.toByte() && // 'P'
                    header[1] == 0x4B.toByte() && // 'K'
                    header[2] == 0x03.toByte() &&
                    header[3] == 0x04.toByte()
            }
        }.getOrDefault(false)
    }

    companion object {
        const val DEFAULT_REPO_SLUG = "selo0530/DroidSVN"
        const val ACTION_PACKAGE_INSTALL_STATUS = "com.droidsvn.app.action.PACKAGE_INSTALL_STATUS"
        private const val PREFS_NAME = "droidsvn_updater"
        private const val KEY_UPDATE_FROM = "update_from_version"
        private const val KEY_UPDATE_TARGET = "update_target_version"
        private const val KEY_PENDING_AUTO_RESTART = "pending_auto_restart"
    }
}
