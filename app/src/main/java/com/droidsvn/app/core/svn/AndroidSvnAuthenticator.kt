package com.droidsvn.app.core.svn

import org.tmatesoft.svn.core.SVNErrorCode
import org.tmatesoft.svn.core.SVNErrorMessage
import org.tmatesoft.svn.core.SVNException
import org.tmatesoft.svn.core.auth.BasicAuthenticationManager
import org.tmatesoft.svn.core.auth.ISVNAuthenticationManager
import org.tmatesoft.svn.core.auth.SVNAuthentication
import org.tmatesoft.svn.core.auth.SVNPasswordAuthentication
import org.tmatesoft.svn.core.internal.io.svn.SVNConnection
import org.tmatesoft.svn.core.internal.io.svn.SVNPlainAuthenticator
import org.tmatesoft.svn.core.internal.io.svn.SVNReader
import org.tmatesoft.svn.core.internal.io.svn.SVNRepositoryImpl
import org.tmatesoft.svn.core.internal.wc.SVNErrorManager
import org.tmatesoft.svn.util.SVNLogType
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * Android-compatible svn:// authenticator that never touches javax.security.sasl.*.
 *
 * - Delegates EXTERNAL, ANONYMOUS, and CRAM-MD5 directly to SVNKit's pure-Java SVNPlainAuthenticator.
 * - Adds pure-Java SASL PLAIN and RFC 2831 DIGEST-MD5 support for svnserve servers configured with Cyrus SASL.
 */
class AndroidSvnAuthenticator(connection: SVNConnection) : SVNPlainAuthenticator(connection) {

    @Throws(SVNException::class)
    override fun authenticate(
        mechs: MutableList<*>?,
        realm: String?,
        repos: SVNRepositoryImpl
    ): SVNAuthentication? {
        if (mechs.isNullOrEmpty()) return null
        val mechNames = mechs.mapNotNull { it?.toString() }

        // Prefer SVNKit's built-in pure-Java SVNPlainAuthenticator whenever the server supports
        // EXTERNAL, ANONYMOUS, or CRAM-MD5 (standard svnserve mechanisms).
        val plainSupported = mechNames.any {
            it == "EXTERNAL" || it == "ANONYMOUS" || it == "CRAM-MD5"
        }
        if (plainSupported) {
            return super.authenticate(mechs, realm, repos)
        }

        // Otherwise handle SASL-only servers advertising DIGEST-MD5 or PLAIN in pure Java.
        if ("DIGEST-MD5" in mechNames) {
            return authenticateDigestMd5(realm.orEmpty(), repos)
        }
        if ("PLAIN" in mechNames) {
            return authenticatePlain(realm.orEmpty(), repos)
        }

        // Fall back to superclass to produce standard SVNKit error reporting.
        return super.authenticate(mechs, realm, repos)
    }

    @Throws(SVNException::class)
    private fun authenticatePlain(realm: String, repos: SVNRepositoryImpl): SVNAuthentication? {
        val authManager = repos.authenticationManager
        val location = repos.location
        val fullRealm = formatFullRealm(location.protocol, location.host, location.port, realm)

        var auth = authManager?.getFirstAuthentication(ISVNAuthenticationManager.PASSWORD, fullRealm, location)
        while (auth != null) {
            val pwAuth = auth as? SVNPasswordAuthentication
            val user = pwAuth?.userName.orEmpty()
            val pass = pwAuth?.passwordValue?.concatToString().orEmpty()
            val tokenBytes = "\u0000$user\u0000$pass".toByteArray(StandardCharsets.UTF_8)
            val b64 = Base64.getEncoder().encodeToString(tokenBytes)

            connection.write("(w(s))", arrayOf<Any>("PLAIN", b64))
            val err = readAuthResponse()
            if (err == null) {
                BasicAuthenticationManager.acknowledgeAuthentication(
                    true,
                    ISVNAuthenticationManager.PASSWORD,
                    fullRealm,
                    null,
                    auth,
                    location,
                    authManager
                )
                return auth
            }
            BasicAuthenticationManager.acknowledgeAuthentication(
                false,
                ISVNAuthenticationManager.PASSWORD,
                fullRealm,
                err,
                auth,
                location,
                authManager
            )
            auth = authManager?.getNextAuthentication(ISVNAuthenticationManager.PASSWORD, fullRealm, location)
        }

        SVNErrorManager.authenticationFailed("Authentication required for $fullRealm", null)
        return null
    }

