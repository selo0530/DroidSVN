package com.droidsvn.app.data

import android.content.Context
import com.droidsvn.app.model.ActivityRecord
import com.droidsvn.app.model.AppSettings
import com.droidsvn.app.model.SvnBookmark
import com.droidsvn.app.model.WorkingCopy
import com.droidsvn.app.model.WorkingCopySummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

@Serializable
private data class PersistedState(
    val workingCopies: List<WorkingCopy> = emptyList(),
    val bookmarks: List<SvnBookmark> = emptyList(),
    val recentCommitMessages: List<String> = emptyList(),
    val activities: List<ActivityRecord> = emptyList(),
    val settings: AppSettings = AppSettings()
)

class DroidSvnRepository(private val stateFile: File) {

    constructor(context: Context) : this(File(context.filesDir, "droidsvn_state.json"))

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    private val _workingCopies = MutableStateFlow<List<WorkingCopy>>(emptyList())
    val workingCopies: StateFlow<List<WorkingCopy>> = _workingCopies.asStateFlow()

    private val _bookmarks = MutableStateFlow<List<SvnBookmark>>(emptyList())
    val bookmarks: StateFlow<List<SvnBookmark>> = _bookmarks.asStateFlow()

    private val _recentCommitMessages = MutableStateFlow<List<String>>(emptyList())
    val recentCommitMessages: StateFlow<List<String>> = _recentCommitMessages.asStateFlow()

    private val _activities = MutableStateFlow<List<ActivityRecord>>(emptyList())
    val activities: StateFlow<List<ActivityRecord>> = _activities.asStateFlow()

    private val _settings = MutableStateFlow(AppSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    init {
        loadFromDisk()
    }

    @Synchronized
    private fun loadFromDisk() {
        if (!stateFile.exists()) return
        runCatching {
            val loaded = json.decodeFromString<PersistedState>(stateFile.readText())
            _workingCopies.value = loaded.workingCopies
            _bookmarks.value = loaded.bookmarks
            _recentCommitMessages.value = loaded.recentCommitMessages
            _activities.value = loaded.activities
            _settings.value = loaded.settings
        }
    }

    @Synchronized
    private fun saveToDisk() {
        runCatching {
            stateFile.parentFile?.mkdirs()
            val snapshot = PersistedState(
                workingCopies = _workingCopies.value,
                bookmarks = _bookmarks.value,
                recentCommitMessages = _recentCommitMessages.value,
                activities = _activities.value,
                settings = _settings.value
            )
            stateFile.writeText(json.encodeToString(snapshot))
        }
    }

    suspend fun upsertWorkingCopy(wc: WorkingCopy) = withContext(Dispatchers.IO) {
        val current = _workingCopies.value.toMutableList()
        val idx = current.indexOfFirst { it.id == wc.id || it.localPath == wc.localPath }
        if (idx >= 0) {
            current[idx] = wc.copy(id = current[idx].id)
        } else {
            current.add(0, wc)
        }
        _workingCopies.value = current
        saveToDisk()
    }

    suspend fun updateWorkingCopyMeta(
        id: String,
        revision: Long? = null,
        repositoryUrl: String? = null,
        relativeBranch: String? = null,
        summary: WorkingCopySummary? = null
    ) = withContext(Dispatchers.IO) {
        _workingCopies.value = _workingCopies.value.map { wc ->
            if (wc.id == id) {
                wc.copy(
                    revision = revision ?: wc.revision,
                    repositoryUrl = repositoryUrl ?: wc.repositoryUrl,
                    relativeBranch = relativeBranch ?: wc.relativeBranch,
                    summary = summary ?: wc.summary,
                    lastSyncedAt = System.currentTimeMillis()
                )
            } else {
                wc
            }
        }
        saveToDisk()
    }

    suspend fun removeWorkingCopy(id: String, deleteFilesOnDisk: Boolean = false) = withContext(Dispatchers.IO) {
        val target = _workingCopies.value.firstOrNull { it.id == id }
        _workingCopies.value = _workingCopies.value.filterNot { it.id == id }
        if (deleteFilesOnDisk && target != null) {
            runCatching { File(target.localPath).deleteRecursively() }
        }
        saveToDisk()
    }

    suspend fun addBookmark(name: String, url: String) = withContext(Dispatchers.IO) {
        val normalized = url.trim().trimEnd('/')
        val current = _bookmarks.value.toMutableList()
        val existingIdx = current.indexOfFirst { it.url.equals(normalized, ignoreCase = true) }
        val entry = SvnBookmark(
            id = if (existingIdx >= 0) current[existingIdx].id else UUID.randomUUID().toString(),
            name = name.ifBlank { normalized.substringAfterLast('/').ifBlank { normalized } },
            url = normalized,
            lastUsedAt = System.currentTimeMillis()
        )
        if (existingIdx >= 0) {
            current[existingIdx] = entry
        } else {
            current.add(0, entry)
        }
        _bookmarks.value = current.sortedByDescending { it.lastUsedAt }
        saveToDisk()
    }

    suspend fun removeBookmark(id: String) = withContext(Dispatchers.IO) {
        _bookmarks.value = _bookmarks.value.filterNot { it.id == id }
        saveToDisk()
    }

    suspend fun recordCommitMessage(message: String) = withContext(Dispatchers.IO) {
        val trimmed = message.trim()
        if (trimmed.isEmpty()) return@withContext
        val max = _settings.value.maxRecentMessages.coerceIn(5, 50)
        val updated = (listOf(trimmed) + _recentCommitMessages.value.filterNot { it == trimmed }).take(max)
        _recentCommitMessages.value = updated
        saveToDisk()
    }

    suspend fun recordActivity(record: ActivityRecord) = withContext(Dispatchers.IO) {
        _activities.value = (listOf(record) + _activities.value).take(100)
        saveToDisk()
    }

    suspend fun clearActivities() = withContext(Dispatchers.IO) {
        _activities.value = emptyList()
        saveToDisk()
    }

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) = withContext(Dispatchers.IO) {
        _settings.value = transform(_settings.value)
        saveToDisk()
    }
}
