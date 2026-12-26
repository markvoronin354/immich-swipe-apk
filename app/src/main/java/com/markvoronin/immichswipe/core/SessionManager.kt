package com.markvoronin.immichswipe.core

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.ui.graphics.Color
import coil3.SingletonImageLoader
import com.markvoronin.immichswipe.data.api.ImmichApi
import com.markvoronin.immichswipe.data.api.RetrofitFactory
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton


enum class ConnectionLevel(val color: Color) {
    ONLINE(Color(0xFF4CAF50)),  // Vert
    ISSUES(Color(0xFFFF9800)),  // Orange
    OFFLINE(Color(0xFFF44336))  // Rouge
}


enum class DiagStatus {
    CONNECTED,
    AUTH_ERROR,
    UNAVAILABLE,
    UNEXPECTED,
    DNS_ERROR,
    TIMEOUT,
    NO_INTERNET,
    CONNECTION_ERROR,
    LOGGED_OUT,
}

data class ConnectionStatus(
    val level: ConnectionLevel = ConnectionLevel.ONLINE,
    val type: DiagStatus = DiagStatus.CONNECTED,
    val statusCode: Int? = null,
    val rawMessage: String? = null,
    val lastUpdate: Long = System.currentTimeMillis()
)

@Singleton
class SessionManager @Inject constructor(
    @param:ApplicationContext private val context: Context
) {

    @Volatile
    private var config: SessionConfig? = null

    @Volatile
    private var _api: ImmichApi? = null

    val api: ImmichApi?
        get() = _api

    private val _sessionConfig = MutableStateFlow<SessionConfig?>(null)
    val sessionConfig: StateFlow<SessionConfig?> = _sessionConfig.asStateFlow()


    private val _connectionStatus = MutableStateFlow(ConnectionStatus())
    val connectionStatus: StateFlow<ConnectionStatus> = _connectionStatus.asStateFlow()

    val globalShuffleSeed: Long = System.currentTimeMillis()

    private val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            AppLogger.d("SessionManager", "Network restored")
            if (isLoggedIn() && _connectionStatus.value.level == ConnectionLevel.OFFLINE) {
                updateStatus(ConnectionLevel.ONLINE, DiagStatus.CONNECTED)
            }
        }

        override fun onLost(network: Network) {
            AppLogger.d("SessionManager", "Network connection lost")
            // Losing one network (wifi dropping while mobile data takes over) isn't being offline.
            if (isLoggedIn() && !isNetworkAvailable()) {
                updateStatus(ConnectionLevel.OFFLINE, DiagStatus.NO_INTERNET)
            }
        }
    }

    init {
        registerNetworkCallback()
    }

    private fun registerNetworkCallback() {
        try {
            // Follows the network the system uses, so onLost means that one went away, not just any network.
            connectivityManager?.registerDefaultNetworkCallback(networkCallback)
        } catch (e: Exception) {
            AppLogger.e("SessionManager", "Failed to register network callback: ${e.message}")
        }
    }

    fun isNetworkAvailable(): Boolean {
        val cm = connectivityManager ?: return false
        val activeNetwork = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(activeNetwork) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun updateStatus(level: ConnectionLevel, type: DiagStatus, statusCode: Int? = null, rawMessage: String? = null) {
        _connectionStatus.value = ConnectionStatus(level, type, statusCode, rawMessage)
    }

    private fun clearImageCache() {
        try {
            SingletonImageLoader.get(context).memoryCache?.clear()
        } catch (e: Exception) {
            AppLogger.e("SessionManager", "Error clearing Coil memory cache: ${e.message}")
        }
    }

    @Synchronized
    fun initialize(config: SessionConfig) {
        // Login and the saved-session observer both initialize the same session; rebuilding it would drop the
        // HTTP client, the image cache and the connection status for nothing.
        if (config == this.config && _api != null) return
        clearImageCache()
        this.config = config
        this._api = RetrofitFactory.create(config) { level, type, statusCode, rawMessage ->
            updateStatus(level, type, statusCode, rawMessage)
        }
        // Only now: its observers start loading right away, and would still use the previous account's API.
        this._sessionConfig.value = config
        val initialLevel = if (isNetworkAvailable()) ConnectionLevel.ONLINE else ConnectionLevel.OFFLINE
        val initialType = if (isNetworkAvailable()) DiagStatus.CONNECTED else DiagStatus.NO_INTERNET
        this._connectionStatus.value = ConnectionStatus(initialLevel, initialType)
        AppLogger.i("SessionManager", "Session initialized for user ${config.userId} at ${config.baseUrl}")
    }

    @Synchronized
    fun clear() {
        clearImageCache()
        config = null
        _sessionConfig.value = null
        _api = null
        _connectionStatus.value = ConnectionStatus(ConnectionLevel.OFFLINE, DiagStatus.LOGGED_OUT)
        AppLogger.i("SessionManager", "Session cleared / user logged out")
    }

    fun isLoggedIn(): Boolean = _api != null
    fun getBaseUrl(): String? = config?.baseUrl

    /**
     * Short one-way fingerprint of the active session (user, server and key). It changes exactly when
     * any of them changes, so it can key UI state without exposing the API key itself.
     */
    fun sessionFingerprint(): String? = config?.let {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest("${it.userId}|${it.baseUrl}|${it.apiKey}".toByteArray(Charsets.UTF_8))
        digest.take(6).joinToString("") { b -> "%02x".format(b) }
    }
    fun getUserId(): String? = config?.userId
}
