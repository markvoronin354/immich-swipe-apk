package com.markvoronin.immichswipe.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.markvoronin.immichswipe.data.local.entity.PendingFavoriteEntity
import com.markvoronin.immichswipe.data.local.entity.SwipeDecisionEntity
import com.markvoronin.immichswipe.data.local.entity.SyncHistoryEntity
import kotlinx.coroutines.flow.Flow


@Dao
interface SwipeDecisionDao {


    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDecision(decision: SwipeDecisionEntity)


    @Query("""
        SELECT * FROM swipe_decisions
        WHERE userId = :userId AND albumId = :albumId AND decision != 'SKIP'
        UNION
        SELECT sd.* FROM swipe_decisions sd
        JOIN album_assets aa ON sd.assetId = aa.assetId AND aa.userId = :userId
        WHERE sd.userId = :userId AND aa.albumId = :albumId AND sd.decision != 'SKIP'
    """)
    fun getDecisionsForAlbum(albumId: String, userId: String): Flow<List<SwipeDecisionEntity>>


    @Query("SELECT * FROM swipe_decisions WHERE assetId = :assetId AND userId = :userId")
    suspend fun getDecisionForAsset(assetId: String, userId: String): SwipeDecisionEntity?
    

    @Query("DELETE FROM swipe_decisions WHERE assetId = :assetId AND userId = :userId")
    suspend fun deleteDecision(assetId: String, userId: String)


    @Query("DELETE FROM swipe_decisions WHERE assetId IN (:assetIds) AND userId = :userId")
    suspend fun deleteDecisions(assetIds: List<String>, userId: String)


    @Query("DELETE FROM swipe_decisions WHERE assetId IN (:assetIds) AND userId = :userId")
    suspend fun deleteDecisionsForAllAlbums(assetIds: List<String>, userId: String)


    @Query("""
        DELETE FROM swipe_decisions 
        WHERE userId = :userId 
        AND assetId IN (
            SELECT assetId FROM swipe_decisions WHERE userId = :userId AND albumId = :albumId
            UNION
            SELECT assetId FROM album_assets WHERE userId = :userId AND albumId = :albumId
        )
    """)
    suspend fun deleteDecisionsForAlbum(albumId: String, userId: String)
    

    @Query("SELECT COUNT(*) FROM swipe_decisions WHERE albumId = :albumId AND userId = :userId")
    suspend fun getDecisionCountForAlbum(albumId: String, userId: String): Int


    /**
     * Marks these assets as synced where the saved decision still is [decision]: one that was changed while the sync ran
     * hasn't been sent. A value this version doesn't know is synced as KEEP.
     */
    @Query("""
        UPDATE swipe_decisions SET isSynced = 1
        WHERE assetId IN (:assetIds) AND userId = :userId
        AND (decision = :decision OR (:decision = 'KEEP' AND decision NOT IN ('DELETE', 'ARCHIVE', 'LOCK')))
    """)
    suspend fun markAsSynced(assetIds: List<String>, userId: String, decision: String)


    @Query("UPDATE swipe_decisions SET userId = :userId WHERE userId = 'legacy_user'")
    suspend fun migrateLegacyData(userId: String)


    @Insert
    suspend fun insertSyncHistory(history: SyncHistoryEntity)


    @Query("SELECT * FROM sync_history WHERE userId = :userId ORDER BY timestamp DESC")
    fun getSyncHistory(userId: String): Flow<List<SyncHistoryEntity>>

    /** How many of the user's own photos are sorted. Other people's, from shared albums, aren't in their library. */
    @Query("""
        SELECT COUNT(DISTINCT assetId) FROM swipe_decisions
        WHERE userId = :userId AND assetId NOT IN (
            SELECT assetId FROM album_assets
            WHERE userId = :userId AND ownerId IS NOT NULL AND ownerId != :userId
        )
    """)
    fun getGlobalUniqueTreatedCount(userId: String): Flow<Int>

    /** Forgets the decisions on other people's photos, except those of [keptOwners]. */
    @Query("""
        DELETE FROM swipe_decisions
        WHERE userId = :userId AND assetId IN (
            SELECT assetId FROM album_assets
            WHERE userId = :userId AND ownerId IS NOT NULL AND ownerId != :userId AND ownerId NOT IN (:keptOwners)
        )
    """)
    suspend fun deleteDecisionsOnOthersPhotos(userId: String, keptOwners: List<String>)

    @Query("""
        DELETE FROM pending_favorites
        WHERE userId = :userId AND assetId IN (
            SELECT assetId FROM album_assets
            WHERE userId = :userId AND ownerId IS NOT NULL AND ownerId != :userId AND ownerId NOT IN (:keptOwners)
        )
    """)
    suspend fun deletePendingFavoritesOnOthersPhotos(userId: String, keptOwners: List<String>)

