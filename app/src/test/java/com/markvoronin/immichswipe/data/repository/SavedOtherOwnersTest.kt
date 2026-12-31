package com.markvoronin.immichswipe.data.repository

import com.markvoronin.immichswipe.data.local.entity.UserAccountEntity
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SavedOtherOwnersTest {

    private fun account(id: String, url: String = "https://photos.example.com", key: String = "k$id", name: String? = "Name $id") =
        UserAccountEntity(
            userId = id, baseUrl = url, apiKey = key, userName = name,
            userEmail = "$id@example.com", avatarColor = "blue", lastActive = 1L
        )

    private fun owners(isOn: Boolean, vararg accounts: UserAccountEntity) = SavedOtherOwners(
        mockk { every { sortOthersPhotos } returns flowOf(isOn) },
        mockk { every { allAccounts } returns flowOf(accounts.toList()) }
    )

    @Test
    fun `nobody else's photos can be sorted while the setting is off`() = runBlocking {
        val owners = owners(isOn = false, account("u1"), account("u2"))

        assertEquals(emptyMap<String, String>(), owners.names("u1").first())
        assertNull(owners.api("u1", "u2"))
    }

    @Test
    fun `the other accounts on the same server are named, by email without a name`() = runBlocking {
        val owners = owners(isOn = true, account("u1"), account("u2", url = "https://photos.example.com/"), account("u3", name = null))

        assertEquals(mapOf("u2" to "Name u2", "u3" to "u3@example.com"), owners.names("u1").first())
        assertNotNull(owners.api("u1", "u2"))
        assertNull(owners.api("u1", "u1"))
    }

    @Test
    fun `accounts on another server or without a readable key are left out`() {
        val accounts = listOf(
            account("u1"),
            account("host", url = "https://other.example.com"),
            account("port", url = "https://photos.example.com:8443"),
            account("scheme", url = "http://photos.example.com"),
            account("keyless", key = ""),
            account("same")
        )

        assertEquals(listOf("same"), SavedOtherOwners.othersOnSameServer(accounts, "u1").map { it.userId })
        assertEquals(emptyList<String>(), SavedOtherOwners.othersOnSameServer(accounts, "unknown").map { it.userId })
    }
}
