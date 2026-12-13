package com.markvoronin.immichswipe.core.cache

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.CacheDataSink
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import com.markvoronin.immichswipe.core.AppLogger
import com.markvoronin.immichswipe.core.net.ImmichAuthInterceptor
import com.markvoronin.immichswipe.core.net.MediaHttp
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.File

/**
 * Singleton managing the video cache for ExoPlayer to prevent re-buffering on loop.
 */
@OptIn(UnstableApi::class)
object VideoCache {
    private var cache: SimpleCache? = null

    @Synchronized
    fun getCache(context: Context): SimpleCache {
        if (cache == null) {
            val cacheDir = File(context.cacheDir, DIR_NAME)
            if (!cacheDir.exists()) cacheDir.mkdirs()
            cache = SimpleCache(
                cacheDir,
                LeastRecentlyUsedCacheEvictor(CachePolicy.videoCacheBytes(context)),
                StandaloneDatabaseProvider(context)
            )
        }
        return cache!!
    }

    /**
     * Empties the video cache. Players may hold the open [SimpleCache], so it is emptied in place rather
     * than released: a released cache throws on the next read. A player reading a removed file falls back
     * to the network ([CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR]). Blocking: call it off the main thread.
     */
    @Synchronized
    fun clear(context: Context) {
        val open = cache
        if (open == null) {
            // Nothing in this process uses the folder, so it can simply go.
            File(context.cacheDir, DIR_NAME).deleteRecursively()
            return
        }
        var failed = 0
        open.keys.toList().forEach { key ->
            try {
                open.removeResource(key)
            } catch (e: Exception) {
                failed++
                AppLogger.w("VideoCache", "Could not remove cached video $key: ${e.message}")
            }
        }
        AppLogger.i("VideoCache", "Video cache cleared ($failed entries could not be removed)")
    }

    const val DIR_NAME = "video_cache"

    /**
     * Cached, authenticated upstream for video. The API key and the account's custom headers are added per
     * request by a resolver and only when the request goes to the active server, so callers never need to
     * pass them.
     */
    fun getCacheDataSourceFactory(context: Context): CacheDataSource.Factory {
        val httpDataSourceFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(30_000)

        val appContext = context.applicationContext
        val authenticatedUpstream = ResolvingDataSource.Factory(httpDataSourceFactory) { dataSpec ->
            val session = MediaHttp.activeSession(appContext)
            val url = dataSpec.uri.toString().toHttpUrlOrNull()
            if (session != null && url != null && ImmichAuthInterceptor.isSameOrigin(url, session.baseUrl)) {
                dataSpec.withAdditionalHeaders(mapOf(ImmichAuthInterceptor.KEY_HEADER to session.apiKey) + session.headers)
            } else {
                dataSpec
            }
        }

        val cacheInstance = getCache(context)

        return CacheDataSource.Factory()
            .setCache(cacheInstance)
            .setUpstreamDataSourceFactory(authenticatedUpstream)
            .setCacheWriteDataSinkFactory(CacheDataSink.Factory().setCache(cacheInstance))
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }
}
