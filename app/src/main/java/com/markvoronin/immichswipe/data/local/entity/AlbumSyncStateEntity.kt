package com.markvoronin.immichswipe.data.local.entity

import androidx.room.Entity

/**
 * What the last complete paged sync of an album saw. [rawServerTotal] is the server's count, which
 * includes other users' assets and hidden live-photo clips; [ownedCount] is how many assets were
 * actually kept. Comparing the next raw count with [rawServerTotal] tells whether the cache is still
 * complete without walking every page.
 */
@Entity(
    tableName = "album_sync_state",
    primaryKeys = ["albumId", "userId"]
)
data class AlbumSyncStateEntity(
    val albumId: String,
    val userId: String,
    val rawServerTotal: Int,
    val ownedCount: Int,
    // The other accounts whose photos were kept too, sorted and joined by commas. With others, the cache is incomplete.
    val otherOwners: String = ""
)
