package com.markvoronin.immichswipe.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.markvoronin.immichswipe.core.AppLogger
import com.markvoronin.immichswipe.core.SessionManager
import com.markvoronin.immichswipe.data.repository.AccountRepository
import com.markvoronin.immichswipe.data.repository.ServerVersionGate
import com.markvoronin.immichswipe.data.repository.SessionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Another saved account to switch to. */
data class OtherAccount(val userId: String, val label: String)

@HiltViewModel
class UnsupportedServerViewModel @Inject constructor(
    private val serverVersionGate: ServerVersionGate,
    private val accountRepository: AccountRepository,
    private val sessionRepository: SessionRepository,
    private val sessionManager: SessionManager
) : ViewModel() {

    private val _isChecking = MutableStateFlow(false)
    val isChecking: StateFlow<Boolean> = _isChecking.asStateFlow()

    val otherAccounts: StateFlow<List<OtherAccount>> =
        combine(accountRepository.allAccounts, sessionManager.sessionConfig) { accounts, session ->
            accounts.filter { it.userId != session?.userId }
                .map { OtherAccount(it.userId, it.userEmail.ifBlank { it.userName.orEmpty() }) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun tryAgain() {
        if (_isChecking.value) return
        _isChecking.value = true
        viewModelScope.launch {
            try {
                serverVersionGate.check()
            } finally {
                _isChecking.value = false
            }
        }
    }

    fun switchAccount(userId: String) {
        viewModelScope.launch {
            val account = accountRepository.getAccount(userId) ?: return@launch
            AppLogger.i("Auth", "Switching to account ${account.userName} ($userId)")
            accountRepository.updateLastActive(userId)
            sessionRepository.saveSession(baseUrl = account.baseUrl, token = account.apiKey, userId = account.userId)
        }
    }

    fun logout() {
        viewModelScope.launch {
            sessionManager.getUserId()?.let { accountRepository.deleteAccount(it) }
            sessionRepository.clearSession()
        }
    }
}
