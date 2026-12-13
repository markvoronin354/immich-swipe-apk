package com.markvoronin.immichswipe.core.cache

import android.content.Context
import androidx.work.Constraints
import coil3.SingletonImageLoader
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.markvoronin.immichswipe.core.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit


object CacheManager {
    private const val TAG = "CacheManager"
    private const val WORK_NAME = "CacheMaintenanceWork"
    private const val SHARED_ASSETS_DIR = "shared_assets"
    /** Coil's disk cache folder inside the cache directory. */
    const val IMAGE_CACHE_DIR = "image_cache"
    private const val EXPIRATION_TIME_MS = 24 * 60 * 60 * 1000L // 24 Hours
    fun schedulePeriodicMaintenance(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiresBatteryNotLow(true)
            .build()

        val maintenanceWork = PeriodicWorkRequestBuilder<CacheCleanupWorker>(1, TimeUnit.DAYS)
            .setConstraints(constraints)
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            maintenanceWork
        )
    }

    suspend fun performMaintenance(context: Context) = withContext(Dispatchers.IO) {
        try {
            AppLogger.d(TAG, "Starting cache maintenance")
            
            // 1. Clean expired shared assets
            cleanSharedAssets(context)
            
            // 2. Check global size and clean if necessary
            checkAndLimitGlobalCache(context)
            
            AppLogger.d(TAG, "Cache maintenance finished")
        } catch (e: Exception) {
            AppLogger.e(TAG, "Error during cache maintenance", e)
        }
    }


    private fun cleanSharedAssets(context: Context) {
        val sharedDir = File(context.cacheDir, SHARED_ASSETS_DIR)
        if (!sharedDir.exists()) return

        val now = System.currentTimeMillis()
        var deletedCount = 0
        var deletedSize = 0L

        sharedDir.listFiles()?.forEach { file ->
            if (now - file.lastModified() > EXPIRATION_TIME_MS) {
                val size = file.length()
                if (file.delete()) {
                    deletedCount++
                    deletedSize += size
                }
            }
        }

        if (deletedCount > 0) {
            AppLogger.i(TAG, "Shared assets cleanup: $deletedCount files deleted (${deletedSize / 1024} KB freed)")
        }
    }


    private fun checkAndLimitGlobalCache(context: Context) {
        val cacheDir = context.cacheDir
        val totalSize = getFolderSize(cacheDir)
        val maxCacheSize = CachePolicy.otherCacheLimitBytes(context)

        if (totalSize > maxCacheSize) {
            AppLogger.i(TAG, "Cache too large (${totalSize / (1024 * 1024)} MB). Launching aggressive cleanup...")

            val allFiles = getAllFiles(cacheDir).sortedBy { it.lastModified() }
            
            var currentSize = totalSize
            var deletedCount = 0

            val targetSize = (maxCacheSize * 0.7).toLong()
            
            for (file in allFiles) {
                if (currentSize <= targetSize) break

                if (file.name == "current_logs.txt") continue
                
                val fileSize = file.length()
                if (file.delete()) {
                    currentSize -= fileSize
                    deletedCount++
                }
            }
            AppLogger.i(TAG, "Aggressive cleanup finished: $deletedCount files deleted. New size: ${currentSize / (1024 * 1024)} MB")
        }
    }

    private fun getFolderSize(file: File): Long {
        var size = 0L
        if (file.isDirectory) {
            if (file.name == VideoCache.DIR_NAME || file.name == IMAGE_CACHE_DIR) return 0L
            file.listFiles()?.forEach { size += getFolderSize(it) }
        } else {
            size = file.length()
        }
        return size
    }

    private fun getAllFiles(file: File): List<File> {
        val result = mutableListOf<File>()
        if (file.isDirectory) {
            if (file.name == VideoCache.DIR_NAME || file.name == IMAGE_CACHE_DIR) return emptyList()
            file.listFiles()?.forEach { result.addAll(getAllFiles(it)) }
        } else {
            result.add(file)
        }
        return result
    }

    /**
     * Empties the image, video and other caches. The image and video caches stay open while screens use
     * them, so they are cleared through their owners instead of deleting their folders underneath them.
     */
    suspend fun clearAllCache(context: Context) {
        withContext(Dispatchers.IO) {
            val imageLoader = SingletonImageLoader.get(context)
            imageLoader.memoryCache?.clear()
            imageLoader.diskCache?.clear()

            VideoCache.clear(context)

            context.cacheDir.listFiles()?.forEach { file ->
                if (file.name != VideoCache.DIR_NAME && file.name != IMAGE_CACHE_DIR) {
                    deleteRecursive(file)
                }
            }
        }
    }

    private fun deleteRecursive(fileOrDirectory: File) {
        if (fileOrDirectory.isDirectory) {
            fileOrDirectory.listFiles()?.forEach { deleteRecursive(it) }
        }
        fileOrDirectory.delete()
    }
}
