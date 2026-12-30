package com.droidsvn.app.core.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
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

        val updatesDir = File(context.cacheDir, "updates").apply {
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
    }
}
