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
import org.tmatesoft.svn.core.wc.SVNWCUtil
import java.io.File
import java.security.MessageDigest
import java.security.cert.X509Certificate

data class StoredCredential(
    val realm: String,
    val username: String,
    val password: String,
    val sshKeyPath: String? = null,
    val sshPassphrase: String? = null,
    val updatedAt: Long = System.currentTimeMillis()
)

interface CredentialStore {
    fun getCredential(realm: String): StoredCredential?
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
    override fun getCredential(realm: String): StoredCredential? = creds[realm]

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
        val manager = if (configDir != null) {
            SVNWCUtil.createDefaultAuthenticationManager(configDir)
        } else {
            SVNWCUtil.createDefaultAuthenticationManager()
        }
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
    private val attemptedStoredRealms = HashSet<String>()

    override fun requestClientAuthentication(
        kind: String?,
        url: SVNURL?,
        realm: String?,
        errorMessage: SVNErrorMessage?,
        previousAuth: SVNAuthentication?,
        authMayBeStored: Boolean
    ): SVNAuthentication? {
        val resolvedRealm = realm ?: url?.host ?: "default"
        val isSsh = kind == ISVNAuthenticationManager.SSH

        if (kind == ISVNAuthenticationManager.USERNAME) {
            val stored = credentialStore.getCredential(resolvedRealm)
            val user = stored?.username ?: System.getProperty("user.name") ?: "android"
            return SVNUserNameAuthentication.newInstance(user, authMayBeStored, url, false)
        }

        // First try saved encrypted credentials if we haven't already failed with them
        val stored = credentialStore.getCredential(resolvedRealm)
        if (stored != null && previousAuth == null && !attemptedStoredRealms.contains(resolvedRealm)) {
            attemptedStoredRealms.add(resolvedRealm)
            return buildSvnAuth(kind, url, stored.username, stored.password, stored.sshKeyPath, stored.sshPassphrase, true)
        }

        // Otherwise prompt user interactively via Compose UI broker
        val broker = promptBroker ?: return null
        val response = broker.requestCredentialsBlocking(
            realm = resolvedRealm,
            url = url?.toString().orEmpty(),
            isSsh = isSsh,
            suggestedUsername = previousAuth?.userName ?: stored?.username.orEmpty(),
            previousAttemptFailed = previousAuth != null || errorMessage != null
        ) ?: return null

        if (response.saveCredentials && authMayBeStored) {
            credentialStore.saveCredential(
                StoredCredential(
                    realm = resolvedRealm,
                    username = response.username,
                    password = response.password,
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
            store = response.saveCredentials && authMayBeStored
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
