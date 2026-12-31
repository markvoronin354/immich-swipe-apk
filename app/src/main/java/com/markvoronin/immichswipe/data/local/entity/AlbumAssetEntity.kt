package com.markvoronin.immichswipe.data.local.entity

import androidx.room.Entity
import androidx.room.Index


@Entity(
    tableName = "album_assets",
    primaryKeys = ["albumId", "assetId", "userId"],
    indices = [
        Index(value = ["assetId"]),
        Index(value = ["userId"]),
        Index(value = ["albumId", "userId", "fileCreatedAt"]),
        Index(value = ["albumId", "userId", "fileSizeInBytes"]),
        Index(value = ["albumId", "userId", "type", "fileCreatedAt"])
    ]
)
data class AlbumAssetEntity(
    val albumId: String,
    val assetId: String,
    val userId: String,
    val type: String? = null,
    val fileCreatedAt: String? = null,
    val originalFileName: String? = null,
    val fileSizeInBytes: Long? = null,
    val imageWidth: Int? = null,
    val imageHeight: Int? = null,
    val rotation: Int = 0,
    val livePhotoVideoId: String? = null,
    // Whose photo it is. Null on rows from before this was stored, which are all the user's own.
    val ownerId: String? = null
)
