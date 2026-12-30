package com.droidsvn.app.core.svn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.tmatesoft.svn.core.SVNException
import org.tmatesoft.svn.core.SVNURL
import org.tmatesoft.svn.core.internal.io.svn.ISVNConnector
import org.tmatesoft.svn.core.internal.io.svn.SVNConnection
import org.tmatesoft.svn.core.internal.io.svn.SVNRepositoryImpl
import org.tmatesoft.svn.core.internal.wc.SVNClassLoader
import org.tmatesoft.svn.core.io.SVNRepositoryFactory
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream

class AndroidSvnAuthenticatorTest {

    @Test
    fun svnClassLoader_resolvesAndroidSvnAuthenticatorFirst() {
        SvnKitEngine.ensureInitialized()
        val fakeConnector = object : ISVNConnector {
            private val input = ByteArrayInputStream(ByteArray(0))
            private val output = ByteArrayOutputStream()
            override fun open(repository: SVNRepositoryImpl?) = Unit
            override fun handleExceptionOnOpen(repository: SVNRepositoryImpl?, exception: SVNException?) = Unit
            override fun isConnected(repository: SVNRepositoryImpl?): Boolean = true
            override fun close(repository: SVNRepositoryImpl?) = Unit
            override fun isStale(): Boolean = false
            override fun getOutputStream(): OutputStream = output
            override fun getInputStream(): InputStream = input
        }
        val repo = SVNRepositoryFactory.create(SVNURL.parseURIEncoded("svn://127.0.0.1/test")) as SVNRepositoryImpl
        val connection = SVNConnection(fakeConnector, repo)
        val authenticator = SVNClassLoader.getSASLAuthenticator(connection)
        assertEquals(AndroidSvnAuthenticator::class.java, authenticator.javaClass)
    }

    @Test
    fun digestMd5_parsesChallengeAndBuildsValidResponseHeader() {
        val challenge = """realm="Project_R",nonce="OA6MG9tEQGm2hh",qop="auth",charset=utf-8,algorithm=md5-sess"""
        val params = AndroidSvnAuthenticator.parseDigestParams(challenge)
        assertEquals("Project_R", params["realm"])
        assertEquals("OA6MG9tEQGm2hh", params["nonce"])

        val response = AndroidSvnAuthenticator.buildDigestMd5Response(
            challenge = challenge,
            username = "devuser",
            password = "secret",
            host = "10.10.0.253",
            fallbackRealm = "Project_R",
            fixedCnonce = "0a4f113b"
        )
        assertTrue(response.contains("username=\"devuser\""))
        assertTrue(response.contains("realm=\"Project_R\""))
        assertTrue(response.contains("digest-uri=\"svn/10.10.0.253\""))
        assertTrue(response.contains("nc=00000001"))
        assertTrue(response.contains("qop=auth"))
        assertTrue(Regex("""response=[0-9a-f]{32}""").containsMatchIn(response))
    }
}
