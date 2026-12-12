package com.markvoronin.immichswipe.data.repository

import android.app.PendingIntent
import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import com.markvoronin.immichswipe.core.AppLogger
import com.markvoronin.immichswipe.core.util.rethrowIfCancelled
import com.markvoronin.immichswipe.domain.model.Asset
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocalMediaRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    /**
     * Queries MediaStore for the local copies of the given Immich assets.
     *
     * A local file only matches when both its name and its exact size equal those of the same asset. Names
     * alone repeat across cameras (IMG_0001.jpg), and these files get deleted, so assets whose size is
     * unknown are never matched.
     */
    suspend fun findLocalMediaUris(assets: List<Asset>): List<Uri> = withContext(Dispatchers.IO) {
        if (assets.isEmpty()) return@withContext emptyList()

        val matchedUris = mutableListOf<Uri>()

        // Map filenames to expected assets
        val filenameToAssets = assets.filter { hasKnownSize(it) }.mapNotNull { asset ->
            asset.originalFileName?.let { name ->
                val cleanName = name.substringAfterLast('/').substringAfterLast('\\')
                cleanName to asset
            }
        }.groupBy({ it.first }, { it.second })

        if (filenameToAssets.isEmpty()) return@withContext emptyList()

        val contentResolver = context.contentResolver

        // Helper to query MediaStore table (Images or Video)
        fun queryTable(contentUri: Uri) {
            val projection = arrayOf(
                MediaStore.MediaColumns._ID,
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.SIZE
            )

            // Process filenames in chunks to keep SQL selection string bounded
            filenameToAssets.keys.chunked(100).forEach { filenameChunk ->
                val selection = "${MediaStore.MediaColumns.DISPLAY_NAME} IN (${filenameChunk.joinToString(",") { "?" }})"
                val selectionArgs = filenameChunk.toTypedArray()

                try {
                    contentResolver.query(
                        contentUri,
                        projection,
                        selection,
                        selectionArgs,
                        null
                    )?.use { cursor ->
                        val idColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                        val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                        val sizeColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)

                        while (cursor.moveToNext()) {
                            val id = cursor.getLong(idColumn)
                            val name = cursor.getString(nameColumn)
                            val size = cursor.getLong(sizeColumn)

                            val matchingAssets = filenameToAssets[name]
                            if (matchingAssets != null && isSameFile(matchingAssets, size)) {
                                matchedUris.add(ContentUris.withAppendedId(contentUri, id))
                            }
                        }
                    }
                } catch (e: Exception) {
                    e.rethrowIfCancelled()
                    AppLogger.e("LocalMediaRepo", "Error querying MediaStore table $contentUri: ${e.message}", e)
                }
            }
        }

        queryTable(MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
        queryTable(MediaStore.Video.Media.EXTERNAL_CONTENT_URI)

        AppLogger.i("LocalMediaRepo", "Matched ${matchedUris.size} local MediaStore URIs out of ${assets.size} requested assets")
        return@withContext matchedUris.distinct()
    }

    /**
     * Starts deleting [uris] from the device. Returns the system confirmation the user still has to accept,
     * or null when there is nothing to confirm.
     *
     * Android 11+ asks once for all files, and moves them to the trash when [trash] is set.
     * Android 10 has no batch request: files are deleted one by one until one needs consent. The returned
     * request then carries the files still to delete, which the caller passes back here once the user agreed.
     * Android 9 and lower are not supported (see [isDeletionSupported]): nothing is deleted there.
     */
    suspend fun requestDeletion(uris: List<Uri>, trash: Boolean): LocalDeleteRequest? = withContext(Dispatchers.IO) {
        if (uris.isEmpty() || !isDeletionSupported) return@withContext null

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val intent = if (trash) {
                    MediaStore.createTrashRequest(context.contentResolver, uris, true)
                } else {
                    MediaStore.createDeleteRequest(context.contentResolver, uris)
                }
                LocalDeleteRequest(intent, remaining = emptyList())
            } else {
                deleteUntilConsentNeeded(uris)
            }
        } catch (e: Exception) {
            e.rethrowIfCancelled()
            AppLogger.e("LocalMediaRepo", "Error requesting local deletion: ${e.message}", e)
            null
        }
    }

    // Android 10: the system asks for consent per file through a RecoverableSecurityException.
    @RequiresApi(Build.VERSION_CODES.Q)
    private fun deleteUntilConsentNeeded(uris: List<Uri>): LocalDeleteRequest? {
        uris.forEachIndexed { index, uri ->
            try {
                context.contentResolver.delete(uri, null, null)
            } catch (e: android.app.RecoverableSecurityException) {
                // The consented file is retried too, so it stays in the remaining list.
                return LocalDeleteRequest(e.userAction.actionIntent, remaining = uris.drop(index))
            } catch (e: Exception) {
                AppLogger.e("LocalMediaRepo", "Failed deletion for $uri: ${e.message}")
            }
        }
        return null
    }

    /** Local deletion needs the system's consent dialogs, which exist from Android 10. */
    val isDeletionSupported: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    internal companion object {
        fun hasKnownSize(asset: Asset): Boolean = (asset.exifInfo?.fileSizeInBytes ?: 0L) > 0L

        /** True when a local file of [localSize] bytes is one of [candidates], which share its name. */
        fun isSameFile(candidates: List<Asset>, localSize: Long): Boolean =
            candidates.any { hasKnownSize(it) && it.exifInfo?.fileSizeInBytes == localSize }
    }
}

/** A system confirmation for deleting local files, and the files to retry once the user accepted it (Android 10). */
class LocalDeleteRequest(val intent: PendingIntent, val remaining: List<Uri>)
