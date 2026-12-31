package com.markvoronin.immichswipe.data.repository

import com.markvoronin.immichswipe.core.AppLogger
import com.markvoronin.immichswipe.core.SessionManager
import com.markvoronin.immichswipe.core.SortOrder
import com.markvoronin.immichswipe.core.util.rethrowIfCancelled
import com.markvoronin.immichswipe.core.util.runCatchingCancellable
import com.markvoronin.immichswipe.data.api.AssetEditAction
import com.markvoronin.immichswipe.data.api.AssetEditActionItem
import com.markvoronin.immichswipe.data.api.DeleteAssetsRequest
import com.markvoronin.immichswipe.data.api.DuplicateCluster
import com.markvoronin.immichswipe.data.api.EditAssetRequest
import com.markvoronin.immichswipe.data.api.ImmichApi
import com.markvoronin.immichswipe.data.api.SearchAssetsRequest
import com.markvoronin.immichswipe.data.api.UpdateAssetRequest
import com.markvoronin.immichswipe.data.api.UpdateAssetsRequest
import com.markvoronin.immichswipe.data.local.dao.AlbumAssetDao
import com.markvoronin.immichswipe.data.local.entity.AlbumAssetEntity
import com.markvoronin.immichswipe.data.local.entity.AlbumSyncStateEntity
import com.markvoronin.immichswipe.domain.model.Album
import com.markvoronin.immichswipe.domain.model.Asset
import com.markvoronin.immichswipe.domain.model.ExifInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.atomic.AtomicInteger

data class AssetBatch(
    val assets: List<Asset>,
    val total: Int,
    val isLocalCache: Boolean = false,
    val isSyncing: Boolean = false,
    // Sync progress only: carries no assets, and the deck keeps what it already shows.
    val isProgressOnly: Boolean = false,
    val loadedCount: Int = assets.size,
    // Assets left out because another user owns them; set on the batch that ends a load.
    val foreignAssetIds: Set<String> = emptySet()
)

