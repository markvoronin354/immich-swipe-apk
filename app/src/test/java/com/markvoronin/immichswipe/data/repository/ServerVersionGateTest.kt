package com.markvoronin.immichswipe.data.repository

import com.markvoronin.immichswipe.core.ConnectionLevel
import com.markvoronin.immichswipe.core.DiagStatus
import com.markvoronin.immichswipe.core.SessionConfig
import com.markvoronin.immichswipe.domain.model.ServerVersion
import com.markvoronin.immichswipe.domain.model.User
import com.markvoronin.immichswipe.testutil.testSessionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ServerVersionGateTest {

    private class FakeChecker : CredentialChecker {
        val versions = mutableMapOf<String, ServerVersion?>()
        var requests = 0
        override suspend fun checkCredentials(baseUrl: String, apiKey: String, headers: Map<String, String>): User =
            error("not used")
        override suspend fun fetchApiKeyPermissions(baseUrl: String, apiKey: String, headers: Map<String, String>) = null
        override suspend fun fetchServerVersion(baseUrl: String, apiKey: String, headers: Map<String, String>): ServerVersion? {
            requests++
            return versions[baseUrl]
        }
    }

    private val old = SessionConfig("https://old.example.com", "key1", "u1")
    private val recent = SessionConfig("https://recent.example.com", "key2", "u2")
    private val sessionManager = testSessionManager()
    private val checker = FakeChecker().apply {
        versions[old.baseUrl] = ServerVersion(1, 134, 0)
        versions[recent.baseUrl] = ServerVersion(2, 5, 0)
    }
    private val gate = ServerVersionGate(sessionManager, checker)

    @Test
    fun `a signed-in account is blocked until its server is updated`() = runTest {
        sessionManager.initialize(old)
        gate.check()
        assertEquals(ServerVersion(1, 134, 0), gate.unsupportedServer.first())

        checker.versions[old.baseUrl] = ServerVersion.MINIMUM
        gate.check()
        assertNull(gate.unsupportedServer.first())
    }

    @Test
    fun `a server that doesn't say changes nothing`() = runTest {
        sessionManager.initialize(old)
        checker.versions[old.baseUrl] = null
        gate.check()
        assertNull(gate.unsupportedServer.first())

        checker.versions[old.baseUrl] = ServerVersion(1, 134, 0)
        gate.check()
        checker.versions[old.baseUrl] = null
        gate.check()
        assertEquals(ServerVersion(1, 134, 0), gate.unsupportedServer.first())
    }

    @Test
    fun `a supported server isn't asked again`() = runTest {
        sessionManager.initialize(recent)
        gate.check()
        gate.check()
        assertEquals(1, checker.requests)
    }

    @Test
    fun `watching follows account switches and logouts`() = runTest {
        sessionManager.initialize(old)
        val watcher = launch(Dispatchers.Unconfined) { gate.watch() }
        assertEquals(ServerVersion(1, 134, 0), gate.unsupportedServer.first())

        sessionManager.initialize(recent)
        assertNull(gate.unsupportedServer.first())

        sessionManager.initialize(old)
        assertEquals(ServerVersion(1, 134, 0), gate.unsupportedServer.first())

        sessionManager.clear()
        assertNull(gate.unsupportedServer.first())
        watcher.cancel()
    }

    @Test
    fun `watching asks again when the server comes within reach`() = runTest {
        sessionManager.initialize(old)
        sessionManager.updateStatus(ConnectionLevel.OFFLINE, DiagStatus.NO_INTERNET)
        checker.versions[old.baseUrl] = null
        val watcher = launch(Dispatchers.Unconfined) { gate.watch() }
        assertNull(gate.unsupportedServer.first())

        checker.versions[old.baseUrl] = ServerVersion(1, 134, 0)
        sessionManager.updateStatus(ConnectionLevel.ONLINE, DiagStatus.CONNECTED)
        assertEquals(ServerVersion(1, 134, 0), gate.unsupportedServer.first())
        watcher.cancel()
    }
}
