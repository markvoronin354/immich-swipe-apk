package com.markvoronin.immichswipe.data.repository

import com.markvoronin.immichswipe.data.local.dao.AlbumDecisionCount
import com.markvoronin.immichswipe.data.local.dao.DecisionCounts
import com.markvoronin.immichswipe.data.local.dao.SwipeDecisionDao
import com.markvoronin.immichswipe.data.local.entity.PendingFavoriteEntity
import com.markvoronin.immichswipe.data.local.entity.SwipeDecisionEntity
import com.markvoronin.immichswipe.data.local.entity.SyncHistoryEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton


@Singleton
class SwipeDecisionRepository @Inject constructor(
    private val swipeDecisionDao: SwipeDecisionDao
) {

    fun getAllAlbumDecisionCounts(userId: String): Flow<List<AlbumDecisionCount>> {
        return swipeDecisionDao.getAllAlbumDecisionCounts(userId)
    }

    fun getGlobalUniqueTreatedCount(userId: String): Flow<Int> {
        return swipeDecisionDao.getGlobalUniqueTreatedCount(userId)
    }

    fun getGlobalUnsyncedCount(userId: String): Flow<Int> {
        return swipeDecisionDao.getGlobalUnsyncedCount(userId)
    }

    fun getDecisionCounts(userId: String): Flow<DecisionCounts> {
        return swipeDecisionDao.getDecisionCounts(userId)
    }

    suspend fun getUnsyncedAssetIds(userId: String): List<String> {
        return swipeDecisionDao.getUnsyncedAssetIds(userId)
    }

    fun getAllDecisionsForUser(userId: String): Flow<List<SwipeDecisionEntity>> {
        return swipeDecisionDao.getAllDecisionsForUser(userId)
    }


    suspend fun saveDecision(assetId: String, albumId: String, userId: String, decision: String, fileSize: Long? = null, isSynced: Boolean = false) {
        val entity = SwipeDecisionEntity(
            assetId = assetId,
            albumId = albumId,
            userId = userId,
            decision = decision,
            fileSize = fileSize,
            createdAt = System.currentTimeMillis(),
            isSynced = isSynced
        )
        swipeDecisionDao.insertDecision(entity)
    }


    suspend fun saveDecisions(decisions: List<SwipeDecisionEntity>) {
        if (decisions.isNotEmpty()) {
            decisions.chunked(500).forEach { chunk ->
                swipeDecisionDao.insertDecisions(chunk)
            }
        }
    }


    /** Marks the assets whose decision still is the [decision] that was synced. */
    suspend fun markAsSynced(assetIds: List<String>, userId: String, decision: String) {
        if (assetIds.isNotEmpty()) {
            assetIds.chunked(500).forEach { chunk ->
                swipeDecisionDao.markAsSynced(chunk, userId, decision)
            }
        }
    }


    fun getDecisionsForAlbum(albumId: String, userId: String): Flow<List<SwipeDecisionEntity>> {
        return swipeDecisionDao.getDecisionsForAlbum(albumId, userId)
    }


    suspend fun removeDecision(assetId: String, userId: String) {
        swipeDecisionDao.deleteDecision(assetId, userId)
    }


    suspend fun removeDecisions(assetIds: List<String>, userId: String) {
        if (assetIds.isNotEmpty()) {
            assetIds.chunked(500).forEach { chunk ->
                swipeDecisionDao.deleteDecisions(chunk, userId)
            }
        }
    }


    /** Forgets the pending changes and decisions on other people's photos, except those of [keptOwners]. */
    suspend fun forgetOthersPhotos(userId: String, keptOwners: Collection<String>) {
        swipeDecisionDao.deleteDecisionsOnOthersPhotos(userId, keptOwners.toList())
        swipeDecisionDao.deletePendingFavoritesOnOthersPhotos(userId, keptOwners.toList())
    }


    suspend fun deleteDecisionsForAlbum(albumId: String, userId: String) {
        swipeDecisionDao.deleteDecisionsForAlbum(albumId, userId)
    }


    suspend fun saveSyncHistory(
        userId: String,
        deletedCount: Int,
        bytesSaved: Long,
        keptCount: Int,
        archivedCount: Int,
        lockedCount: Int
    ) {
        val history = SyncHistoryEntity(
            userId = userId,
            deletedCount = deletedCount,
            bytesSaved = bytesSaved,
            keptCount = keptCount,
            archivedCount = archivedCount,
            lockedCount = lockedCount
        )
        swipeDecisionDao.insertSyncHistory(history)
    }


    fun getSyncHistory(userId: String) = swipeDecisionDao.getSyncHistory(userId)


    suspend fun clearAllData() {
        swipeDecisionDao.deleteAllDecisions()
        swipeDecisionDao.deleteAllSyncHistory()
        swipeDecisionDao.deleteAllPendingFavorites()
    }

    suspend fun clearUserData(userId: String) {
        swipeDecisionDao.deleteAllDecisionsForUser(userId)
        swipeDecisionDao.deleteAllSyncHistoryForUser(userId)
        swipeDecisionDao.deleteAllPendingFavoritesForUser(userId)
    }

    /** The favorites switched on (true) or off (false) that still have to be sent, by asset. */
    fun getPendingFavorites(userId: String): Flow<Map<String, Boolean>> =
        swipeDecisionDao.getPendingFavorites(userId).map { rows -> rows.associate { it.assetId to it.isFavorite } }

    suspend fun savePendingFavorite(assetId: String, userId: String, isFavorite: Boolean) {
        swipeDecisionDao.insertPendingFavorite(PendingFavoriteEntity(assetId, userId, isFavorite))
    }

    suspend fun removePendingFavorites(assetIds: Collection<String>, userId: String) {
        assetIds.chunked(500).forEach { swipeDecisionDao.deletePendingFavorites(it, userId) }
    }

    /** Forgets the favorites the server now has, unless they were changed again after [isFavorite] was sent. */
    suspend fun markFavoritesAsSynced(assetIds: Collection<String>, userId: String, isFavorite: Boolean) {
        assetIds.chunked(500).forEach { swipeDecisionDao.deleteSyncedFavorites(it, userId, isFavorite) }
    }

    suspend fun getAllDecisionsRaw() = swipeDecisionDao.getAllDecisionsRaw()
    suspend fun getAllDecisionsForUserRaw(userId: String) = swipeDecisionDao.getAllDecisionsForUserRaw(userId)
    suspend fun getAllSyncHistoryRaw() = swipeDecisionDao.getAllSyncHistoryRaw()
    suspend fun getAllSyncHistoryForUserRaw(userId: String) = swipeDecisionDao.getAllSyncHistoryForUserRaw(userId)

    /**
     * Imports exported decisions and history. Every deletion is scoped to the user that owns the
     * imported rows, so importing never touches the data of another account.
     */
    suspend fun importData(
        decisions: List<SwipeDecisionEntity>,
        history: List<SyncHistoryEntity>
    ) {
        val (skipDecisions, validDecisions) = decisions.partition { it.decision.equals("SKIP", ignoreCase = true) }

        // SKIP is no longer stored locally: drop any existing local state for those assets.
        skipDecisions.groupBy { it.userId }.forEach { (userId, rows) ->
            rows.map { it.assetId }.distinct().chunked(500).forEach { chunk ->
                swipeDecisionDao.deleteDecisionsForAssets(userId, chunk)
            }
        }
        decisions.map { it.userId }.distinct().forEach { userId ->
            swipeDecisionDao.deleteSkipDecisionsForUser(userId)
        }

        validDecisions.chunked(500).forEach { chunk ->
            swipeDecisionDao.insertDecisions(chunk)
        }

        // History ids are auto-generated: reset them so imported rows never overwrite existing
        // rows (possibly of another account), and skip rows that were already imported.
        if (history.isNotEmpty()) {
            val existing = swipeDecisionDao.getAllSyncHistoryRaw()
                .mapTo(HashSet()) { it.userId to it.timestamp }
            val fresh = history
                .filter { (it.userId to it.timestamp) !in existing }
                .map { it.copy(id = 0) }
            fresh.chunked(500).forEach { chunk ->
                swipeDecisionDao.insertSyncHistoryList(chunk)
            }
        }
    }
}
