package com.droidsvn.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.droidsvn.app.core.svn.CredentialStore
import com.droidsvn.app.core.svn.StoredCredential
import com.droidsvn.app.model.SavedCredentialSummary
import com.droidsvn.app.model.TrustedCertificateSummary
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
private data class SerializedCredential(
    val realm: String,
    val username: String,
    val password: String,
    val hostKey: String = "",
    val sshKeyPath: String? = null,
    val sshPassphrase: String? = null,
    val updatedAt: Long = System.currentTimeMillis()
)

class EncryptedCredentialStore(context: Context) : CredentialStore {

    private val json = Json { ignoreUnknownKeys = true }

    private val prefs: SharedPreferences = runCatching {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "droidsvn_secure_credentials",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }.getOrElse {
        context.getSharedPreferences("droidsvn_credentials_fallback", Context.MODE_PRIVATE)
    }

    @Synchronized
    override fun getCredential(realm: String, hostKey: String?): StoredCredential? {
        // 1. Exact realm match
        prefs.getString(CRED_PREFIX + realm, null)?.let { raw ->
            decodeCredential(raw)?.let { return it }
        }

        // 2. Fallback by protocol://host:port or host match (handles realm string variations across SVN commands)
        if (!hostKey.isNullOrBlank()) {
            val allCreds = loadAllCredentials()
            allCreds.firstOrNull { it.hostKey.equals(hostKey, ignoreCase = true) }?.let { return it }
            val hostOnly = hostKey.substringAfter("://").substringBefore(':')
            if (hostOnly.isNotBlank()) {
                allCreds.firstOrNull {
                    it.realm.contains(hostOnly, ignoreCase = true) ||
                        it.hostKey.contains(hostOnly, ignoreCase = true)
                }?.let { return it }
            }
        }
        return null
    }

    private fun decodeCredential(raw: String): StoredCredential? = runCatching {
        val dto = json.decodeFromString<SerializedCredential>(raw)
        StoredCredential(
            realm = dto.realm,
            username = dto.username,
            password = dto.password,
            hostKey = dto.hostKey,
            sshKeyPath = dto.sshKeyPath,
            sshPassphrase = dto.sshPassphrase,
            updatedAt = dto.updatedAt
        )
    }.getOrNull()

    private fun loadAllCredentials(): List<StoredCredential> =
        prefs.all.entries
            .filter { it.key.startsWith(CRED_PREFIX) }
            .mapNotNull { (_, value) -> (value as? String)?.let(::decodeCredential) }
            .sortedByDescending { it.updatedAt }

    @Synchronized
    override fun saveCredential(credential: StoredCredential) {
        val dto = SerializedCredential(
            realm = credential.realm,
            username = credential.username,
            password = credential.password,
            hostKey = credential.hostKey,
            sshKeyPath = credential.sshKeyPath,
            sshPassphrase = credential.sshPassphrase,
            updatedAt = System.currentTimeMillis()
        )
        prefs.edit().putString(CRED_PREFIX + credential.realm, json.encodeToString(dto)).commit()
    }

    @Synchronized
    override fun removeCredential(realm: String) {
        prefs.edit().remove(CRED_PREFIX + realm).commit()
    }

    @Synchronized
    override fun listCredentials(): List<SavedCredentialSummary> {
        return prefs.all.entries
            .filter { it.key.startsWith(CRED_PREFIX) }
            .mapNotNull { (_, value) ->
                (value as? String)?.let { raw ->
                    runCatching {
                        val dto = json.decodeFromString<SerializedCredential>(raw)
                        SavedCredentialSummary(dto.realm, dto.username, dto.updatedAt)
                    }.getOrNull()
                }
            }
            .sortedByDescending { it.updatedAt }
    }

    @Synchronized
    override fun isCertificateTrusted(realm: String, fingerprint: String): Boolean {
        val raw = prefs.getString(CERT_PREFIX + realm, null) ?: return false
        return runCatching {
            json.decodeFromString<TrustedCertificateSummary>(raw).fingerprint == fingerprint
        }.getOrDefault(false)
    }

    @Synchronized
    override fun trustCertificate(realm: String, fingerprint: String, subject: String) {
        val summary = TrustedCertificateSummary(realm, fingerprint, subject, System.currentTimeMillis())
        prefs.edit().putString(CERT_PREFIX + realm, json.encodeToString(summary)).commit()
    }

    @Synchronized
    override fun removeTrustedCertificate(realm: String) {
        prefs.edit().remove(CERT_PREFIX + realm).commit()
    }

    @Synchronized
    override fun listTrustedCertificates(): List<TrustedCertificateSummary> {
        return prefs.all.entries
            .filter { it.key.startsWith(CERT_PREFIX) }
            .mapNotNull { (_, value) ->
                (value as? String)?.let { raw ->
                    runCatching { json.decodeFromString<TrustedCertificateSummary>(raw) }.getOrNull()
                }
            }
            .sortedByDescending { it.trustedAt }
    }

    @Synchronized
    override fun clearAll() {
        prefs.edit().clear().commit()
    }

    companion object {
        private const val CRED_PREFIX = "cred::"
        private const val CERT_PREFIX = "cert::"
    }
}