    /** Everything "Sync all" would send: a photo that was both sorted and favorited counts as two changes. */
    @Query("""
        SELECT (SELECT COUNT(DISTINCT assetId) FROM swipe_decisions WHERE userId = :userId AND isSynced = 0)
             + (SELECT COUNT(*) FROM pending_favorites WHERE userId = :userId)
    """)
    fun getGlobalUnsyncedCount(userId: String): Flow<Int>

    @Query("""
        SELECT 
            COUNT(CASE WHEN decision = 'KEEP' THEN 1 END) as keptCount,
            COUNT(CASE WHEN decision = 'ARCHIVE' THEN 1 END) as archivedCount
        FROM swipe_decisions 
        WHERE userId = :userId
    """)
    fun getDecisionCounts(userId: String): Flow<DecisionCounts>

    @Query("SELECT assetId FROM swipe_decisions WHERE userId = :userId AND isSynced = 0")
    suspend fun getUnsyncedAssetIds(userId: String): List<String>

    @Query("SELECT * FROM swipe_decisions WHERE userId = :userId")
    fun getAllDecisionsForUser(userId: String): Flow<List<SwipeDecisionEntity>>


    @Query("""
        WITH all_album_decisions AS (
            SELECT aa.albumId AS albumId, sd.assetId AS assetId, sd.isSynced AS isSynced
            FROM album_assets aa
            JOIN swipe_decisions sd ON aa.assetId = sd.assetId AND aa.userId = sd.userId
            WHERE sd.userId = :userId AND sd.decision != 'SKIP'
            UNION
            SELECT sd.albumId AS albumId, sd.assetId AS assetId, sd.isSynced AS isSynced
            FROM swipe_decisions sd
            WHERE sd.userId = :userId AND sd.decision != 'SKIP'
        )
        SELECT albumId,
               COUNT(DISTINCT assetId) AS totalCount,
               SUM(CASE WHEN isSynced = 0 THEN 1 ELSE 0 END) AS unsyncedCount
        FROM all_album_decisions
        GROUP BY albumId
    """)
    fun getAllAlbumDecisionCounts(userId: String): Flow<List<AlbumDecisionCount>>


    @Query("DELETE FROM swipe_decisions")
    suspend fun deleteAllDecisions()

    @Query("DELETE FROM swipe_decisions WHERE userId = :userId")
    suspend fun deleteAllDecisionsForUser(userId: String)

    @Query("DELETE FROM swipe_decisions WHERE userId = :userId AND UPPER(decision) = 'SKIP'")
    suspend fun deleteSkipDecisionsForUser(userId: String)

    @Query("DELETE FROM swipe_decisions WHERE userId = :userId AND assetId IN (:assetIds)")
    suspend fun deleteDecisionsForAssets(userId: String, assetIds: List<String>)

    @Query("DELETE FROM sync_history")
    suspend fun deleteAllSyncHistory()

    @Query("DELETE FROM sync_history WHERE userId = :userId")
    suspend fun deleteAllSyncHistoryForUser(userId: String)

    @Query("SELECT * FROM swipe_decisions")
    suspend fun getAllDecisionsRaw(): List<SwipeDecisionEntity>

    @Query("SELECT * FROM swipe_decisions WHERE userId = :userId")
    suspend fun getAllDecisionsForUserRaw(userId: String): List<SwipeDecisionEntity>

    @Query("SELECT * FROM sync_history")
    suspend fun getAllSyncHistoryRaw(): List<SyncHistoryEntity>

    @Query("SELECT * FROM sync_history WHERE userId = :userId")
    suspend fun getAllSyncHistoryForUserRaw(userId: String): List<SyncHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDecisions(decisions: List<SwipeDecisionEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSyncHistoryList(history: List<SyncHistoryEntity>)

    @Query("SELECT * FROM pending_favorites WHERE userId = :userId")
    fun getPendingFavorites(userId: String): Flow<List<PendingFavoriteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPendingFavorite(favorite: PendingFavoriteEntity)

    @Query("DELETE FROM pending_favorites WHERE assetId IN (:assetIds) AND userId = :userId")
    suspend fun deletePendingFavorites(assetIds: List<String>, userId: String)

    /** Only where the saved value still is the [isFavorite] that was sent: one changed during the sync stays pending. */
    @Query("DELETE FROM pending_favorites WHERE assetId IN (:assetIds) AND userId = :userId AND isFavorite = :isFavorite")
    suspend fun deleteSyncedFavorites(assetIds: List<String>, userId: String, isFavorite: Boolean)

    @Query("DELETE FROM pending_favorites")
    suspend fun deleteAllPendingFavorites()

    @Query("DELETE FROM pending_favorites WHERE userId = :userId")
    suspend fun deleteAllPendingFavoritesForUser(userId: String)
}


data class AlbumDecisionCount(
    val albumId: String,
    val totalCount: Int,
    val unsyncedCount: Int
)


data class DecisionCounts(
    val keptCount: Int,
    val archivedCount: Int
)
