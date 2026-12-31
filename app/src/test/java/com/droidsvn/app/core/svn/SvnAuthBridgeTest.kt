package com.droidsvn.app.core.svn

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.tmatesoft.svn.core.SVNErrorCode
import org.tmatesoft.svn.core.SVNErrorMessage
import org.tmatesoft.svn.core.SVNURL
import org.tmatesoft.svn.core.auth.ISVNAuthenticationManager
import org.tmatesoft.svn.core.auth.SVNPasswordAuthentication
import java.io.File

class SvnAuthBridgeTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun savedCredentialsAreReusedAcrossNewAuthManagersWithoutPrompting() = runBlocking {
        val configDir = tempFolder.newFolder("svn_cfg_reuse")
        val store = InMemoryCredentialStore()
        val broker = AuthPromptBroker()
        val url = SVNURL.parseURIEncoded("svn://10.10.0.253:3690/Project_R")
        val realm = "<svn://10.10.0.253:3690> Project_R"

        // 1) First operation: prompts user, saves credentials even though SVNKit disk storeAuth is disabled
        val authManager1 = DroidSvnAuthFactory.createAuthManager(store, broker, configDir)
        val firstAuthJob = async(Dispatchers.IO) {
            authManager1.getFirstAuthentication(ISVNAuthenticationManager.PASSWORD, realm, url)
        }

        try {
            val prompt = waitForPrompt(broker)
            assertFalse(prompt.previousAttemptFailed)
            assertEquals("", prompt.suggestedUsername)
            broker.submitCredentials(
                CredentialsResponse(
                    username = "selo",
                    password = "secret-password-123",
                    saveCredentials = true
                )
            )
        } catch (t: Throwable) {
            broker.submitCredentials(null)
            throw t
        }

        val firstAuth = firstAuthJob.await() as SVNPasswordAuthentication
        assertEquals("selo", firstAuth.userName)
        assertEquals("secret-password-123", firstAuth.passwordValue.concatToString())

        authManager1.acknowledgeAuthentication(
            true,
            ISVNAuthenticationManager.PASSWORD,
            realm,
            null,
            firstAuth
        )

        // Confirm SVNKit did NOT create any desktop plaintext disk auth cache directory
        assertFalse(File(configDir, "auth").exists())

        // 2) Next operation with a brand-new auth manager and NO prompt broker:
        //    must silently return the saved username & password without prompting.
        val authManager2 = DroidSvnAuthFactory.createAuthManager(store, promptBroker = null, configDir = configDir)
        val reusedAuth = authManager2.getFirstAuthentication(
            ISVNAuthenticationManager.PASSWORD,
            realm,
            url
        ) as SVNPasswordAuthentication

