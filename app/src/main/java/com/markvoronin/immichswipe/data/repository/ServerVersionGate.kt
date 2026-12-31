package com.markvoronin.immichswipe.data.repository

import com.markvoronin.immichswipe.core.AppLogger
import com.markvoronin.immichswipe.core.ConnectionLevel
import com.markvoronin.immichswipe.core.SessionConfig
import com.markvoronin.immichswipe.core.SessionManager
import com.markvoronin.immichswipe.domain.model.ServerVersion
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Finds out whether the active account's server is recent enough. The login checks this too, but accounts can be
 * older than that check, and servers can change.
 */
@Singleton
class ServerVersionGate @Inject constructor(
    private val sessionManager: SessionManager,
    private val credentialChecker: CredentialChecker
) {
    private data class Answer(val session: SessionConfig, val version: ServerVersion)

    private val answer = MutableStateFlow<Answer?>(null)

    /** The active server's version if it is too old to use safely, otherwise null. */
    val unsupportedServer: Flow<ServerVersion?> =
        combine(sessionManager.sessionConfig, answer) { session, answer ->
            answer?.takeIf { it.session == session && !it.version.isSupported }?.version
        }.distinctUntilChanged()

    /** Checks now, and again on an account switch and whenever the connection changes. Runs until cancelled. */
    suspend fun watch() {
        combine(sessionManager.sessionConfig, sessionManager.connectionStatus) { session, status ->
            session to (status.level == ConnectionLevel.ONLINE)
        }.distinctUntilChanged().collectLatest { check() }
    }

    /**
     * Asks the server, unless it is already known to be recent enough. A server that can't be reached or doesn't
     * say changes nothing.
     */
    suspend fun check() {
        val session = sessionManager.sessionConfig.value ?: return
        if (answer.value?.let { it.session == session && it.version.isSupported } == true) return
        val version = credentialChecker.fetchServerVersion(session.baseUrl, session.apiKey, session.headers) ?: return
        if (sessionManager.sessionConfig.value != session) return
        if (!version.isSupported) {
            AppLogger.e("Auth", "Server $version is older than ${ServerVersion.MINIMUM}, the oldest supported")
        }
        answer.value = Answer(session, version)
    }
}
