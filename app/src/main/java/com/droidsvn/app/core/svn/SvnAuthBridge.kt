package com.droidsvn.app.core.svn

import com.droidsvn.app.model.SavedCredentialSummary
import com.droidsvn.app.model.TrustedCertificateSummary
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking
import org.tmatesoft.svn.core.SVNErrorMessage
import org.tmatesoft.svn.core.SVNURL
import org.tmatesoft.svn.core.auth.BasicAuthenticationManager
import org.tmatesoft.svn.core.auth.ISVNAuthenticationManager
import org.tmatesoft.svn.core.auth.ISVNAuthenticationProvider
import org.tmatesoft.svn.core.auth.SVNAuthentication
import org.tmatesoft.svn.core.auth.SVNPasswordAuthentication
import org.tmatesoft.svn.core.auth.SVNSSHAuthentication
import org.tmatesoft.svn.core.auth.SVNUserNameAuthentication
import org.tmatesoft.svn.core.internal.wc.DefaultSVNAuthenticationManager
import java.io.File
import java.security.MessageDigest
import java.security.cert.X509Certificate

data class StoredCredential(
    val realm: String,
    val username: String,
    val password: String,
    val hostKey: String = "",
    val sshKeyPath: String? = null,
    val sshPassphrase: String? = null,
    val updatedAt: Long = System.currentTimeMillis()
)

interface CredentialStore {
    fun getCredential(realm: String, hostKey: String? = null): StoredCredential?
    fun saveCredential(credential: StoredCredential)
    fun removeCredential(realm: String)
    fun listCredentials(): List<SavedCredentialSummary>

    fun isCertificateTrusted(realm: String, fingerprint: String): Boolean
    fun trustCertificate(realm: String, fingerprint: String, subject: String)
    fun removeTrustedCertificate(realm: String)
    fun listTrustedCertificates(): List<TrustedCertificateSummary>
    fun clearAll()
}

class InMemoryCredentialStore : CredentialStore {
    private val creds = LinkedHashMap<String, StoredCredential>()
    private val certs = LinkedHashMap<String, TrustedCertificateSummary>()

    @Synchronized
    override fun getCredential(realm: String, hostKey: String?): StoredCredential? {
        creds[realm]?.let { return it }
        if (!hostKey.isNullOrBlank()) {
            creds.values.firstOrNull { it.hostKey.equals(hostKey, ignoreCase = true) }?.let { return it }
            val hostOnly = hostKey.substringAfter("://").substringBefore(':')
            if (hostOnly.isNotBlank()) {
                creds.values.firstOrNull {
                    it.realm.contains(hostOnly, ignoreCase = true) ||
                        it.hostKey.contains(hostOnly, ignoreCase = true)
                }?.let { return it }
            }
        }
        return null
    }

    @Synchronized
    override fun saveCredential(credential: StoredCredential) {
        creds[credential.realm] = credential
    }

    @Synchronized
    override fun removeCredential(realm: String) {
        creds.remove(realm)
    }

    @Synchronized
    override fun listCredentials(): List<SavedCredentialSummary> =
        creds.values.map { SavedCredentialSummary(it.realm, it.username, it.updatedAt) }

    @Synchronized
    override fun isCertificateTrusted(realm: String, fingerprint: String): Boolean =
        certs[realm]?.fingerprint == fingerprint

    @Synchronized
    override fun trustCertificate(realm: String, fingerprint: String, subject: String) {
        certs[realm] = TrustedCertificateSummary(realm, fingerprint, subject)
    }

    @Synchronized
    override fun removeTrustedCertificate(realm: String) {
        certs.remove(realm)
    }

    @Synchronized
    override fun listTrustedCertificates(): List<TrustedCertificateSummary> = certs.values.toList()

    @Synchronized
    override fun clearAll() {
        creds.clear()
        certs.clear()
    }
}

sealed class AuthPromptRequest {
    data class Credentials(
        val realm: String,
        val url: String,
        val isSsh: Boolean,
        val suggestedUsername: String,
        val previousAttemptFailed: Boolean,
        val response: CompletableDeferred<CredentialsResponse?>
    ) : AuthPromptRequest()

    data class SslCertificate(
        val realm: String,
        val subject: String,
        val issuer: String,
        val validFrom: String,
        val validUntil: String,
        val fingerprint: String,
        val reason: String,
        val response: CompletableDeferred<SslDecision>
    ) : AuthPromptRequest()
}

data class CredentialsResponse(
    val username: String,
    val password: String,
    val sshKeyPath: String? = null,
    val sshPassphrase: String? = null,
    val saveCredentials: Boolean = true
)

enum class SslDecision {
    REJECT,
    ACCEPT_TEMPORARY,
    ACCEPT_PERMANENT
}

class AuthPromptBroker {
    private val _pendingPrompt = MutableStateFlow<AuthPromptRequest?>(null)
    val pendingPrompt: StateFlow<AuthPromptRequest?> = _pendingPrompt.asStateFlow()