// Provided by RepositoryModule (the constructor has optional parameters Dagger cannot satisfy).
class AssetRepository(
    private val sessionManager: SessionManager,
    private val customApi: ImmichApi? = null,
    private val albumAssetDao: AlbumAssetDao? = null,
    private val otherOwners: OtherOwners = OtherOwners.None
) {
    private val api: ImmichApi
        get() = customApi ?: sessionManager.api ?: error("No active API session")

    /** The API that may change the photos of [ownerId], where null stands for the active account. */
    private suspend fun apiFor(ownerId: String?): ImmichApi {
        if (ownerId == null) return api
        val userId = sessionManager.getUserId() ?: error("No active API session")
        return otherOwners.api(userId, ownerId) ?: error("The account that owns these photos can't be used")
    }

    /** Whether [userId] can change this photo of [ownerId], as that account is saved in the app too. */
    suspend fun canSortPhotosOf(ownerId: String, userId: String): Boolean = ownerId in otherOwners.names(userId).first()

    /**
     * The owners of those [assetIds] that belong to another account [userId] can sort photos of. The rest, which are the
     * user's own as far as known, are left out.
     */
    suspend fun otherOwnersOf(assetIds: Collection<String>, userId: String): Map<String, String> {
        if (assetIds.isEmpty()) return emptyMap()
        val others = otherOwners.names(userId).first().keys
        if (others.isEmpty()) return emptyMap()
        val owners = assetIds.chunked(500)
            .flatMap { albumAssetDao?.getAssetsByIds(userId, it).orEmpty() }
            .associate { it.assetId to (it.ownerId ?: userId) }
        // A photo that isn't cached (any more), so only the server knows. Without an answer it counts as the user's own:
        // the server refuses to change it if it isn't.
        val requests = Semaphore(MAX_OWNER_REQUESTS)
        val asked = coroutineScope {
            assetIds.filter { it !in owners }.map { id ->
                async { id to requests.withPermit { runCatchingCancellable { api.getAssetDetail(id).ownerId }.getOrNull() } }
            }.awaitAll()
        }
        return (owners.toList() + asked).mapNotNull { (id, owner) -> owner?.takeIf { it in others }?.let { id to it } }.toMap()
    }

    private val changes = AtomicInteger()

    /** Goes up with every change that can move the counts on the home screen, so it knows when to reload. */
    val changeCount: Int get() = changes.get()

    // One set per running album sync, collecting the ids removed locally (deleted or locked) while it runs.
    // Its cache snapshot and in-flight pages predate the removal, so it filters them out of later batches.
    private val activeSyncRemovals = CopyOnWriteArraySet<MutableSet<String>>()

    fun getAssetsByAlbum(
        albumId: String,
        includeArchived: Boolean = false,
        userId: String? = null,
        sortOrder: SortOrder = SortOrder.CHRONOLOGICAL_DESC,
        shuffleSeed: Long? = null
    ): Flow<AssetBatch> = channelFlow {
        if (userId == null || albumAssetDao == null) return@channelFlow
        if (sessionManager.getUserId() != userId) {
            AppLogger.w("AssetRepo", "Session mismatch at start: requested $userId but active is ${sessionManager.getUserId()}")
            return@channelFlow
        }

        val removedDuringSync: MutableSet<String> = ConcurrentHashMap.newKeySet()
        activeSyncRemovals += removedDuringSync
        coroutineContext.job.invokeOnCompletion { activeSyncRemovals -= removedDuringSync }
        fun List<Asset>.withoutRemoved() =
            if (removedDuringSync.isEmpty()) this else filter { it.id !in removedDuringSync }

        val isRealAlbum = albumId != Album.VIRTUAL_ALL_ID &&
                albumId != Album.VIRTUAL_ORPHANS_ID &&
                albumId != Album.VIRTUAL_DUPLICATES_ID
        // In an album, the photos of the user's other accounts can be sorted too. The collections are one's own library.
        val otherOwnerIds = if (isRealAlbum) otherOwners.names(userId).first().keys else emptySet()
        val otherOwnersKey = otherOwnerIds.sorted().joinToString(",")

        // Shared albums and partner libraries can hold other users' assets, which Immich won't let this user change.
        val foreignIds = HashSet<String>()
        fun List<Asset>.sortable() = filter { asset ->
            (asset.ownerId == userId || asset.ownerId in otherOwnerIds).also { if (!it) foreignIds += asset.id }
        }
        // Hidden assets are the motion clips of live photos, which the photo already plays.
        fun List<Asset>.withoutHidden() = filterNot { it.isHidden }
        fun skippedForeign(): Set<String> {
            if (foreignIds.isNotEmpty()) AppLogger.i("AssetRepo", "Skipped ${foreignIds.size} assets owned by other users in $albumId")
            return foreignIds.toSet()
        }

        val allCachedEntities = when (sortOrder) {
            SortOrder.CHRONOLOGICAL_DESC -> albumAssetDao.getAssetsChronologicalDesc(albumId, userId, limit = AlbumAssetDao.NO_LIMIT, offset = 0)
            SortOrder.CHRONOLOGICAL_ASC -> albumAssetDao.getAssetsChronologicalAsc(albumId, userId, limit = AlbumAssetDao.NO_LIMIT, offset = 0)
            SortOrder.SIZE_DESC -> albumAssetDao.getAssetsSizeDesc(albumId, userId, limit = AlbumAssetDao.NO_LIMIT, offset = 0)
            SortOrder.SIZE_ASC -> albumAssetDao.getAssetsSizeAsc(albumId, userId, limit = AlbumAssetDao.NO_LIMIT, offset = 0)
            SortOrder.TYPE_VIDEO_FIRST -> albumAssetDao.getAssetsTypeVideoFirstDesc(albumId, userId, limit = AlbumAssetDao.NO_LIMIT, offset = 0)
            SortOrder.TYPE_PHOTO_FIRST -> albumAssetDao.getAssetsTypePhotoFirstDesc(albumId, userId, limit = AlbumAssetDao.NO_LIMIT, offset = 0)
            SortOrder.TYPE_VIDEO_FIRST_ASC -> albumAssetDao.getAssetsTypeVideoFirstAsc(albumId, userId, limit = AlbumAssetDao.NO_LIMIT, offset = 0)
            SortOrder.TYPE_PHOTO_FIRST_ASC -> albumAssetDao.getAssetsTypePhotoFirstAsc(albumId, userId, limit = AlbumAssetDao.NO_LIMIT, offset = 0)
            SortOrder.SHUFFLED -> albumAssetDao.getAssetsShuffled(albumId, userId, shuffleSeed ?: 1L, limit = AlbumAssetDao.NO_LIMIT, offset = 0)
            SortOrder.TYPE_VIDEO_FIRST_SHUFFLED -> albumAssetDao.getAssetsTypeVideoFirstShuffled(albumId, userId, shuffleSeed ?: 1L, limit = AlbumAssetDao.NO_LIMIT, offset = 0)
            SortOrder.TYPE_PHOTO_FIRST_SHUFFLED -> albumAssetDao.getAssetsTypePhotoFirstShuffled(albumId, userId, shuffleSeed ?: 1L, limit = AlbumAssetDao.NO_LIMIT, offset = 0)
        }
        
        // Cached while their owner's account could be used, which it can't any more.
        val (cachedEntities, foreignEntities) = allCachedEntities.partition { row ->
            row.ownerId == null || row.ownerId == userId || row.ownerId in otherOwnerIds
        }
        if (foreignEntities.isNotEmpty()) deleteAlbumAssets(albumId, userId, foreignEntities.map { it.assetId })

        val mappedLocal = withContext(Dispatchers.Default) {
            cachedEntities.map { it.toAsset(userId) }
        }
        
        if (mappedLocal.isNotEmpty()) {
            send(AssetBatch(mappedLocal, mappedLocal.size, isLocalCache = true, isSyncing = true))
        }

        val needsExif = true
        val visibility = if (includeArchived) null else "timeline"
        
        if (albumId == Album.VIRTUAL_DUPLICATES_ID) {
            // Handle duplicates endpoint differently as it returns clusters
            try {
                val duplicates = api.getDuplicates()
                // Flatten the clusters into a single list with assets sorted with most duplicates on top
                val flatAssets = duplicates
                    .sortedWith(
                        compareByDescending<DuplicateCluster> { it.assets.size }
                            .thenByDescending { cluster -> cluster.assets.sumOf { it.exifInfo?.fileSizeInBytes ?: 0L } }
                    )
                    .flatMap { cluster ->
                        cluster.assets.sortedWith(
                            compareByDescending<Asset> { it.exifInfo?.fileSizeInBytes ?: 0L }
                                .thenByDescending { (it.exifInfo?.imageWidth ?: 0) * (it.exifInfo?.imageHeight ?: 0) }
                        )
                    }
                
                // For duplicates, we don't cache them in the DB yet, just return them directly
                send(AssetBatch(flatAssets, flatAssets.size, isLocalCache = false, isSyncing = false))
            } catch (e: Exception) {
                e.rethrowIfCancelled()
                AppLogger.e("AssetRepo", "Error fetching duplicates: ${e.message}")
                send(AssetBatch(emptyList(), 0, isLocalCache = false, isSyncing = false))
            }
            return@channelFlow
        }

        if (isRealAlbum) {
            try {
                val albumDetail = api.getAlbumDetail(albumId)
                // Rotations not yet sent to the server only live in the cached rows, so carry them over.
                val pendingRotations = cachedEntities.filter { it.rotation != 0 }.associate { it.assetId to it.rotation }
                val serverItems = albumDetail.assets.sortable().withoutHidden().withoutRemoved()
                    .map { asset -> pendingRotations[asset.id]?.let { asset.copy(rotation = it) } ?: asset }
                val finalItems = applySort(serverItems, sortOrder, shuffleSeed)

                withContext(Dispatchers.IO) {
                    albumAssetDao.clearAlbumRelations(albumId, userId)
                    if (serverItems.isNotEmpty()) {
                        serverItems.chunked(500).forEach { chunk ->
                            albumAssetDao.insertAlbumAssets(chunk.map { asset ->
                                asset.toCacheRow(albumId, userId)
                            })
                        }
                    }
                }

                send(AssetBatch(finalItems, finalItems.size, isLocalCache = false, isSyncing = false, foreignAssetIds = skippedForeign()))
                return@channelFlow
            } catch (e: Exception) {
                e.rethrowIfCancelled()
                AppLogger.w("AssetRepo", "GET api/albums/$albumId detail failed, falling back to search API: ${e.message}")
            }
        }

        val apiOrder = when (sortOrder) {
            SortOrder.CHRONOLOGICAL_ASC,
            SortOrder.TYPE_VIDEO_FIRST_ASC,
            SortOrder.TYPE_PHOTO_FIRST_ASC,
            SortOrder.SIZE_ASC -> "asc"
            else -> "desc"
        }

        val baseRequest = when (albumId) {
            Album.VIRTUAL_ALL_ID -> SearchAssetsRequest(visibility = visibility, withExif = needsExif, order = apiOrder)
            Album.VIRTUAL_ORPHANS_ID -> SearchAssetsRequest(isNotInAlbum = true, visibility = visibility, withExif = needsExif, order = apiOrder)
            else -> SearchAssetsRequest(albumIds = listOf(albumId), visibility = null, withExif = needsExif, order = apiOrder)
        }

        val statsRequest = when (albumId) {
            Album.VIRTUAL_ALL_ID -> SearchAssetsRequest(visibility = visibility)
            Album.VIRTUAL_ORPHANS_ID -> SearchAssetsRequest(isNotInAlbum = true, visibility = visibility)
            else -> SearchAssetsRequest(albumIds = listOf(albumId), visibility = null)
        }

        // 2. Fetch statistics to get the TRUE total (Search metadata total can be capped or inaccurate on some versions)
        val statsResp = try {
            api.getSearchStatistics(statsRequest)
        } catch (e: Exception) {
            e.rethrowIfCancelled()
            AppLogger.e("AssetRepo", "Error fetching stats: ${e.message}")
            null
        }
        
        val totalFromServer = statsResp?.total ?: 0

        // 3. Fetch first page to check if we need a full sync
        val firstPageResp = try {
            api.searchAssets(baseRequest.copy(page = 1, size = 500))
        } catch (e: Exception) {
            e.rethrowIfCancelled()
            AppLogger.e("AssetRepo", "Error fetching first page: ${e.message}")
            if (mappedLocal.isEmpty()) send(AssetBatch(emptyList(), totalFromServer, isLocalCache = false, isSyncing = false))
            else send(AssetBatch(mappedLocal.withoutRemoved(), mappedLocal.size, isLocalCache = true, isSyncing = false))
            return@channelFlow
        }

        val totalInDb = albumAssetDao.getAssetCountForAlbum(albumId, userId)
        val foreignOnPage1 = firstPageResp.assets.items.count { it.ownerId != userId && it.ownerId !in otherOwnerIds }
        val hiddenOnPage1 = firstPageResp.assets.items.count { (it.ownerId == userId || it.ownerId in otherOwnerIds) && it.isHidden }
        val page1ServerItems = firstPageResp.assets.items.sortable().withoutHidden().withoutRemoved()
        val page1ServerIds = page1ServerItems.map { it.id }.toSet()
        val cachedIds = cachedEntities.map { it.assetId }.toSet()

        // Use the higher of the two totals if they differ.
        // totalFromServer comes from the statistics endpoint which is more reliable for large libraries.
        val rawServerTotal = maxOf(totalFromServer, firstPageResp.assets.total)
        // The server also counts other users' assets and hidden clips, which are skipped. Only page 1 shows
        // how many there are, so this is an estimate until a full sync has counted them all.
        val page1Estimate = rawServerTotal - foreignOnPage1 - hiddenOnPage1

        // 3a. Single-page case: Server returned all assets in page 1
        if (firstPageResp.assets.nextPage == null) {
            val staleIds = cachedEntities.map { it.assetId }.filter { it !in page1ServerIds }
            val newFromPage1 = page1ServerItems.filter { it.id !in cachedIds }

            if (staleIds.isNotEmpty()) {
                withContext(Dispatchers.IO) {
                    staleIds.chunked(500).forEach { chunk ->
                        albumAssetDao.deleteAlbumAssets(albumId, userId, chunk)
                    }
                }
            }
            if (newFromPage1.isNotEmpty()) {
                withContext(Dispatchers.IO) {
                    newFromPage1.chunked(500).forEach { chunk ->
                        albumAssetDao.insertAlbumAssets(chunk.map { asset ->
                            asset.toCacheRow(albumId, userId)
                        })
                    }
                }
            }

            // Page 1 holds the whole album, so its kept assets are the exact total.
            val finalItems = applySort(page1ServerItems, sortOrder, shuffleSeed)
            send(AssetBatch(finalItems, finalItems.size, isLocalCache = false, isSyncing = false, foreignAssetIds = skippedForeign()))
            return@channelFlow
        }

        // 3b. Multi-page case: Check if local cache is complete and up to date
        val cachedTopPage1Ids = cachedEntities.take(page1ServerItems.size).map { it.assetId }.toSet()
        val staleFromPage1 = cachedTopPage1Ids.filter { it !in page1ServerIds }
        val newFromPage1 = page1ServerItems.filter { it.id !in cachedIds }
        val page1Matches = newFromPage1.isEmpty() && staleFromPage1.isEmpty()

        val syncState = withContext(Dispatchers.IO) { albumAssetDao.getSyncState(albumId, userId) }
        val isCacheComplete = totalInDb > 0 && page1Matches && if (syncState != null) {
            // Unchanged server count since the last full sync, and nothing dropped from the cache since.
            syncState.rawServerTotal == rawServerTotal && totalInDb == syncState.ownedCount &&
                syncState.otherOwners == otherOwnersKey
        } else {
            // Not fully synced since the update that added the sync state.
            totalInDb == page1Estimate
        }

        if (isCacheComplete) {
            val cached = mappedLocal.withoutRemoved()
            send(AssetBatch(cached, cached.size, isLocalCache = true, isSyncing = false))
            return@channelFlow
        }

        // While paging, the last full sync's kept count (moved by however much the server count changed)
        // is closer than the page 1 estimate, which misses the skipped assets on later pages.
        val effectiveTotal = syncState
            ?.takeIf { it.otherOwners == otherOwnersKey }
            ?.let { (it.ownedCount + rawServerTotal - it.rawServerTotal).coerceAtLeast(0) }
            ?: page1Estimate

        // 4. Background Sync (multi-page)
        val allFetchedAssets = mappedLocal.toMutableList()
        val fetchedIds = cachedEntities.map { it.assetId }.toMutableSet()
        val allServerFetchedIds = mutableSetOf<String>()
        val emitsProgressively = sortOrder == SortOrder.CHRONOLOGICAL_DESC || sortOrder == SortOrder.CHRONOLOGICAL_ASC

        var nextPage: String? = "1"
        while (nextPage != null) {
            if (sessionManager.getUserId() != userId) {
                AppLogger.w("AssetRepo", "Session switched from $userId to ${sessionManager.getUserId()}. Aborting sync.")
                return@channelFlow
            }
            try {
                val resp = if (nextPage == "1") firstPageResp else api.searchAssets(baseRequest.copy(page = nextPage.toIntOrNull() ?: 1, size = 500))
                val items = resp.assets.items.sortable().withoutHidden().withoutRemoved()
                
                if (items.isNotEmpty()) {
                    allServerFetchedIds.addAll(items.map { it.id })
                    val newItems = items.filter { !fetchedIds.contains(it.id) }
                    if (newItems.isNotEmpty()) {
                        fetchedIds.addAll(newItems.map { it.id })
                        allFetchedAssets.addAll(newItems)
                        
                        // Synchronous persistence to ensure Room DB has all items before final query
                        withContext(Dispatchers.IO) {
                            newItems.chunked(500).forEach { chunk ->
                                albumAssetDao.insertAlbumAssets(chunk.map { asset ->
                                    asset.toCacheRow(albumId, userId)
                                })
                            }
                        }
                    }
                    
                    // Progressive emission. The list was seeded from the cache snapshot, so drop what was removed since.
                    if (removedDuringSync.isNotEmpty()) allFetchedAssets.removeAll { it.id in removedDuringSync }
                    if (emitsProgressively) {
                        send(AssetBatch(allFetchedAssets.toList(), effectiveTotal, isLocalCache = false, isSyncing = resp.assets.nextPage != null))
                    } else {
                        // Pages arrive in date order, so partial lists would keep reshuffling the deck. Report progress only.
                        send(AssetBatch(emptyList(), effectiveTotal, isSyncing = true, isProgressOnly = true, loadedCount = allFetchedAssets.size))
                    }
                }
                nextPage = resp.assets.nextPage
                if (allFetchedAssets.size > 500000) break
            } catch (e: Exception) {
                e.rethrowIfCancelled()
                AppLogger.e("AssetRepo", "Error page sync: ${e.message}")
                break
            }
        }

        // Purge stale items that were in local DB but no longer returned by the server. Only after a
        // complete pass: after an error or cancellation the fetched set is partial, and purging would
        // delete cached rows of assets that simply were not re-fetched yet.
        val syncCompleted = nextPage == null
        if (syncCompleted && allServerFetchedIds.isNotEmpty()) {
            val allStaleIds = cachedEntities.map { it.assetId }.filter { it !in allServerFetchedIds }
            if (allStaleIds.isNotEmpty()) {
                withContext(Dispatchers.IO) {
                    allStaleIds.chunked(500).forEach { chunk ->
                        albumAssetDao.deleteAlbumAssets(albumId, userId, chunk)
                    }
                }
            }
        }

        // Final emission
        if (allFetchedAssets.size < effectiveTotal) {
            AppLogger.w("AssetRepo", "Sync finished but only fetched ${allFetchedAssets.size} / $effectiveTotal. Server might be hiding some items.")
        }
        
        // Re-read from DB to ensure sort order is applied to new items
        val finalEntities = when (sortOrder) {
            SortOrder.CHRONOLOGICAL_DESC -> albumAssetDao.getAssetsChronologicalDesc(albumId, userId, limit = AlbumAssetDao.NO_LIMIT, offset = 0)
            SortOrder.CHRONOLOGICAL_ASC -> albumAssetDao.getAssetsChronologicalAsc(albumId, userId, limit = AlbumAssetDao.NO_LIMIT, offset = 0)
            SortOrder.SIZE_DESC -> albumAssetDao.getAssetsSizeDesc(albumId, userId, limit = AlbumAssetDao.NO_LIMIT, offset = 0)
            SortOrder.SIZE_ASC -> albumAssetDao.getAssetsSizeAsc(albumId, userId, limit = AlbumAssetDao.NO_LIMIT, offset = 0)
            SortOrder.TYPE_VIDEO_FIRST -> albumAssetDao.getAssetsTypeVideoFirstDesc(albumId, userId, limit = AlbumAssetDao.NO_LIMIT, offset = 0)
            SortOrder.TYPE_PHOTO_FIRST -> albumAssetDao.getAssetsTypePhotoFirstDesc(albumId, userId, limit = AlbumAssetDao.NO_LIMIT, offset = 0)
            SortOrder.TYPE_VIDEO_FIRST_ASC -> albumAssetDao.getAssetsTypeVideoFirstAsc(albumId, userId, limit = AlbumAssetDao.NO_LIMIT, offset = 0)
            SortOrder.TYPE_PHOTO_FIRST_ASC -> albumAssetDao.getAssetsTypePhotoFirstAsc(albumId, userId, limit = AlbumAssetDao.NO_LIMIT, offset = 0)
            SortOrder.SHUFFLED -> albumAssetDao.getAssetsShuffled(albumId, userId, shuffleSeed ?: 1L, limit = AlbumAssetDao.NO_LIMIT, offset = 0)
            SortOrder.TYPE_VIDEO_FIRST_SHUFFLED -> albumAssetDao.getAssetsTypeVideoFirstShuffled(albumId, userId, shuffleSeed ?: 1L, limit = AlbumAssetDao.NO_LIMIT, offset = 0)
            SortOrder.TYPE_PHOTO_FIRST_SHUFFLED -> albumAssetDao.getAssetsTypePhotoFirstShuffled(albumId, userId, shuffleSeed ?: 1L, limit = AlbumAssetDao.NO_LIMIT, offset = 0)
        }
        
        val mappedFinal = withContext(Dispatchers.Default) {
            finalEntities.map { it.toAsset(userId) }
        }
        
        // After a complete pass the cache holds exactly the kept assets: report that count, and remember it
        // with the raw server count so the next open can trust the cache without paging again.
        // An empty pass skips the purge above, so the cache can still hold stale rows then.
        val finalTotal = if (syncCompleted && (allServerFetchedIds.isNotEmpty() || cachedEntities.isEmpty())) {
            withContext(Dispatchers.IO) {
                albumAssetDao.upsertSyncState(AlbumSyncStateEntity(albumId, userId, rawServerTotal, finalEntities.size, otherOwnersKey))
            }
            mappedFinal.size
        } else {
            effectiveTotal
        }
        send(AssetBatch(mappedFinal, finalTotal, isLocalCache = false, isSyncing = false, foreignAssetIds = skippedForeign()))
    }

    private fun Asset.toCacheRow(albumId: String, userId: String) = AlbumAssetEntity(
        albumId = albumId,
        assetId = id,
        userId = userId,
        type = type,
        fileCreatedAt = effectiveDate,
        originalFileName = originalFileName,
        fileSizeInBytes = exifInfo?.fileSizeInBytes,
        imageWidth = exifInfo?.imageWidth,
        imageHeight = exifInfo?.imageHeight,
        rotation = rotation,
        livePhotoVideoId = livePhotoVideoId,
        ownerId = ownerId
    )

    private fun AlbumAssetEntity.toAsset(userId: String) = Asset(
        id = assetId,
        ownerId = ownerId ?: userId,
        fileCreatedAt = fileCreatedAt ?: "",
        type = type ?: "IMAGE",
        originalFileName = originalFileName,
        fileExtension = originalFileName?.substringAfterLast('.', "")?.takeIf { it.isNotEmpty() },
        exifInfo = ExifInfo(
            fileSizeInBytes = fileSizeInBytes,
            imageWidth = imageWidth,
            imageHeight = imageHeight
        ),
        rotation = rotation,
        livePhotoVideoId = livePhotoVideoId
    )

    fun applySort(allAssets: List<Asset>, sortOrder: SortOrder, shuffleSeed: Long?): List<Asset> {
        val seed = shuffleSeed ?: 1L
        return when (sortOrder) {
            SortOrder.CHRONOLOGICAL_DESC -> allAssets.sortedByDescending { it.effectiveDate }
            SortOrder.CHRONOLOGICAL_ASC -> allAssets.sortedBy { it.effectiveDate }
            SortOrder.SIZE_DESC -> allAssets.sortedByDescending { it.exifInfo?.fileSizeInBytes ?: 0L }
            SortOrder.SIZE_ASC -> allAssets.sortedBy { it.exifInfo?.fileSizeInBytes ?: 0L }
            SortOrder.SHUFFLED -> allAssets.sortedBy { getShuffleHash(it.id, seed) }
            else -> applyTypeSort(allAssets, sortOrder, seed)
        }
    }

    private fun getShuffleHash(assetId: String, seed: Long): Long {
        var h = seed xor 0x5DEECE66DL
        for (i in assetId.indices) {
            h = (h * 31L) + assetId[i].code
        }
        h = h xor (h ushr 33)
        h *= 0xff51afd7ed558ccdUL.toLong()
        h = h xor (h ushr 33)
        h *= 0xc4ceb9fe1a85ec53UL.toLong()
        h = h xor (h ushr 33)
        return h
    }

    private fun applyTypeSort(allAssets: List<Asset>, sortOrder: SortOrder, seed: Long): List<Asset> {
        val isVideoFirst = sortOrder in listOf(
            SortOrder.TYPE_VIDEO_FIRST,
            SortOrder.TYPE_VIDEO_FIRST_ASC,
            SortOrder.TYPE_VIDEO_FIRST_SHUFFLED
        )
        val targetType = if (isVideoFirst) "VIDEO" else "IMAGE"
        val isAsc = sortOrder == SortOrder.TYPE_VIDEO_FIRST_ASC || sortOrder == SortOrder.TYPE_PHOTO_FIRST_ASC
        val isShuffled = sortOrder == SortOrder.TYPE_VIDEO_FIRST_SHUFFLED || sortOrder == SortOrder.TYPE_PHOTO_FIRST_SHUFFLED

        if (isShuffled) {
            val primary = allAssets.filter { it.type.equals(targetType, ignoreCase = true) }
                .sortedBy { getShuffleHash(it.id, seed) }
            val secondary = allAssets.filter { !it.type.equals(targetType, ignoreCase = true) }
                .sortedBy { getShuffleHash(it.id, seed) }
            return primary + secondary
        }

        return if (isAsc) {
            allAssets.sortedWith(
                compareBy<Asset> { if (it.type.equals(targetType, ignoreCase = true)) 0 else 1 }
                    .thenBy { it.effectiveDate }
            )
        } else {
            allAssets.sortedWith(
                compareBy<Asset> { if (it.type.equals(targetType, ignoreCase = true)) 0 else 1 }
                    .thenByDescending { it.effectiveDate }
            )
        }
    }

    /** Total number of the user's own assets, or the failure. A failure must not be mistaken for an empty library. */
    suspend fun getTotalAssetCount(includeArchived: Boolean = false): Result<Int> = runCatchingCancellable {
        try {
            api.getTimeBuckets(visibility = if (includeArchived) null else "timeline").sumOf { it.count }
        } catch (e: Exception) {
            e.rethrowIfCancelled()
            AppLogger.w("AssetRepo", "Could not count the user's own assets: ${e.message}")
            getSearchableAssetCount(includeArchived)
        }
    }.onFailure { AppLogger.w("AssetRepo", "Could not load the total asset count: ${it.message}") }

    /** Also counts the photos of partners who share their library into the user's timeline. */
    private suspend fun getSearchableAssetCount(includeArchived: Boolean): Int = coroutineScope {
        val timeline = async { api.getSearchStatistics(SearchAssetsRequest(visibility = "timeline")).total }
        val archive = async {
            if (includeArchived) api.getSearchStatistics(SearchAssetsRequest(visibility = "archive")).total else 0
        }
        timeline.await() + archive.await()
    }

    suspend fun getOrphansCount(includeArchived: Boolean = false): Result<Int> = runCatchingCancellable {
        if (includeArchived) {
            coroutineScope {
                val timeline = async { api.getSearchStatistics(SearchAssetsRequest(isNotInAlbum = true, visibility = "timeline")).total }
                val archive = async { api.getSearchStatistics(SearchAssetsRequest(isNotInAlbum = true, visibility = "archive")).total }
                timeline.await() + archive.await()
            }
        } else {
            api.getSearchStatistics(SearchAssetsRequest(isNotInAlbum = true, visibility = "timeline")).total
        }
    }.onFailure { AppLogger.w("AssetRepo", "Could not load the orphans count: ${it.message}") }

    suspend fun getAssetDetail(assetId: String): Asset {
        val detail = api.getAssetDetail(assetId)
        val userId = sessionManager.getUserId()
        if (userId == null || detail.ownerId == userId || !canSortPhotosOf(detail.ownerId, userId)) return detail
        // Only the owner is told whether the photo is a favorite.
        return runCatchingCancellable { apiFor(detail.ownerId).getAssetDetail(assetId) }
            .onFailure { AppLogger.w("AssetRepo", "Could not load $assetId as its owner: ${it.message}") }
            .getOrDefault(detail)
    }

    /** The cached name and size of these assets, enough to find their copies on the device. */
    suspend fun getCachedAssetFiles(assetIds: List<String>, userId: String): List<Asset> =
        assetIds.chunked(500)
            .flatMap { chunk -> albumAssetDao?.getAssetsByIds(userId, chunk).orEmpty() }
            .distinctBy { it.assetId }
            .map { row ->
                Asset(
                    id = row.assetId,
                    ownerId = row.ownerId ?: userId,
                    fileCreatedAt = row.fileCreatedAt.orEmpty(),
                    type = row.type.orEmpty(),
                    originalFileName = row.originalFileName,
                    exifInfo = ExifInfo(fileSizeInBytes = row.fileSizeInBytes)
                )
            }

    suspend fun deleteLocalAssets(assetIds: List<String>) {
        if (assetIds.isNotEmpty()) {
            activeSyncRemovals.forEach { it.addAll(assetIds) }
            assetIds.chunked(500).forEach { chunk ->
                albumAssetDao?.deleteAssets(chunk)
            }
        }
    }

    suspend fun deleteAlbumAssets(albumId: String, userId: String, assetIds: List<String>) {
        if (assetIds.isNotEmpty()) {
            assetIds.chunked(500).forEach { chunk ->
                albumAssetDao?.deleteAlbumAssets(albumId, userId, chunk)
            }
        }
    }

    /** Moves photos to the trash. They must all belong to [ownerId], where null stands for the active account. */
    suspend fun deleteAssets(assetIds: List<String>, ownerId: String? = null) {
        if (assetIds.isNotEmpty()) {
            AppLogger.i("AssetRepo", "Deleting ${assetIds.size} assets from Immich server...")
            try {
                apiFor(ownerId).deleteAssets(DeleteAssetsRequest(ids = assetIds, force = false))
                AppLogger.i("AssetRepo", "Successfully deleted ${assetIds.size} assets from Immich server")
                // The server delete is what matters. A failing local cache cleanup must not make the delete
                // look failed, since the next album sync purges stale cache rows anyway.
                try {
                    deleteLocalAssets(assetIds)
                } catch (e: Exception) {
                    e.rethrowIfCancelled()
                    AppLogger.w("AssetRepo", "Deleted on server but local cache cleanup failed: ${e.message}")
                }
            } catch (e: Exception) {
                e.rethrowIfCancelled()
                AppLogger.e("AssetRepo", "Failed to delete ${assetIds.size} assets from Immich server: ${e.message}", e)
                throw e
            } finally {
                // Also after an error: the server may have deleted them and only the answer got lost.
                changes.incrementAndGet()
            }
        }
    }

    /** Changes photos. They must all belong to [ownerId], where null stands for the active account. */
    suspend fun updateAssets(
        assetIds: List<String>,
        isFavorite: Boolean? = null,
        visibility: String? = null,
        rating: Int? = null,
        ownerId: String? = null
    ) {
        if (assetIds.isNotEmpty()) {
            AppLogger.i("AssetRepo", "Updating ${assetIds.size} assets on Immich server (isFavorite=$isFavorite, visibility=$visibility, rating=$rating)...")
            try {
                val api = apiFor(ownerId)
                assetIds.chunked(500).forEach { chunk ->
                    api.updateAssets(
                        UpdateAssetsRequest(
                            ids = chunk,
                            isFavorite = isFavorite,
                            visibility = visibility,
                            rating = rating
                        )
                    )
                }
                AppLogger.i("AssetRepo", "Successfully updated ${assetIds.size} assets on Immich server")
            } catch (e: Exception) {
                e.rethrowIfCancelled()
                AppLogger.e("AssetRepo", "Failed to update ${assetIds.size} assets on Immich server: ${e.message}", e)
                throw e
            } finally {
                if (visibility != null) changes.incrementAndGet()
            }
        }
    }


    /** Sets the asset's description on the server; an empty string clears it. */
    suspend fun updateAssetDescription(assetId: String, description: String, ownerId: String? = null) {
        try {
            apiFor(ownerId).updateAsset(assetId, UpdateAssetRequest(description = description))
        } catch (e: Exception) {
            e.rethrowIfCancelled()
            AppLogger.e("AssetRepo", "Failed to update description of asset $assetId: ${e.message}", e)
            throw e
        }
    }

    /** Stores the rotation not yet sent to the server, shown on top of the server's (edited) image. */
    suspend fun updateAssetRotation(assetId: String, userId: String, rotation: Int) {
        albumAssetDao?.updateRotation(assetId, userId, rotation)
    }

    enum class RotationSync {
        /** The server's image now includes the rotation. */
        SYNCED,
        /** The server has no edits API (older than 2.5.0): the rotation can only be kept locally. */
        UNSUPPORTED
    }

    /**
     * Adds [rotation] (clockwise, relative to the image the server shows now) to the asset's edits.
     * The current edits are read first, so a crop or mirror made in Immich is kept. When the
     * rotations add up to none and nothing else is left, the edit is removed.
     */
    suspend fun syncAssetRotationToServer(assetId: String, rotation: Int, ownerId: String? = null): RotationSync {
        val delta = normalizeRotation(rotation)
        if (delta == 0) return RotationSync.SYNCED

        try {
            val api = apiFor(ownerId)
            val current = try {
                api.getAssetEdits(assetId).edits.orEmpty()
            } catch (e: HttpException) {
                if (e.code() == 404) {
                    AppLogger.w("AssetRepo", "Server has no edits API, rotation of $assetId stays local")
                    return RotationSync.UNSUPPORTED
                }
                throw e
            }
            val edits = withRotationAdded(current, delta)
            if (edits.isEmpty()) api.removeAssetEdits(assetId) else api.editAsset(assetId, EditAssetRequest(edits))
            AppLogger.i("AssetRepo", "Synced rotation of asset $assetId")
            return RotationSync.SYNCED
        } catch (e: Exception) {
            e.rethrowIfCancelled()
            val errBody = (e as? HttpException)?.response()?.errorBody()?.string()
            AppLogger.e("AssetRepo", "Failed to sync rotation for asset $assetId: ${e.message} body=$errBody", e)
            throw e
        }
    }

    internal companion object {
        private const val MAX_OWNER_REQUESTS = 15

        fun normalizeRotation(degrees: Int): Int = ((degrees % 360) + 360) % 360

        /**
         * The edits after rotating the current result by [delta] degrees. Edits apply in order, so the
         * rotation goes last: merged into a trailing rotate, or appended after a crop or mirror.
         */
        fun withRotationAdded(edits: List<AssetEditActionItem>, delta: Int): List<AssetEditActionItem> {
            val turn = normalizeRotation(delta)
            if (turn == 0) return edits
            val last = edits.lastOrNull()
            if (last?.action != AssetEditAction.rotate) {
                return edits + AssetEditActionItem(AssetEditAction.rotate, mapOf("angle" to turn))
            }
            val previous = (last.parameters["angle"] as? Number)?.toInt() ?: 0
            val angle = normalizeRotation(previous + turn)
            val rest = edits.dropLast(1)
            return if (angle == 0) rest else rest + last.copy(parameters = mapOf("angle" to angle))
        }
    }

    suspend fun getDuplicatesCount(): Result<Int> = runCatchingCancellable {
        api.getDuplicates().sumOf { it.assets.size }
    }.onFailure { AppLogger.w("AssetRepo", "Could not load the duplicates count: ${it.message}") }

}
