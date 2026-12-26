package com.markvoronin.immichswipe.core

import com.markvoronin.immichswipe.data.api.ImmichApi
import com.markvoronin.immichswipe.testutil.testSessionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Test

class SessionManagerTest {

    @Test
    fun `a new session is only announced once its api is in place`() = runTest {
        val sessionManager = testSessionManager()
        sessionManager.initialize(SessionConfig("https://photos.example.com", "key1", "u1"))
        val firstApi = sessionManager.api

        val seen = mutableListOf<Pair<String?, ImmichApi?>>()
        val observer = launch(Dispatchers.Unconfined) {
            sessionManager.sessionConfig.collect { seen += it?.userId to sessionManager.api }
        }
        sessionManager.initialize(SessionConfig("https://photos.example.com", "key2", "u2"))
        observer.cancel()

        assertEquals(listOf("u1", "u2"), seen.map { it.first })
        assertNotSame(firstApi, seen.last().second)
    }
}
