package com.markvoronin.immichswipe.data.repository

import com.markvoronin.immichswipe.core.AppLogger
import com.markvoronin.immichswipe.core.SessionManager
import com.markvoronin.immichswipe.core.util.rethrowIfCancelled
import com.markvoronin.immichswipe.core.util.runCatchingCancellable
import com.markvoronin.immichswipe.data.api.AddAssetsToAlbumRequest
import com.markvoronin.immichswipe.data.api.ImmichApi
import com.markvoronin.immichswipe.data.api.SearchAssetsRequest
import com.markvoronin.immichswipe.domain.model.Album
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import retrofit2.HttpException
import java.util.concurrent.atomic.AtomicInteger

/**
 * Albums counting only the photos the user can sort. [nothingToSort] tells per album id whether every photo in it is
 * someone else's; albums the server gave no answer for are left out.
 */
data class RefinedAlbums(
    val albums: List<Album>,
    val nothingToSort: Map<String, Boolean> = emptyMap()
)

// Provided by RepositoryModule (the constructor has optional parameters Dagger cannot satisfy).
class AlbumRepository(
    private val sessionManager: SessionManager,
    private val customApi: ImmichApi? = null,
    private val otherOwners: OtherOwners = OtherOwners.None
) {
    private val api: ImmichApi
        get() = customApi ?: sessionManager.api ?: error("No active API session")

    private val changes = AtomicInteger()

    /** Goes up with every change that can move the counts on the home screen, so it knows when to reload. */
    val changeCount: Int get() = changes.get()

    suspend fun getAlbumsRaw(): List<Album> {
        return api.getAlbums()
    }


    suspend fun getAlbumsForAsset(assetId: String): List<Album> {
        return api.getAlbumsForAsset(assetId)
    }

    suspend fun getAlbumArchiveCount(albumId: String): Int {
        return try {
            api.getSearchStatistics(
                SearchAssetsRequest(albumIds = listOf(albumId), visibility = "archive")
            ).total
        } catch (e: Exception) {
            e.rethrowIfCancelled()
            0
        }
    }

    /**
     * Replaces the server's album counts, which include other users' photos in shared albums, with how many
     * photos [userId] can sort. Archived ones only count with [includeArchived].
     */
    suspend fun refineAlbumCounts(albums: List<Album>, userId: String, includeArchived: Boolean): RefinedAlbums {
        val semaphore = Semaphore(15)
        val otherOwnerIds = otherOwners.names(userId).first().keys
        val refined = coroutineScope {
            albums.map { album ->
                async { semaphore.withPermit { refineAlbumCount(album, userId, otherOwnerIds, includeArchived) } }
            }.awaitAll()
        }
        return RefinedAlbums(
            albums = refined.map { it.first },
            nothingToSort = refined.mapNotNull { (album, nothingToSort) -> nothingToSort?.let { album.id to it } }.toMap()
        )
    }

    /** The album with its own count, and whether all its photos are someone else's (null if unknown). */
    private suspend fun refineAlbumCount(
        album: Album,
        userId: String,
        otherOwnerIds: Set<String>,
        includeArchived: Boolean
    ): Pair<Album, Boolean?> {
        if (album.assetCount == 0) return album to null
        val owners = listOf(userId) + otherOwnerIds.filter { album.hasMember(it) }
        suspend fun countSortable(visibility: String?) = owners.sumOf { getOwnedCount(album.id, userId, it, visibility) }
        return try {
            val count = countSortable(visibility = if (includeArchived) null else "timeline")
            // With archived photos left out, 0 can also mean that all of these photos are archived.
            val nothingToSort = count == 0 && (includeArchived || countSortable(visibility = null) == 0)
            album.copy(assetCount = count) to nothingToSort
        } catch (e: Exception) {
            e.rethrowIfCancelled()
            AppLogger.w("AlbumRepository", "Could not count the user's own photos in album ${album.id}: ${e.message}")
            val archiveCount = if (includeArchived) 0 else getAlbumArchiveCount(album.id)
            album.copy(assetCount = (album.assetCount - archiveCount).coerceAtLeast(0)) to null
        }
    }

    // Immich only counts someone's photos for that person, so another owner's are asked for with their own key. Failing at
    // that only leaves those out.
    private suspend fun getOwnedCount(albumId: String, userId: String, ownerId: String, visibility: String?): Int {
        if (ownerId == userId) return api.getTimeBuckets(albumId, userId, visibility).sumOf { it.count }
        return runCatchingCancellable {
            otherOwners.api(userId, ownerId)?.getTimeBuckets(albumId, ownerId, visibility).orEmpty().sumOf { it.count }
        }.onFailure { AppLogger.w("AlbumRepository", "Could not count another account's photos in album $albumId: ${it.message}") }
            .getOrDefault(0)
    }

    /** Creates an album. A failure is reported to the caller instead of being hidden as null. */
    suspend fun createAlbum(albumName: String, assetIds: List<String>? = null): Result<Album> =
        runCatchingCancellable {
            api.createAlbum(com.markvoronin.immichswipe.data.api.CreateAlbumRequest(
                albumName = albumName,
                assetIds = assetIds
            ))
        }.also { changes.incrementAndGet() }
            .onFailure { AppLogger.e("AlbumRepository", "Error creating album $albumName", it) }

    /** Deletes an album, for everyone it is shared with. Its photos stay in the library. */
    suspend fun deleteAlbum(albumId: String): Result<Unit> =
        runCatchingCancellable {
            val response = api.deleteAlbum(albumId)
            if (!response.isSuccessful) throw HttpException(response)
        }.also { changes.incrementAndGet() }
            .onFailure { AppLogger.e("AlbumRepository", "Error deleting album $albumId", it) }

    suspend fun addAssetToAlbum(albumId: String, assetId: String): Result<Unit> =
        addAssetsToAlbum(albumId, listOf(assetId))

    suspend fun addAssetsToAlbum(albumId: String, assetIds: List<String>): Result<Unit> =
        runCatchingCancellable {
            val response = api.addAssetsToAlbum(albumId, AddAssetsToAlbumRequest(ids = assetIds))
            if (!response.isSuccessful) throw HttpException(response)
        }.also { changes.incrementAndGet() }
            .onFailure { AppLogger.e("AlbumRepository", "Error adding assets to album $albumId", it) }

    suspend fun removeAssetsFromAlbum(albumId: String, assetIds: List<String>): Result<Unit> =
        runCatchingCancellable {
            val response = api.removeAssetsFromAlbum(albumId, AddAssetsToAlbumRequest(ids = assetIds))
            if (!response.isSuccessful) throw HttpException(response)
        }.also { changes.incrementAndGet() }
            .onFailure { AppLogger.e("AlbumRepository", "Error removing assets from album $albumId", it) }
}