    @Throws(SVNException::class)
    private fun authenticateDigestMd5(realm: String, repos: SVNRepositoryImpl): SVNAuthentication? {
        val authManager = repos.authenticationManager
        val location = repos.location
        val fullRealm = formatFullRealm(location.protocol, location.host, location.port, realm)

        var auth = authManager?.getFirstAuthentication(ISVNAuthenticationManager.PASSWORD, fullRealm, location)
        while (auth != null) {
            val pwAuth = auth as? SVNPasswordAuthentication
            val user = pwAuth?.userName.orEmpty()
            val pass = pwAuth?.passwordValue?.concatToString().orEmpty()

            connection.write("(w())", arrayOf<Any>("DIGEST-MD5"))
            val challengeItems = connection.read("w(?s)", null, true)
            val status = SVNReader.getString(challengeItems, 0)
            if (status == SUCCESS) {
                BasicAuthenticationManager.acknowledgeAuthentication(
                    true, ISVNAuthenticationManager.PASSWORD, fullRealm, null, auth, location, authManager
                )
                return auth
            }
            if (status != STEP) {
                val msg = SVNReader.getString(challengeItems, 1) ?: "DIGEST-MD5 authentication failed"
                val err = SVNErrorMessage.create(SVNErrorCode.RA_NOT_AUTHORIZED, msg)
                BasicAuthenticationManager.acknowledgeAuthentication(
                    false, ISVNAuthenticationManager.PASSWORD, fullRealm, err, auth, location, authManager
                )
                auth = authManager?.getNextAuthentication(ISVNAuthenticationManager.PASSWORD, fullRealm, location)
                continue
            }

            val rawChallenge = SVNReader.getString(challengeItems, 1).orEmpty()
            val decodedChallenge = String(Base64.getDecoder().decode(rawChallenge.trim()), StandardCharsets.UTF_8)
            val responseHeader = buildDigestMd5Response(
                challenge = decodedChallenge,
                username = user,
                password = pass,
                host = location.host,
                fallbackRealm = realm
            )
            val encodedResponse = Base64.getEncoder().encodeToString(responseHeader.toByteArray(StandardCharsets.UTF_8))
            connection.write("(s)", arrayOf<Any>(encodedResponse))

            // Server either replies (success ()) or (step <rspauth>) followed by client "" -> (success ())
            val step2 = connection.read("w(?s)", null, true)
            val step2Status = SVNReader.getString(step2, 0)
            val finalErr = when (step2Status) {
                SUCCESS -> null
                STEP -> {
                    connection.write("(s)", arrayOf<Any>(""))
                    readAuthResponse()
                }
                else -> SVNErrorMessage.create(
                    SVNErrorCode.RA_NOT_AUTHORIZED,
                    SVNReader.getString(step2, 1) ?: "DIGEST-MD5 authentication rejected"
                )
            }

            if (finalErr == null) {
                BasicAuthenticationManager.acknowledgeAuthentication(
                    true, ISVNAuthenticationManager.PASSWORD, fullRealm, null, auth, location, authManager
                )
                return auth
            }

            BasicAuthenticationManager.acknowledgeAuthentication(
                false, ISVNAuthenticationManager.PASSWORD, fullRealm, finalErr, auth, location, authManager
            )
            auth = authManager?.getNextAuthentication(ISVNAuthenticationManager.PASSWORD, fullRealm, location)
        }

        SVNErrorManager.error(
            SVNErrorMessage.create(SVNErrorCode.RA_NOT_AUTHORIZED, "Authentication failed for $fullRealm"),
            SVNLogType.NETWORK
        )
        return null
    }

    companion object {
        internal fun formatFullRealm(protocol: String, host: String, port: Int, realm: String): String {
            return "<$protocol://$host:$port> $realm"
        }

        internal fun parseDigestParams(challenge: String): Map<String, String> {
            val map = LinkedHashMap<String, String>()
            val regex = Regex("""([a-zA-Z0-9_-]+)=("([^"\\]*(?:\\.[^"\\]*)*)"|([^,\s]+))""")
            regex.findAll(challenge).forEach { m ->
                val key = m.groupValues[1].lowercase()
                val value = if (m.groupValues[3].isNotEmpty() || m.groupValues[2].startsWith("\"")) {
                    m.groupValues[3].replace("\\\"", "\"")
                } else {
                    m.groupValues[4]
                }
                map[key] = value
            }
            return map
        }

        internal fun buildDigestMd5Response(
            challenge: String,
            username: String,
            password: String,
            host: String,
            fallbackRealm: String,
            fixedCnonce: String? = null
        ): String {
            val params = parseDigestParams(challenge)
            val realm = params["realm"] ?: fallbackRealm
            val nonce = params["nonce"].orEmpty()
            val cnonce = fixedCnonce ?: generateCnonce()
            val nc = "00000001"
            val qop = "auth"
            val digestUri = "svn/$host"

            val a1Seed = md5Raw("$username:$realm:$password".toByteArray(StandardCharsets.UTF_8))
            val a1Suffix = ":$nonce:$cnonce".toByteArray(StandardCharsets.UTF_8)
            val ha1Hex = md5Hex(a1Seed + a1Suffix)
            val ha2Hex = md5Hex("AUTHENTICATE:$digestUri".toByteArray(StandardCharsets.UTF_8))
            val responseHex = md5Hex("$ha1Hex:$nonce:$nc:$cnonce:$qop:$ha2Hex".toByteArray(StandardCharsets.UTF_8))

            return buildString {
                append("username=\"").append(escapeQuoted(username)).append("\",")
                append("realm=\"").append(escapeQuoted(realm)).append("\",")
                append("nonce=\"").append(escapeQuoted(nonce)).append("\",")
                append("cnonce=\"").append(escapeQuoted(cnonce)).append("\",")
                append("nc=").append(nc).append(",")
                append("qop=").append(qop).append(",")
                append("digest-uri=\"").append(escapeQuoted(digestUri)).append("\",")
                append("response=").append(responseHex).append(",")
                append("charset=utf-8")
            }
        }

        private fun generateCnonce(): String {
            val bytes = ByteArray(16)
            SecureRandom().nextBytes(bytes)
            return bytes.joinToString("") { "%02x".format(it) }
        }

        private fun escapeQuoted(value: String): String =
            value.replace("\\", "\\\\").replace("\"", "\\\"")

        private fun md5Raw(bytes: ByteArray): ByteArray =
            MessageDigest.getInstance("MD5").digest(bytes)

        private fun md5Hex(bytes: ByteArray): String =
            md5Raw(bytes).joinToString("") { "%02x".format(it) }
    }
}