        assertEquals("selo", reusedAuth.userName)
        assertEquals("secret-password-123", reusedAuth.passwordValue.concatToString())
    }

    @Test
    fun hostFallbackMatchesWhenRealmFormatDiffers() {
        val configDir = tempFolder.newFolder("svn_cfg_fallback")
        val store = InMemoryCredentialStore()
        store.saveCredential(
            StoredCredential(
                realm = "<svn://10.10.0.253:3690> 550e8400-e29b-41d4-a716-446655440000",
                username = "selo",
                password = "pw-fallback",
                hostKey = "svn://10.10.0.253:3690"
            )
        )

        val url = SVNURL.parseURIEncoded("svn://10.10.0.253:3690/Project_R/trunk")
        val authManager = DroidSvnAuthFactory.createAuthManager(store, promptBroker = null, configDir = configDir)
        val auth = authManager.getFirstAuthentication(
            ISVNAuthenticationManager.PASSWORD,
            "Project_R",
            url
        ) as SVNPasswordAuthentication

        assertEquals("selo", auth.userName)
        assertEquals("pw-fallback", auth.passwordValue.concatToString())
    }

    @Test
    fun rejectedStoredPasswordPromptsAndOverwritesSavedCredential() = runBlocking {
        val configDir = tempFolder.newFolder("svn_cfg_retry")
        val store = InMemoryCredentialStore()
        val broker = AuthPromptBroker()
        val url = SVNURL.parseURIEncoded("svn://10.10.0.253:3690/Project_R")
        val realm = "<svn://10.10.0.253:3690> Project_R"

        store.saveCredential(
            StoredCredential(
                realm = realm,
                username = "selo",
                password = "old-wrong-password",
                hostKey = "svn://10.10.0.253:3690"
            )
        )

        val authManager = DroidSvnAuthFactory.createAuthManager(store, broker, configDir)
        val firstAuth = authManager.getFirstAuthentication(
            ISVNAuthenticationManager.PASSWORD,
            realm,
            url
        ) as SVNPasswordAuthentication
        assertEquals("old-wrong-password", firstAuth.passwordValue.concatToString())

        // Simulate server rejecting the stale stored password
        authManager.acknowledgeAuthentication(
            false,
            ISVNAuthenticationManager.PASSWORD,
            realm,
            SVNErrorMessage.create(SVNErrorCode.RA_NOT_AUTHORIZED, "Username or password incorrect"),
            firstAuth
        )

        // Next auth attempt must prompt interactively and overwrite the stored password
        val retryJob = async(Dispatchers.IO) {
            authManager.getNextAuthentication(ISVNAuthenticationManager.PASSWORD, realm, url)
        }
        try {
            val prompt = waitForPrompt(broker)
            assertTrue(prompt.previousAttemptFailed)
            assertEquals("selo", prompt.suggestedUsername)
            broker.submitCredentials(
                CredentialsResponse(
                    username = "selo",
                    password = "new-correct-password",
                    saveCredentials = true
                )
            )
        } catch (t: Throwable) {
            broker.submitCredentials(null)
            throw t
        }

        val updatedAuth = retryJob.await() as SVNPasswordAuthentication
        assertEquals("new-correct-password", updatedAuth.passwordValue.concatToString())
        assertEquals("new-correct-password", store.getCredential(realm, "svn://10.10.0.253:3690")?.password)
    }

    @Test
    fun legacySvnKitDiskAuthDirectoryIsPurgedOnAuthManagerCreation() {
        val configDir = tempFolder.newFolder("svn_cfg_legacy")
        val legacySimpleDir = File(configDir, "auth/svn.simple").apply { mkdirs() }
        val legacyFile = File(legacySimpleDir, "deadbeef12345678")
        legacyFile.writeText("K 8\nusername\nV 4\nselo\nEND\n")
        assertTrue(legacyFile.exists())

        val store = InMemoryCredentialStore()
        store.saveCredential(
            StoredCredential(
                realm = "<svn://10.10.0.253:3690> Project_R",
                username = "selo",
                password = "good-password",
                hostKey = "svn://10.10.0.253:3690"
            )
        )

        val authManager = DroidSvnAuthFactory.createAuthManager(store, promptBroker = null, configDir = configDir)
        assertFalse(File(configDir, "auth").exists())

        val url = SVNURL.parseURIEncoded("svn://10.10.0.253:3690/Project_R")
        val auth = authManager.getFirstAuthentication(
            ISVNAuthenticationManager.PASSWORD,
            "<svn://10.10.0.253:3690> Project_R",
            url
        ) as? SVNPasswordAuthentication
        assertNotNull(auth)
        assertEquals("good-password", auth!!.passwordValue.concatToString())
        assertNull(store.getCredential("nonexistent"))
    }

    private suspend fun waitForPrompt(broker: AuthPromptBroker): AuthPromptRequest.Credentials {
        repeat(100) {
            val current = broker.pendingPrompt.value
            if (current is AuthPromptRequest.Credentials) return current
            delay(20)
        }
        error("Timed out waiting for AuthPromptRequest.Credentials")
    }
}
