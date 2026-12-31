package com.markvoronin.immichswipe.data.repository

import com.markvoronin.immichswipe.core.SessionManager
import com.markvoronin.immichswipe.core.SortOrder
import com.markvoronin.immichswipe.data.api.AlbumDetailResponse
import com.markvoronin.immichswipe.data.api.ImmichApi
import com.markvoronin.immichswipe.data.api.SearchAssetResult
import com.markvoronin.immichswipe.data.api.SearchAssetsRequest
import com.markvoronin.immichswipe.data.api.SearchResponse
import com.markvoronin.immichswipe.data.api.SearchStatisticsResponse
import com.markvoronin.immichswipe.data.local.dao.AlbumAssetDao
import com.markvoronin.immichswipe.data.local.entity.AlbumAssetEntity
import com.markvoronin.immichswipe.data.local.entity.AlbumSyncStateEntity
import com.markvoronin.immichswipe.domain.model.Album
import com.markvoronin.immichswipe.domain.model.Asset
import com.markvoronin.immichswipe.testutil.FakeOtherOwners
import com.markvoronin.immichswipe.testutil.RecordedCall
import com.markvoronin.immichswipe.testutil.fake
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AssetRepositorySyncTest {

    private fun asset(id: String, ownerId: String = "u") =
        Asset(id = id, ownerId = ownerId, fileCreatedAt = "", type = "IMAGE")

    @Test
    fun `a shared album skips assets owned by someone else and never caches them`() = runBlocking {
        val db = linkedMapOf<String, AlbumAssetEntity>()
        @Suppress("UNCHECKED_CAST")
        val dao = fake<AlbumAssetDao> { name, args ->
            when (name) {
                "getAssetsChronologicalDesc" -> db.values.toList()
                "getAssetCountForAlbum" -> db.size
                "insertAlbumAssets" -> (args[0] as List<AlbumAssetEntity>).forEach { db[it.assetId] = it }
                else -> Unit
            }
        }
        val sessionManager = mockk<SessionManager> { every { getUserId() } returns "u" }
        val api = fake<ImmichApi> { name, _ ->
            when (name) {
                "getAlbumDetail" -> AlbumDetailResponse(
                    id = "shared", albumName = "Shared",
                    assets = listOf(asset("mine"), asset("theirs", ownerId = "other"))
                )
                else -> Unit
            }
        }
        val repo = AssetRepository(sessionManager, api, dao)

        val batches = repo.getAssetsByAlbum("shared", userId = "u").toList()

        assertEquals(listOf("mine"), batches.last().assets.map { it.id })
        assertEquals(setOf("theirs"), batches.last().foreignAssetIds)
        assertEquals(listOf("mine"), db.keys.toList())
    }

    @Test
    fun `a search skips assets owned by someone else and leaves them out of the total`() = runBlocking {
        val db = linkedMapOf<String, AlbumAssetEntity>()
        @Suppress("UNCHECKED_CAST")
        val dao = fake<AlbumAssetDao> { name, args ->
            when (name) {
                "getAssetsChronologicalDesc" -> db.values.toList()
                "getAssetCountForAlbum" -> db.size
                "insertAlbumAssets" -> (args[0] as List<AlbumAssetEntity>).forEach { db[it.assetId] = it }
                else -> Unit
            }
        }
        val sessionManager = mockk<SessionManager> { every { getUserId() } returns "u" }
        val api = fake<ImmichApi> { name, _ ->
            when (name) {
                "getSearchStatistics" -> SearchStatisticsResponse(2)
                "searchAssets" -> SearchResponse(
                    SearchAssetResult(listOf(asset("mine"), asset("partner", ownerId = "other")), 2)
                )
                else -> Unit
            }
        }
        val repo = AssetRepository(sessionManager, api, dao)

        val batches = repo.getAssetsByAlbum(Album.VIRTUAL_ALL_ID, userId = "u").toList()

        assertEquals(listOf("mine"), batches.last().assets.map { it.id })
        assertEquals(setOf("partner"), batches.last().foreignAssetIds)
        assertEquals(1, batches.last().total)
        assertEquals(listOf("mine"), db.keys.toList())
    }

    @Test
    fun `a live photo's hidden motion clip is skipped and never cached`() = runBlocking {
        val db = linkedMapOf<String, AlbumAssetEntity>()
        @Suppress("UNCHECKED_CAST")
        val dao = fake<AlbumAssetDao> { name, args ->
            when (name) {
                "getAssetsChronologicalDesc" -> db.values.toList()
                "getAssetCountForAlbum" -> db.size
                "insertAlbumAssets" -> (args[0] as List<AlbumAssetEntity>).forEach { db[it.assetId] = it }
                else -> Unit
            }
        }
        val sessionManager = mockk<SessionManager> { every { getUserId() } returns "u" }
        val api = fake<ImmichApi> { name, _ ->
            when (name) {
                "getSearchStatistics" -> SearchStatisticsResponse(2)
                "searchAssets" -> SearchResponse(
                    SearchAssetResult(
                        listOf(
                            asset("photo").copy(livePhotoVideoId = "clip"),
                            asset("clip").copy(type = "VIDEO", visibility = "hidden")
                        ),
                        2
                    )
                )
                else -> Unit
            }
        }
        val repo = AssetRepository(sessionManager, api, dao)

        val batches = repo.getAssetsByAlbum(Album.VIRTUAL_ALL_ID, userId = "u").toList()

        assertEquals(listOf("photo"), batches.last().assets.map { it.id })
        assertEquals("clip", batches.last().assets.single().livePhotoVideoId)
        assertEquals(1, batches.last().total)
        assertEquals(listOf("photo"), db.keys.toList())
    }

    @Test
    fun `assets removed locally while a sync is paging are not brought back by it`() = runBlocking {
        // The local cache already holds a1; the server has a1 on page 1 and a2, a3 on page 2.
        val db = linkedMapOf("a1" to AlbumAssetEntity(Album.VIRTUAL_ALL_ID, "a1", "u"))
        @Suppress("UNCHECKED_CAST")
        val dao = fake<AlbumAssetDao> { name, args ->
            when (name) {
                "getAssetsChronologicalDesc" -> db.values.toList()
                "getAssetCountForAlbum" -> db.size
                "insertAlbumAssets" -> (args[0] as List<AlbumAssetEntity>).forEach { db[it.assetId] = it }
                "deleteAssets" -> (args[0] as List<String>).forEach { db.remove(it) }
                "deleteAlbumAssets" -> (args[2] as List<String>).forEach { db.remove(it) }
                "getSyncState" -> null
                else -> Unit
            }
        }
        val sessionManager = mockk<SessionManager> { every { getUserId() } returns "u" }
        lateinit var repo: AssetRepository
        val api = fake<ImmichApi> { name, args ->
            when (name) {
                "getSearchStatistics" -> SearchStatisticsResponse(3)
                "searchAssets" -> if ((args[0] as SearchAssetsRequest).page == 1) {
                    SearchResponse(SearchAssetResult(listOf(asset("a1")), 3, nextPage = "2"))
                } else {
                    // a1 and a3 are deleted while page 2 is in flight: its response predates the delete.
                    runBlocking { repo.deleteLocalAssets(listOf("a1", "a3")) }
                    SearchResponse(SearchAssetResult(listOf(asset("a2"), asset("a3")), 3))
                }
                else -> Unit
            }
        }
        repo = AssetRepository(sessionManager, api, dao)

        val batches = repo.getAssetsByAlbum(Album.VIRTUAL_ALL_ID, userId = "u").toList()

        // Cache snapshot, page 1 (before the delete), page 2, then the final batch read back from the cache.
        assertEquals(
            listOf(listOf("a1"), listOf("a1"), listOf("a2"), listOf("a2")),
            batches.map { batch -> batch.assets.map { it.id } }
        )
        assertEquals(listOf("a2"), db.keys.toList())
    }

    @Test
    fun `a non-chronological first sync reports progress only and sends the assets once at the end`() = runBlocking {
        // Empty cache; the server has a1 on page 1 and a2 on page 2.
        val db = linkedMapOf<String, AlbumAssetEntity>()
        @Suppress("UNCHECKED_CAST")
        val dao = fake<AlbumAssetDao> { name, args ->
            when (name) {
                "getAssetsShuffled" -> db.values.toList()
                "getAssetCountForAlbum" -> db.size
                "insertAlbumAssets" -> (args[0] as List<AlbumAssetEntity>).forEach { db[it.assetId] = it }
                "getSyncState" -> null
                else -> Unit
            }
        }
        val sessionManager = mockk<SessionManager> { every { getUserId() } returns "u" }
        val api = fake<ImmichApi> { name, args ->
            when (name) {
                "getSearchStatistics" -> SearchStatisticsResponse(2)
                "searchAssets" -> if ((args[0] as SearchAssetsRequest).page == 1) {
                    SearchResponse(SearchAssetResult(listOf(asset("a1")), 2, nextPage = "2"))
                } else {
                    SearchResponse(SearchAssetResult(listOf(asset("a2")), 2))
                }
                else -> Unit
            }
        }
        val repo = AssetRepository(sessionManager, api, dao)

        val batches = repo.getAssetsByAlbum(Album.VIRTUAL_ALL_ID, userId = "u", sortOrder = SortOrder.SHUFFLED).toList()

        val progress = batches.dropLast(1)
        assertTrue(progress.all { it.isProgressOnly && it.assets.isEmpty() })
        assertEquals(listOf(1, 2), progress.map { it.loadedCount })
        assertEquals(setOf("a1", "a2"), batches.last().assets.map { it.id }.toSet())
        assertFalse(batches.last().isProgressOnly)
    }

    @Test
    fun `a pending rotation survives the album's cache being rewritten`() = runBlocking {
        val db = linkedMapOf("a1" to AlbumAssetEntity("album", "a1", "u", rotation = 90))
        @Suppress("UNCHECKED_CAST")
        val dao = fake<AlbumAssetDao> { name, args ->
            when (name) {
                "getAssetsChronologicalDesc" -> db.values.toList()
                "clearAlbumRelations" -> db.clear()
                "insertAlbumAssets" -> (args[0] as List<AlbumAssetEntity>).forEach { db[it.assetId] = it }
                else -> Unit
            }
        }
        val sessionManager = mockk<SessionManager> { every { getUserId() } returns "u" }
        val api = fake<ImmichApi> { name, _ ->
            when (name) {
                "getAlbumDetail" -> AlbumDetailResponse(id = "album", albumName = "Album", assets = listOf(asset("a1"), asset("a2")))
                else -> Unit
            }
        }
        val repo = AssetRepository(sessionManager, api, dao)

        val batches = repo.getAssetsByAlbum("album", userId = "u").toList()

        assertEquals(90, db.getValue("a1").rotation)
        assertEquals(0, db.getValue("a2").rotation)
        assertEquals(90, batches.last().assets.single { it.id == "a1" }.rotation)
    }

    @Test
    fun `hidden clips on a later page are left out of the total and the next open uses the cache`() = runBlocking {
        // The server counts 4 assets: a1, a2 on page 1, then a3 and a hidden live-photo clip on page 2.
        val db = linkedMapOf<String, AlbumAssetEntity>()
        val syncStates = mutableMapOf<String, AlbumSyncStateEntity>()
        @Suppress("UNCHECKED_CAST")
        val dao = fake<AlbumAssetDao> { name, args ->
            when (name) {
                "getAssetsChronologicalDesc" -> db.values.toList()
                "getAssetCountForAlbum" -> db.size
                "insertAlbumAssets" -> (args[0] as List<AlbumAssetEntity>).forEach { db[it.assetId] = it }
                "getSyncState" -> syncStates[args[0] as String]
                "upsertSyncState" -> (args[0] as AlbumSyncStateEntity).let { syncStates[it.albumId] = it }
                else -> Unit
            }
        }
        val sessionManager = mockk<SessionManager> { every { getUserId() } returns "u" }
        val apiCalls = mutableListOf<RecordedCall>()
        val api = fake<ImmichApi>(apiCalls) { name, args ->
            when (name) {
                "getSearchStatistics" -> SearchStatisticsResponse(4)
                "searchAssets" -> if ((args[0] as SearchAssetsRequest).page == 1) {
                    SearchResponse(SearchAssetResult(listOf(asset("a1"), asset("a2")), 4, nextPage = "2"))
                } else {
                    SearchResponse(
                        SearchAssetResult(listOf(asset("a3"), asset("clip").copy(type = "VIDEO", visibility = "hidden")), 4)
                    )
                }
                else -> Unit
            }
        }
        val repo = AssetRepository(sessionManager, api, dao)

        val first = repo.getAssetsByAlbum(Album.VIRTUAL_ALL_ID, userId = "u").toList()

        assertEquals(listOf("a1", "a2", "a3"), first.last().assets.map { it.id })
        assertEquals(3, first.last().total)
        assertEquals(AlbumSyncStateEntity(Album.VIRTUAL_ALL_ID, "u", rawServerTotal = 4, ownedCount = 3), syncStates[Album.VIRTUAL_ALL_ID])

        apiCalls.clear()
        val second = repo.getAssetsByAlbum(Album.VIRTUAL_ALL_ID, userId = "u").toList()

        assertTrue(second.last().isLocalCache)
        assertEquals(3, second.last().total)
        val pagesFetched = apiCalls.filter { it.name == "searchAssets" }.map { (it.args[0] as SearchAssetsRequest).page }
        assertEquals(listOf(1), pagesFetched)
    }

    /** A shared album with a photo of the user, of the other account "other", and of the unknown "stranger". */
    private fun sharedAlbumRepo(db: MutableMap<String, AlbumAssetEntity>, owners: OtherOwners): AssetRepository {
        @Suppress("UNCHECKED_CAST")
        val dao = fake<AlbumAssetDao> { name, args ->
            when (name) {
                "getAssetsChronologicalDesc" -> db.values.toList()
                "getAssetCountForAlbum" -> db.size
                "insertAlbumAssets" -> (args[0] as List<AlbumAssetEntity>).forEach { db[it.assetId] = it }
                "deleteAlbumAssets" -> (args[2] as List<String>).forEach { db.remove(it) }
                "getAssetsByIds" -> db.values.filter { it.assetId in args[1] as List<String> }
                else -> Unit
            }
        }
        val api = fake<ImmichApi> { name, args ->
            when (name) {
                "getAlbumDetail" -> AlbumDetailResponse(
                    id = "shared", albumName = "Shared",
                    assets = listOf(asset("mine"), asset("theirs", "other"), asset("strange", "stranger"))
                )
                "getAssetDetail" -> asset(args[0] as String, "other")
                else -> Unit
            }
        }
        return AssetRepository(mockk<SessionManager> { every { getUserId() } returns "u" }, api, dao, owners)
    }

    @Test
    fun `a shared album keeps the photos of the user's other accounts and remembers whose they are`() = runBlocking {
        val db = linkedMapOf<String, AlbumAssetEntity>()
        val repo = sharedAlbumRepo(db, FakeOtherOwners(mapOf("other" to "Bea")))

        val last = repo.getAssetsByAlbum("shared", userId = "u").toList().last()

        assertEquals(mapOf("mine" to "u", "theirs" to "other"), last.assets.associate { it.id to it.ownerId })
        assertEquals(setOf("strange"), last.foreignAssetIds)
        assertEquals(mapOf("mine" to "u", "theirs" to "other"), db.mapValues { it.value.ownerId })
        // One from the cache, one only the server knows.
        assertEquals(mapOf("theirs" to "other", "uncached" to "other"), repo.otherOwnersOf(listOf("mine", "theirs", "uncached"), "u"))
    }

    @Test
    fun `cached photos of an account that can't be used any more are dropped at once`() = runBlocking {
        val db = linkedMapOf(
            "mine" to AlbumAssetEntity("shared", "mine", "u"),
            "theirs" to AlbumAssetEntity("shared", "theirs", "u", ownerId = "other")
        )
        val batches = sharedAlbumRepo(db, OtherOwners.None).getAssetsByAlbum("shared", userId = "u").toList()

        batches.forEach { batch -> assertEquals(listOf("mine"), batch.assets.map { it.id }) }
        assertEquals(setOf("mine"), db.keys)
    }
}
