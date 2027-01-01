package com.inclusave.echoalert

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import java.io.File

/**
 * Shared 150 MB LRU Media3 Disk Cache + Cloudflare R2 / External CDN Stream Resolver.
 *
 * Eliminates split-screen re-buffering & network seek stutter by caching streamed Subject and TTSL
 * segments on local flash storage (< 1 ms local reads on loop, replay, or orientation change).
 */
@OptIn(UnstableApi::class)
object InclusaveVideoCache {
    private const val MAX_CACHE_BYTES = 150L * 1024L * 1024L // 150 MB LRU disk cache

    @Volatile
    private var simpleCache: SimpleCache? = null

    fun getCache(context: Context): SimpleCache {
        return simpleCache ?: synchronized(this) {
            simpleCache ?: run {
                val appCtx = context.applicationContext
                val dir = File(appCtx.cacheDir, "inclusave_media_cache")
                val evictor = LeastRecentlyUsedCacheEvictor(MAX_CACHE_BYTES)
                val dbProvider = StandaloneDatabaseProvider(appCtx)
                SimpleCache(dir, evictor, dbProvider).also { simpleCache = it }
            }
        }
    }

    fun mediaSourceFactory(context: Context): DefaultMediaSourceFactory {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setConnectTimeoutMs(8_000)
            .setReadTimeoutMs(12_000)
            .setAllowCrossProtocolRedirects(true)
        val cacheFactory = CacheDataSource.Factory()
            .setCache(getCache(context))
            .setUpstreamDataSourceFactory(httpFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        return DefaultMediaSourceFactory(context.applicationContext)
            .setDataSourceFactory(cacheFactory)
    }

    /**
     * Resolves a stream URL against the Mission-Control-managed Cloudflare R2 / external CDN first,
     * falling back cleanly to the primary Inclusave origin server when no CDN URL is configured.
     */
    fun resolveStreamUrl(streamUrl: String, originServerUrl: String): String {
        val trimmed = streamUrl.trim()
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) return trimmed
        val cdn = InclusaveConfig.mediaCdnBaseUrl.trim().trimEnd('/')
        if (cdn.startsWith("https://") || cdn.startsWith("http://")) {
            // Map /v1/media/stream/<filename>.mp4 -> <cdn>/streams/<filename>.mp4
            val filename = trimmed.substringAfterLast('/')
            if (filename.endsWith(".mp4", ignoreCase = true) || filename.endsWith(".m3u8", ignoreCase = true)) {
                return "$cdn/streams/$filename"
            }
            val rel = if (trimmed.startsWith("/")) trimmed else "/$trimmed"
            return "$cdn$rel"
        }
        val cleanBase = originServerUrl.trimEnd('/')
        val rel = if (trimmed.startsWith("/")) trimmed else "/$trimmed"
        return "$cleanBase$rel"
    }
}
