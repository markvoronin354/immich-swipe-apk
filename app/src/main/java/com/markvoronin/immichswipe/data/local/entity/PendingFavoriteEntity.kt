package com.markvoronin.immichswipe.data.local.entity

import androidx.room.Entity

/** A favorite switched on or off in the app that the server doesn't know about yet. */
@Entity(tableName = "pending_favorites", primaryKeys = ["assetId", "userId"])
data class PendingFavoriteEntity(
    val assetId: String,
    val userId: String,
    val isFavorite: Boolean
)
