package com.markvoronin.immichswipe.testutil

import com.markvoronin.immichswipe.data.api.ImmichApi
import com.markvoronin.immichswipe.data.repository.OtherOwners
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** Other accounts whose photos can be sorted, by user id. Each has its own API in [apis]. */
class FakeOtherOwners(names: Map<String, String>, private val apis: Map<String, ImmichApi> = emptyMap()) : OtherOwners {
    val names = MutableStateFlow(names)
    override fun names(userId: String): Flow<Map<String, String>> = names
    override suspend fun api(userId: String, ownerId: String): ImmichApi? = apis[ownerId]
}