    fun requestCredentialsBlocking(
        realm: String,
        url: String,
        isSsh: Boolean,
        suggestedUsername: String,
        previousAttemptFailed: Boolean
    ): CredentialsResponse? {
        val deferred = CompletableDeferred<CredentialsResponse?>()
        val req = AuthPromptRequest.Credentials(
            realm = realm,
            url = url,
            isSsh = isSsh,
            suggestedUsername = suggestedUsername,
            previousAttemptFailed = previousAttemptFailed,
            response = deferred
        )
        _pendingPrompt.value = req
        return try {
            runBlocking { deferred.await() }
        } finally {
            if (_pendingPrompt.value === req) {
                _pendingPrompt.value = null
            }
        }
    }

    fun requestSslDecisionBlocking(
        realm: String,
        subject: String,
        issuer: String,
        validFrom: String,
        validUntil: String,
        fingerprint: String,
        reason: String
    ): SslDecision {
        val deferred = CompletableDeferred<SslDecision>()
        val req = AuthPromptRequest.SslCertificate(
            realm = realm,
            subject = subject,
            issuer = issuer,
            validFrom = validFrom,
            validUntil = validUntil,
            fingerprint = fingerprint,
            reason = reason,
            response = deferred
        )
        _pendingPrompt.value = req
        return try {
            runBlocking { deferred.await() }
        } finally {
            if (_pendingPrompt.value === req) {
                _pendingPrompt.value = null
            }
        }
    }

    fun submitCredentials(response: CredentialsResponse?) {
        val current = _pendingPrompt.value as? AuthPromptRequest.Credentials ?: return
        current.response.complete(response)
        _pendingPrompt.value = null
    }

    fun submitSslDecision(decision: SslDecision) {
        val current = _pendingPrompt.value as? AuthPromptRequest.SslCertificate ?: return
        current.response.complete(decision)
        _pendingPrompt.value = null
    }
}

object DroidSvnAuthFactory {
    fun createAuthManager(
        credentialStore: CredentialStore,
        promptBroker: AuthPromptBroker?,
        configDir: File? = null
    ): ISVNAuthenticationManager {
        // Purge any broken SVNKit plaintext disk auth cache left over by older versions so
        // SVNKit never sends an empty/unreadable cached password ahead of EncryptedCredentialStore.
        if (configDir != null) {
            val legacyAuthDir = File(configDir, "auth")
            if (legacyAuthDir.exists()) {
                runCatching { legacyAuthDir.deleteRecursively() }
            }
        }

        // Disable SVNKit's own desktop disk auth cache (storeAuth = false AND null persistent cache provider);
        // EncryptedCredentialStore backed by Android Keystore is our single source of truth.
        val manager = object : DefaultSVNAuthenticationManager(configDir, false, null, null as CharArray?, null, null) {
            override fun createCacheAuthenticationProvider(
                authDir: File?,
                userName: String?
            ): ISVNAuthenticationProvider? = null
        }
        manager.isAuthenticationForced = false
        manager.setAuthenticationProvider(
            DroidSvnAuthenticationProvider(credentialStore, promptBroker)
        )
        return manager
    }

    fun createStaticAuthManager(username: String, password: String): ISVNAuthenticationManager {
        return BasicAuthenticationManager.newInstance(username, password.toCharArray())
    }
}

