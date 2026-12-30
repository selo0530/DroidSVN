package com.droidsvn.app.data

import com.droidsvn.app.model.DiffViewStyle
import com.droidsvn.app.model.StorageLocation
import com.droidsvn.app.model.WinMergeOrientation
import com.droidsvn.app.model.WorkingCopy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DroidSvnRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun persistsWorkingCopiesCommitMessagesAndDiffSettingsAcrossReload() = runTest {
        val stateFile = File(tempFolder.root, "state.json")
        val repo1 = DroidSvnRepository(stateFile)

        repo1.upsertWorkingCopy(
            WorkingCopy(
                id = "wc-1",
                name = "MyApp",
                localPath = "/tmp/MyApp",
                repositoryUrl = "https://svn.example.com/myapp/trunk",
                repositoryRoot = "https://svn.example.com/myapp",
                relativeBranch = "/trunk",
                revision = 42L,
                storageLocation = StorageLocation.SHARED_PUBLIC
            )
        )
        repo1.recordCommitMessage("Fix login bug")
        repo1.recordCommitMessage("Add WinMerge diff view")
        repo1.recordCommitMessage("Fix login bug") // deduplicate & move to top
        repo1.updateSettings {
            it.copy(
                diffViewStyle = DiffViewStyle.WINMERGE,
                winMergeOrientation = WinMergeOrientation.TOP_BOTTOM
            )
        }

        // Reload from disk into a fresh instance
        val repo2 = DroidSvnRepository(stateFile)
        assertEquals(1, repo2.workingCopies.value.size)
        assertEquals("MyApp", repo2.workingCopies.value.first().name)
        assertEquals(listOf("Fix login bug", "Add WinMerge diff view"), repo2.recentCommitMessages.value)
        assertEquals(DiffViewStyle.WINMERGE, repo2.settings.value.diffViewStyle)
        assertEquals(WinMergeOrientation.TOP_BOTTOM, repo2.settings.value.winMergeOrientation)
    }
}
