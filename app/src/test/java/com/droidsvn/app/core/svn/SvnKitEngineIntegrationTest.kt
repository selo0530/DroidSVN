package com.droidsvn.app.core.svn

import com.droidsvn.app.model.ConflictResolutionChoice
import com.droidsvn.app.model.SvnFileStatusType
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.tmatesoft.svn.core.io.SVNRepositoryFactory
import java.io.File

/**
 * End-to-end integration tests running SvnKitEngine against a real local FSFS Subversion repository.
 */
class SvnKitEngineIntegrationTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun fullTortoiseSvnWorkflow_checkoutCommitDiffLogBlameBranchSwitchConflictResolve() = runTest {
        val engine = SvnKitEngine(credentialStore = InMemoryCredentialStore())

        // 1. Create a real local Subversion repository & standard trunk/branches/tags layout
        val repoDir = tempFolder.newFolder("svn-repo")
        val repoUrl = SVNRepositoryFactory.createLocalRepository(repoDir, true, false).toString()
        engine.remoteMkdir("$repoUrl/trunk", "Create trunk")
        engine.remoteMkdir("$repoUrl/branches", "Create branches")
        engine.remoteMkdir("$repoUrl/tags", "Create tags")

        // 2. Repo Browser listing
        val rootEntries = engine.browseRepo(repoUrl)
        assertEquals(listOf("branches", "tags", "trunk"), rootEntries.map { it.name })

        // 3. Checkout trunk into WC #1
        val wc1 = File(tempFolder.root, "wc1")
        val wcInfo = engine.checkout("$repoUrl/trunk", wc1)
        assertEquals("/trunk", wcInfo.relativeBranch)
        assertTrue(File(wc1, ".svn").exists())

        // 4. Add & Commit initial files
        val readme = File(wc1, "README.md").apply { writeText("Line 1\nLine 2\nLine 3\n") }
        val ignoredFile = File(wc1, "temp.log").apply { writeText("debug") }
        engine.add(listOf(readme))
        val statusBeforeCommit = engine.status(wc1)
        assertEquals(
            SvnFileStatusType.ADDED,
            statusBeforeCommit.first { it.name == "README.md" }.effectiveStatus
        )
        assertEquals(
            SvnFileStatusType.UNVERSIONED,
            statusBeforeCommit.first { it.name == "temp.log" }.effectiveStatus
        )

        engine.addToIgnore(ignoredFile)
        val c1 = engine.commit(listOf(wc1), "Add README and ignore temp.log")
        assertFalse(c1.isEmpty)
        assertTrue(c1.newRevision >= 4L)

        // 5. Modify file -> check status, Unified Diff, WinMerge rows, Create Patch, then Commit
        readme.writeText("Line 1\nLine 2 updated\nLine 3\nLine 4 added\n")
        val diff = engine.diffWorkingCopy(readme)
        assertEquals(1, diff.files.size)
        assertEquals(2, diff.totalAdditions)
        assertEquals(1, diff.totalDeletions)
        val wmRows = DiffParser.buildWinMergeRows(diff.files.first())
        assertTrue(wmRows.any { it.left?.text == "Line 2" && it.right?.text == "Line 2 updated" })

        val patchFile = engine.createPatch(readme, File(tempFolder.root, "out.patch"))
        assertTrue(patchFile.exists() && patchFile.readText().contains("Line 2 updated"))

        val c2 = engine.commit(listOf(readme), "Update line 2 and add line 4")
        assertTrue(c2.newRevision > c1.newRevision)

        // 6. Log & Blame
        val logEntries = engine.log(wc1.absolutePath, limit = 10)
        assertTrue(logEntries.any { it.message.contains("Update line 2") })
        val blameLines = engine.blame(readme.absolutePath)
        assertEquals(4, blameLines.size)
        assertEquals(c2.newRevision, blameLines[1].revision)

        // 7. Revert local modification
        readme.writeText("Temporary mistake\n")
        engine.revert(listOf(readme))
        assertTrue(readme.readText().contains("Line 2 updated"))

