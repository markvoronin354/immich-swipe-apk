package com.markvoronin.immichswipe.feature.swipe.utils

import android.content.Context
import coil3.SingletonImageLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Drops the cached images of [assetIds] after their server image changed (a saved rotation), so the
 * next load fetches the new rendering instead of showing the old one.
 */
suspend fun evictAssetImages(context: Context, baseUrl: String, assetIds: Set<String>) {
    if (assetIds.isEmpty()) return
    val loader = SingletonImageLoader.get(context)
    loader.memoryCache?.let { cache ->
        // Explicit keys start with the id ("<id>-preview", "<id>-original…"); the rest are the image URLs.
        cache.keys
            .filter { key -> assetIds.any { id -> key.key.startsWith("$id-") || key.key.contains("/assets/$id/") } }
            .forEach { cache.remove(it) }
    }
    val diskCache = loader.diskCache ?: return
    val base = baseUrl.removeSuffix("/")
    withContext(Dispatchers.IO) {
        assetIds.forEach { id ->
            diskCache.remove("$base/api/assets/$id/thumbnail?format=WEBP&size=preview&edited=true")
            diskCache.remove("$base/api/assets/$id/thumbnail?format=WEBP&size=thumbnail&edited=true")
            diskCache.remove("$base/api/assets/$id/original?edited=true")
        }
    }
}
