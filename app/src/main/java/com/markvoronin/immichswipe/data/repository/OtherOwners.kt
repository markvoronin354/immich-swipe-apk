package com.markvoronin.immichswipe.data.repository

import com.markvoronin.immichswipe.core.SessionConfig
import com.markvoronin.immichswipe.core.net.CustomHeaders
import com.markvoronin.immichswipe.data.api.ImmichApi
import com.markvoronin.immichswipe.data.api.RetrofitFactory
import com.markvoronin.immichswipe.data.local.entity.UserAccountEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The other accounts whose photos can be sorted in shared albums. Immich only lets a photo's owner change it, so those
 * changes are sent with the owner's own API key.
 */
interface OtherOwners {
    /** The names of the accounts [userId] can sort photos of, by user id. Empty while the setting is off. */
    fun names(userId: String): Flow<Map<String, String>>

    /** The API signed in as [ownerId], or null if [userId] can't sort that account's photos (any more). */
    suspend fun api(userId: String, ownerId: String): ImmichApi?

    /** Leaves everyone else's photos alone. */
    object None : OtherOwners {
        override fun names(userId: String): Flow<Map<String, String>> = flowOf(emptyMap())
        override suspend fun api(userId: String, ownerId: String): ImmichApi? = null
    }
}

/** The accounts saved in the app, as far as they are on the same server. */
@Singleton
class SavedOtherOwners @Inject constructor(
    private val sessionRepository: SessionRepository,
    private val accountRepository: AccountRepository
) : OtherOwners {

    private val apis = ConcurrentHashMap<SessionConfig, ImmichApi>()

    private fun accounts(userId: String): Flow<List<UserAccountEntity>> =
        combine(sessionRepository.sortOthersPhotos, accountRepository.allAccounts) { isOn, accounts ->
            if (isOn) othersOnSameServer(accounts, userId) else emptyList()
        }

    override fun names(userId: String): Flow<Map<String, String>> =
        accounts(userId).map { accounts ->
            accounts.associate { it.userId to (it.userName?.takeIf(String::isNotBlank) ?: it.userEmail) }
        }.distinctUntilChanged()

    override suspend fun api(userId: String, ownerId: String): ImmichApi? {
        val account = accounts(userId).first().firstOrNull { it.userId == ownerId } ?: return null
        val config = SessionConfig(account.baseUrl, account.apiKey, account.userId, CustomHeaders.parse(account.customHeaders))
        // Without a status callback: the connection status shown in the app is about the active account.
        return apis.getOrPut(config) { RetrofitFactory.create(config) }
    }

    internal companion object {
        /** The [accounts] on the server of [userId], without that account itself and those whose key can't be read. */
        fun othersOnSameServer(accounts: List<UserAccountEntity>, userId: String): List<UserAccountEntity> {
            val server = accounts.firstOrNull { it.userId == userId }?.server() ?: return emptyList()
            return accounts.filter { it.userId != userId && it.apiKey.isNotEmpty() && it.server() == server }
        }

        // Compared by address and not just by user id: a server restored from another one's backup has the same ids.
        private fun UserAccountEntity.server(): String? =
            baseUrl.trim().toHttpUrlOrNull()?.let { "${it.scheme}://${it.host}:${it.port}${it.encodedPath.trimEnd('/')}" }
    }
}
