package com.droidsvn.app.data

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.webkit.MimeTypeMap
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.droidsvn.app.model.StorageLocation
import java.io.File

class StorageManager(private val context: Context) {

    fun appPrivateWorkingCopiesDir(): File {
        val base = context.getExternalFilesDir("working_copies") ?: File(context.filesDir, "working_copies")
        if (!base.exists()) base.mkdirs()
        return base
    }

    fun svnConfigDir(): File {
        val dir = File(context.filesDir, "svn_config")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun defaultSharedStorageDir(customBasePath: String = "/storage/emulated/0/DroidSVN"): File {
        val root = File(customBasePath.ifBlank {
            File(Environment.getExternalStorageDirectory(), "DroidSVN").absolutePath
        })
        return root
    }

    fun resolveCheckoutDestination(
        folderName: String,
        storageLocation: StorageLocation,
        sharedBasePath: String
    ): File {
        val sanitized = folderName.trim().replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "working_copy" }
        val parent = when (storageLocation) {
            StorageLocation.APP_PRIVATE -> appPrivateWorkingCopiesDir()
            StorageLocation.SHARED_PUBLIC -> defaultSharedStorageDir(sharedBasePath)
        }
        if (!parent.exists()) parent.mkdirs()
        return File(parent, sanitized)
    }

    fun hasSharedStorageAccess(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun createAllFilesAccessIntent(): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        }
    }

    fun detectStorageLocation(path: String): StorageLocation {
        val appPrivateRoot = appPrivateWorkingCopiesDir().canonicalPath
        val filesRoot = context.filesDir.canonicalPath
        val canonical = runCatching { File(path).canonicalPath }.getOrDefault(path)
        return if (canonical.startsWith(appPrivateRoot) || canonical.startsWith(filesRoot)) {
            StorageLocation.APP_PRIVATE
        } else {
            StorageLocation.SHARED_PUBLIC
        }
    }

    fun createOpenFileIntent(file: File): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val ext = file.extension.lowercase()
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            ?: if (isLikelyTextFile(file)) "text/plain" else "*/*"

        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
    }

    fun createShareFileIntent(file: File, chooserTitle: String = "Share file"): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(shareIntent, chooserTitle)
    }

    fun isLikelyTextFile(file: File): Boolean {
        val textExts = setOf(
            "kt", "kts", "java", "xml", "json", "yaml", "yml", "md", "txt", "gradle",
            "properties", "c", "cpp", "h", "hpp", "py", "js", "ts", "tsx", "jsx", "html",
            "css", "scss", "sh", "bash", "sql", "csv", "toml", "ini", "cfg", "conf",
            "patch", "diff", "gitignore", "svnignore", "rs", "go", "swift", "rb", "php"
        )
        if (file.extension.lowercase() in textExts) return true
        if (file.length() > 2 * 1024 * 1024) return false
        return runCatching {
            file.inputStream().use { stream ->
                val sample = ByteArray(1024)
                val read = stream.read(sample)
                if (read <= 0) true else (0 until read).none { sample[it] == 0.toByte() }
            }
        }.getOrDefault(false)
    }

    fun isValidWorkingCopyDir(dir: File): Boolean {
        return dir.exists() && dir.isDirectory && File(dir, ".svn").exists()
    }
}