private class DroidSvnAuthenticationProvider(
    private val credentialStore: CredentialStore,
    private val promptBroker: AuthPromptBroker?
) : ISVNAuthenticationProvider {

    private val sessionTrustedCerts = HashSet<String>()
    private val attemptedStoredKeys = HashSet<String>()

    override fun requestClientAuthentication(
        kind: String?,
        url: SVNURL?,
        realm: String?,
        errorMessage: SVNErrorMessage?,
        previousAuth: SVNAuthentication?,
        authMayBeStored: Boolean
    ): SVNAuthentication? {
        val resolvedRealm = realm?.takeIf { it.isNotBlank() } ?: url?.host ?: "default"
        val hostKey = url?.let { "${it.protocol}://${it.host}:${it.port}" }.orEmpty()
        val attemptKey = "$kind|$resolvedRealm|$hostKey"
        val isSsh = kind == ISVNAuthenticationManager.SSH

        if (kind == ISVNAuthenticationManager.USERNAME) {
            val stored = credentialStore.getCredential(resolvedRealm, hostKey)
            val user = stored?.username ?: System.getProperty("user.name") ?: "android"
            return SVNUserNameAuthentication.newInstance(user, false, url, false)
        }

        // Always try our Android Keystore encrypted credential once per auth manager session,
        // even when SVNKit's DumbAuthenticationProvider supplies a partial previousAuth.
        val stored = credentialStore.getCredential(resolvedRealm, hostKey)
        if (stored != null && !attemptedStoredKeys.contains(attemptKey)) {
            attemptedStoredKeys.add(attemptKey)
            return buildSvnAuth(
                kind = kind,
                url = url,
                username = stored.username,
                password = stored.password,
                sshKeyPath = stored.sshKeyPath,
                sshPassphrase = stored.sshPassphrase,
                store = false
            )
        }

        // Ignore SVNKit's partial OS-username placeholder (isPartial == true) so first-time prompts
        // do not falsely show "Previous authentication attempt failed" or prefill the Linux/Android UID.
        val realPreviousAuth = previousAuth?.takeUnless { it.isPartial }

        // Otherwise prompt user interactively via Compose UI broker
        val broker = promptBroker ?: return null
        val response = broker.requestCredentialsBlocking(
            realm = resolvedRealm,
            url = url?.toString().orEmpty(),
            isSsh = isSsh,
            suggestedUsername = stored?.username?.takeIf { it.isNotBlank() }
                ?: realPreviousAuth?.userName?.takeIf { it.isNotBlank() }.orEmpty(),
            previousAttemptFailed = attemptedStoredKeys.contains(attemptKey) || realPreviousAuth != null || errorMessage != null
        ) ?: return null

        // Mark this key as attempted so if the server rejects this freshly-entered password
        // in the same session, the next retry immediately re-prompts instead of resending it.
        attemptedStoredKeys.add(attemptKey)

        // Always honor the user's "Save credentials" checkbox in EncryptedCredentialStore
        // (independent of SVNKit's desktop storeAuth flag, which we intentionally disable).
        if (response.saveCredentials) {
            credentialStore.saveCredential(
                StoredCredential(
                    realm = resolvedRealm,
                    username = response.username,
                    password = response.password,
                    hostKey = hostKey,
                    sshKeyPath = response.sshKeyPath,
                    sshPassphrase = response.sshPassphrase
                )
            )
        }

        return buildSvnAuth(
            kind = kind,
            url = url,
            username = response.username,
            password = response.password,
            sshKeyPath = response.sshKeyPath,
            sshPassphrase = response.sshPassphrase,
            store = false
        )
    }

    override fun acceptServerAuthentication(
        url: SVNURL?,
        realm: String?,
        certificate: Any?,
        resultMayBeStored: Boolean
    ): Int {
        val resolvedRealm = realm ?: url?.host ?: "unknown"
        val x509 = certificate as? X509Certificate
        val fingerprint = x509?.let { sha256Fingerprint(it) } ?: "unknown"

        if (sessionTrustedCerts.contains("$resolvedRealm:$fingerprint") ||
            credentialStore.isCertificateTrusted(resolvedRealm, fingerprint)
        ) {
            return ISVNAuthenticationProvider.ACCEPTED
        }

        val broker = promptBroker ?: return ISVNAuthenticationProvider.REJECTED
        val decision = broker.requestSslDecisionBlocking(
            realm = resolvedRealm,
            subject = x509?.subjectX500Principal?.name ?: resolvedRealm,
            issuer = x509?.issuerX500Principal?.name ?: "Unknown Issuer",
            validFrom = x509?.notBefore?.toString() ?: "Unknown",
            validUntil = x509?.notAfter?.toString() ?: "Unknown",
            fingerprint = fingerprint,
            reason = "The server SSL certificate is not trusted by Android's default trust store."
        )

        return when (decision) {
            SslDecision.ACCEPT_PERMANENT -> {
                credentialStore.trustCertificate(
                    realm = resolvedRealm,
                    fingerprint = fingerprint,
                    subject = x509?.subjectX500Principal?.name ?: resolvedRealm
                )
                ISVNAuthenticationProvider.ACCEPTED
            }
            SslDecision.ACCEPT_TEMPORARY -> {
                sessionTrustedCerts.add("$resolvedRealm:$fingerprint")
                ISVNAuthenticationProvider.ACCEPTED_TEMPORARY
            }
            SslDecision.REJECT -> ISVNAuthenticationProvider.REJECTED
        }
    }

    private fun buildSvnAuth(
        kind: String?,
        url: SVNURL?,
        username: String,
        password: String,
        sshKeyPath: String?,
        sshPassphrase: String?,
        store: Boolean
    ): SVNAuthentication {
        return when (kind) {
            ISVNAuthenticationManager.SSH -> {
                if (!sshKeyPath.isNullOrBlank() && File(sshKeyPath).exists()) {
                    SVNSSHAuthentication.newInstance(
                        username,
                        File(sshKeyPath),
                        sshPassphrase?.toCharArray(),
                        22,
                        store,
                        url,
                        false
                    )
                } else {
                    SVNSSHAuthentication.newInstance(
                        username,
                        password.toCharArray(),
                        22,
                        store,
                        url,
                        false
                    )
                }
            }
            else -> SVNPasswordAuthentication.newInstance(
                username,
                password.toCharArray(),
                store,
                url,
                false
            )
        }
    }

    private fun sha256Fingerprint(cert: X509Certificate): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(cert.encoded)
        return digest.joinToString(":") { "%02X".format(it) }
    }
}