        // 8. Branch & Switch
        val branchUrl = "$repoUrl/branches/feature-x"
        val branchRes = engine.branchOrTag("$repoUrl/trunk", branchUrl, message = "Branch feature-x")
        assertTrue(branchRes.newRevision > c2.newRevision)
        engine.switchWorkingCopy(wc1, branchUrl)
        assertEquals("/branches/feature-x", engine.inspectWorkingCopy(wc1).relativeBranch)

        // 9. Create real conflict between WC #2 and WC #1 on branch, then resolve it
        val wc2 = File(tempFolder.root, "wc2")
        engine.checkout(branchUrl, wc2)
        val readme2 = File(wc2, "README.md")
        readme2.writeText("Line 1\nLine 2 from WC2\nLine 3\nLine 4 added\n")
        engine.commit(listOf(readme2), "WC2 edits line 2")

        readme.writeText("Line 1\nLine 2 from WC1\nLine 3\nLine 4 added\n")
        engine.update(wc1)

        val conflictStatus = engine.status(wc1).first { it.name == "README.md" }
        assertEquals(SvnFileStatusType.CONFLICTED, conflictStatus.effectiveStatus)

        engine.resolveConflict(readme, ConflictResolutionChoice.THEIRS_FULL)
        val afterResolve = engine.status(wc1).first { it.name == "README.md" }
        assertEquals(SvnFileStatusType.NORMAL, afterResolve.effectiveStatus)
        assertTrue(readme.readText().contains("Line 2 from WC2"))

        // 10. Cleanup & Export
        engine.cleanup(wc1)
        val exportDir = File(tempFolder.root, "exported")
        val expRev = engine.export(branchUrl, exportDir)
        assertTrue(expRev > 0)
        assertTrue(File(exportDir, "README.md").exists())
        assertFalse(File(exportDir, ".svn").exists())
    }

    @Test
    fun interruptedCheckout_detectsCleanupErrorAndResumesCleanly() = runTest {
        val engine = SvnKitEngine(credentialStore = InMemoryCredentialStore())

        // Verify classifier recognizes exact E155004 message
        val sampleError = RuntimeException(
            "svn: E155004: There are unfinished work items in '/storage/emulated/0/DroidSVN/vic_server_br'; run 'svn cleanup' first."
        )
        assertTrue(SvnErrorClassifier.isCleanupRequired(sampleError))

        // Seed a repo with multiple files
        val repoDir = tempFolder.newFolder("resume-repo")
        val repoUrl = SVNRepositoryFactory.createLocalRepository(repoDir, true, false).toString()
        val seedWc = File(tempFolder.root, "seed-wc")
        engine.checkout(repoUrl, seedWc)
        val files = (1..5).map { idx ->
            File(seedWc, "file_$idx.txt").apply { writeText("content $idx\n") }
        }
        engine.add(files)
        engine.commit(listOf(seedWc), "Seed 5 files")

        // Simulate an interrupted checkout by cancelling as soon as the first file arrives
        val interruptedWc = File(tempFolder.root, "interrupted-wc")
        val cancelFlag = java.util.concurrent.atomic.AtomicBoolean(false)
        var cancelled = false
        try {
            engine.checkout(
                url = repoUrl,
                destinationDir = interruptedWc,
                cancelFlag = cancelFlag,
                onEvent = { ev ->
                    if (ev.actionCode == "A") {
                        cancelFlag.set(true)
                    }
                }
            )
        } catch (_: Exception) {
            cancelled = true
        }
        assertTrue(cancelled)
        assertTrue(File(interruptedWc, ".svn").exists())

        // Now run cleanupAndResumeCheckout to recover and finish downloading all 5 files
        val info = engine.cleanupAndResumeCheckout(url = repoUrl, destinationDir = interruptedWc)
        assertTrue(info.revision >= 1L)
        for (idx in 1..5) {
            assertTrue("Missing file_$idx.txt after resume", File(interruptedWc, "file_$idx.txt").exists())
        }
    }
}
