package com.markvoronin.immichswipe.data.repository

import com.markvoronin.immichswipe.data.api.ImmichApi
import com.markvoronin.immichswipe.data.api.SearchStatisticsResponse
import com.markvoronin.immichswipe.data.api.TimeBucket
import com.markvoronin.immichswipe.domain.model.Album
import com.markvoronin.immichswipe.domain.model.AlbumMember
import com.markvoronin.immichswipe.domain.model.AlbumUser
import com.markvoronin.immichswipe.testutil.FakeOtherOwners
import com.markvoronin.immichswipe.testutil.RecordedCall
import com.markvoronin.immichswipe.testutil.fake
import com.markvoronin.immichswipe.testutil.testSessionManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class AlbumRepositoryTest {

    private val album = Album(id = "a1", albumName = "SKIP", assetCount = 0, albumThumbnailAssetId = null)

    private fun repo(handler: (String) -> Any?): Pair<AlbumRepository, MutableList<RecordedCall>> {
        val calls = mutableListOf<RecordedCall>()
        val api = fake<ImmichApi>(calls) { name, _ -> handler(name) }
        return AlbumRepository(testSessionManager(), api) to calls
    }

    @Test
    fun `createAlbum returns the album on success`() = runBlocking {
        val (repo, _) = repo { album }
        assertEquals(album, repo.createAlbum("SKIP").getOrThrow())
    }

    @Test
    fun `createAlbum reports the failure instead of null`() = runBlocking {
        val (repo, _) = repo { throw IllegalStateException("server down") }
        val result = repo.createAlbum("SKIP")
        assertTrue(result.isFailure)
        assertEquals("server down", result.exceptionOrNull()?.message)
    }

    @Test
    fun `adding assets succeeds on a successful response`() = runBlocking {
        val (repo, calls) = repo { Response.success(Unit) }
        assertTrue(repo.addAssetsToAlbum("a1", listOf("x")).isSuccess)
        assertTrue(repo.addAssetToAlbum("a1", "y").isSuccess)
        assertEquals(2, calls.count { it.name == "addAssetsToAlbum" })
    }

    @Test
    fun `deleting an album reports success and refusal`() = runBlocking {
        val (repo, calls) = repo { Response.success(Unit) }
        assertTrue(repo.deleteAlbum("a1").isSuccess)
        assertEquals(listOf("deleteAlbum"), calls.map { it.name })

        val (refusing, _) = repo { Response.error<Unit>(403, "".toResponseBody()) }
        assertEquals(403, (refusing.deleteAlbum("a1").exceptionOrNull() as HttpException).code())
    }

    @Test
    fun `an unsuccessful response becomes a failure carrying the http code`() = runBlocking {
        val rejected = Response.error<Unit>(403, "".toResponseBody())
        val (repo, _) = repo { rejected }

        val add = repo.addAssetsToAlbum("a1", listOf("x"))
        assertEquals(403, (add.exceptionOrNull() as HttpException).code())
        val remove = repo.removeAssetsFromAlbum("a1", listOf("x"))
        assertEquals(403, (remove.exceptionOrNull() as HttpException).code())
    }

    @Test
    fun `a thrown error becomes a failure`() = runBlocking {
        val (repo, _) = repo { throw java.io.IOException("offline") }
        assertTrue(repo.addAssetsToAlbum("a1", listOf("x")).isFailure)
        assertTrue(repo.removeAssetsFromAlbum("a1", listOf("x")).isFailure)
    }

    @Test
    fun `cancellation is propagated and not turned into a failure`() {
        val (repo, _) = repo { throw CancellationException("cancelled") }
        try {
            runBlocking { repo.addAssetsToAlbum("a1", listOf("x")) }
            fail("cancellation must not be captured")
        } catch (e: CancellationException) {
            assertEquals("cancelled", e.message)
        }
    }

    private val shared = Album(id = "s1", albumName = "Shared", assetCount = 4, albumThumbnailAssetId = null)

    /** A server on which the user owns [timeline] visible and [archived] archived photos in every album. */
    private fun countingRepo(timeline: Int, archived: Int): Pair<AlbumRepository, MutableList<RecordedCall>> {
        val calls = mutableListOf<RecordedCall>()
        val api = fake<ImmichApi>(calls) { _, args ->
            if (args[2] == "timeline") listOf(TimeBucket(timeline)) else listOf(TimeBucket(timeline), TimeBucket(archived))
        }
        return AlbumRepository(testSessionManager(), api) to calls
    }

    @Test
    fun `album counts leave out other people's photos`() = runBlocking {
        val (repo, calls) = countingRepo(timeline = 2, archived = 1)

        val refined = repo.refineAlbumCounts(listOf(shared), "u1", includeArchived = false)
        assertEquals(2, refined.albums.single().assetCount)
        assertEquals(mapOf("s1" to false), refined.nothingToSort)
        assertEquals(listOf("s1", "u1", "timeline"), calls.single().args)

        val withArchived = repo.refineAlbumCounts(listOf(shared), "u1", includeArchived = true)
        assertEquals(3, withArchived.albums.single().assetCount)
    }

    @Test
    fun `only an album without any of the user's photos has nothing to sort`() = runBlocking {
        val (theirs, _) = countingRepo(timeline = 0, archived = 0)
        assertEquals(mapOf("s1" to true), theirs.refineAlbumCounts(listOf(shared), "u1", includeArchived = false).nothingToSort)

        val (allArchived, _) = countingRepo(timeline = 0, archived = 2)
        assertEquals(mapOf("s1" to false), allArchived.refineAlbumCounts(listOf(shared), "u1", includeArchived = false).nothingToSort)
    }

    @Test
    fun `an empty album is not counted again`() = runBlocking {
        val (repo, calls) = countingRepo(timeline = 0, archived = 0)
        assertEquals(RefinedAlbums(listOf(album)), repo.refineAlbumCounts(listOf(album), "u1", includeArchived = false))
        assertTrue(calls.isEmpty())
    }

    @Test
    fun `without an own count only the archived photos are taken off`() = runBlocking {
        val (repo, _) = repo { name ->
            if (name == "getTimeBuckets") throw java.io.IOException("unsupported") else SearchStatisticsResponse(total = 1)
        }
        val refined = repo.refineAlbumCounts(listOf(shared), "u1", includeArchived = false)
        assertEquals(RefinedAlbums(listOf(shared.copy(assetCount = 3))), refined)
        assertEquals(4, repo.refineAlbumCounts(listOf(shared), "u1", includeArchived = true).albums.single().assetCount)
    }

    @Test
    fun `album counts add the photos of other accounts in the album, asked for with their own key`() = runBlocking {
        val ownCalls = mutableListOf<RecordedCall>()
        val theirCalls = mutableListOf<RecordedCall>()
        val owners = FakeOtherOwners(
            mapOf("u2" to "Bea", "u3" to "Not in the album", "u4" to "Failing"),
            mapOf(
                "u2" to fake<ImmichApi>(theirCalls) { _, _ -> listOf(TimeBucket(3)) },
                "u3" to fake<ImmichApi> { _, _ -> listOf(TimeBucket(50)) },
                "u4" to fake<ImmichApi> { _, _ -> throw java.io.IOException("offline") }
            )
        )
        val repo = AlbumRepository(testSessionManager(), fake<ImmichApi>(ownCalls) { _, _ -> listOf(TimeBucket(0)) }, owners)
        val album = shared.copy(ownerId = "u2", albumUsers = listOf(AlbumUser(AlbumMember("u1")), AlbumUser(AlbumMember("u4"))))

        val refined = repo.refineAlbumCounts(listOf(album), "u1", includeArchived = false)

        assertEquals(3, refined.albums.single().assetCount)
        assertEquals(mapOf("s1" to false), refined.nothingToSort)
        assertEquals(listOf("s1", "u1", "timeline"), ownCalls.single().args)
        assertEquals(listOf("s1", "u2", "timeline"), theirCalls.single().args)
    }
}
