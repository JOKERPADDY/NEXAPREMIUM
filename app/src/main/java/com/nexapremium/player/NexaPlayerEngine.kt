package com.nexapremium.player

import android.app.PendingIntent
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.session.MediaSession
import com.nexapremium.app.MainActivity
import com.nexapremium.data.api.NexaHeaderInterceptor
import com.nexapremium.data.api.model.MediaSourceDto
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NexaPlayerEngine @Inject constructor(
    private val okHttpClient: OkHttpClient
) {
    private var exoPlayer: ExoPlayer? = null
    private var mediaSession: MediaSession? = null
    private var simpleCache: SimpleCache? = null

    @OptIn(UnstableApi::class)
    @Synchronized
    private fun getSimpleCache(context: Context): SimpleCache {
        if (simpleCache == null) {
            val cacheDir = File(context.applicationContext.cacheDir, "media_cache")
            val evictor = LeastRecentlyUsedCacheEvictor(250 * 1024 * 1024L)
            val databaseProvider = StandaloneDatabaseProvider(context.applicationContext)
            simpleCache = SimpleCache(cacheDir, evictor, databaseProvider)
        }
        return simpleCache!!
    }

    /**
     * Specialized OkHttpClient instance for media streaming.
     * Strips NexaHeaderInterceptor (which injects "Accept: application/json") and
     * HttpLoggingInterceptor (which creates header logging locks during continuous fetches),
     * enabling smooth binary MP4 stream delivery on TV hardware.
     */
    private val mediaOkHttpClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .apply {
                interceptors().removeAll { it is NexaHeaderInterceptor || it is HttpLoggingInterceptor }
            }
            .connectionPool(ConnectionPool(8, 5, TimeUnit.MINUTES))
            .retryOnConnectionFailure(true)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    @OptIn(UnstableApi::class)
    fun getOrCreatePlayer(context: Context): ExoPlayer {
        if (exoPlayer == null) {
            val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val isLowRamDevice = activityManager?.isLowRamDevice == true
            val isTvDevice = context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
            val renderersFactory = DefaultRenderersFactory(context.applicationContext)
                .setEnableDecoderFallback(true)

            val loadControl = DefaultLoadControl.Builder()
                .setBufferDurationsMs(
                    /* minBufferMs = */ if (isLowRamDevice) 15_000 else if (isTvDevice) 20_000 else 30_000,
                    /* maxBufferMs = */ if (isLowRamDevice) 30_000 else if (isTvDevice) 45_000 else 60_000,
                    /* bufferForPlaybackMs = */ if (isLowRamDevice) 2_500 else 3_000,
                    /* bufferForPlaybackAfterRebufferMs = */ 5_000
                )
                .setPrioritizeTimeOverSizeThresholds(!isLowRamDevice)
                .setBackBuffer(if (isLowRamDevice) 5_000 else if (isTvDevice) 10_000 else 30_000, true)
                .apply {
                    if (isLowRamDevice) setTargetBufferBytes(32 * 1024 * 1024)
                }
                .build()

            val player = ExoPlayer.Builder(context.applicationContext, renderersFactory)
                .setLoadControl(loadControl)
                .build()

            val sessionIntent = Intent(context.applicationContext, MainActivity::class.java)
            val pendingIntent = PendingIntent.getActivity(
                context.applicationContext,
                0,
                sessionIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            mediaSession = MediaSession.Builder(context.applicationContext, player)
                .setSessionActivity(pendingIntent)
                .build()

            exoPlayer = player
        }
        return exoPlayer!!
    }

    fun currentPlayer(): ExoPlayer? = exoPlayer

    @OptIn(UnstableApi::class)
    fun prepareMedia(
        context: Context,
        detailPath: String,
        sources: List<MediaSourceDto>,
        startPositionMs: Long = 0L
    ): String? {
        val playableSources = sources.filter { !it.url.isNullOrBlank() }

        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val isLowRamDevice = activityManager?.isLowRamDevice == true
        val isTvDevice = context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
        val preferredMaxHeight = when {
            isLowRamDevice -> 720
            isTvDevice -> 1080
            else -> Int.MAX_VALUE
        }
        val preferredSources = playableSources.filter { source ->
            val height = resolutionHeight(source)
            height == 0 || height <= preferredMaxHeight
        }
        val selectionPool = preferredSources.ifEmpty { playableSources }

        // Prefer a stream the device can decode reliably; use a higher resolution
        // only when the service does not provide a lower compatible alternative.
        val selectedSource = selectionPool.maxByOrNull(::resolutionHeight)

        if (selectedSource != null) {
            prepareSource(context, detailPath, selectedSource, startPositionMs)
        }
        return selectedSource?.effectiveQuality
    }

    private fun resolutionHeight(source: MediaSourceDto): Int {
        val label = (source.resolutions?.takeIf { it.isNotBlank() } ?: source.quality).orEmpty().uppercase()
        return when {
            "2160" in label || "4K" in label || "UHD" in label -> 2160
            "1440" in label || "2K" in label -> 1440
            "1080" in label || "FHD" in label -> 1080
            "720" in label || "HD" in label -> 720
            else -> label.filter(Char::isDigit).toIntOrNull() ?: 0
        }
    }

    @OptIn(UnstableApi::class)
    fun prepareSource(
        context: Context,
        detailPath: String,
        source: MediaSourceDto,
        startPositionMs: Long = 0L
    ) {
        val player = getOrCreatePlayer(context)
        val mediaUrl = source.url ?: return

        // Prevent redundant re-preparation if the player is actively playing or buffering the exact same media URL
        val currentUri = player.currentMediaItem?.localConfiguration?.uri?.toString()
        val isActivelyPlayingOrBuffering = (player.playbackState == ExoPlayer.STATE_READY || player.playbackState == ExoPlayer.STATE_BUFFERING) && player.playWhenReady
        if (currentUri == mediaUrl && isActivelyPlayingOrBuffering) {
            if (startPositionMs > 0 && Math.abs(player.currentPosition - startPositionMs) > 2000L) {
                player.seekTo(startPositionMs)
            }
            return
        }

        // Reset playback parameters to default state when changing media items
        player.playbackParameters = PlaybackParameters.DEFAULT

        val cleanPath = detailPath.trimStart('/')
        val refererPath = if (cleanPath.startsWith("movies/") || cleanPath.startsWith("series/")) cleanPath else "movies/$cleanPath"

        val headers = mutableMapOf(
            "User-Agent" to "okhttp/4.11.0",
            "Accept" to "*/*",
            "Referer" to "https://themoviebox.xyz/$refererPath",
            "Origin" to "https://themoviebox.xyz"
        )
        source.effectiveHeaders.let { headers.putAll(it) }

        // Guarantee User-Agent header is okhttp/4.11.0 as required by CDN bcdnxw.hakunaymatata.com
        if (!headers.containsKey("User-Agent") || headers["User-Agent"].isNullOrBlank()) {
            headers["User-Agent"] = "okhttp/4.11.0"
        }

        val httpDataSourceFactory = OkHttpDataSource.Factory(mediaOkHttpClient)
            .setDefaultRequestProperties(headers)

        val cacheDataSourceFactory = CacheDataSource.Factory()
            .setCache(getSimpleCache(context))
            .setUpstreamDataSourceFactory(httpDataSourceFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

        val displayTitle = detailPath.substringAfterLast('/').replace(Regex("[-_]+"), " ").ifBlank { "NEXAPREMIUM" }
        val metadata = MediaMetadata.Builder()
            .setTitle(displayTitle)
            .setDisplayTitle(displayTitle)
            .build()

        val isDash = source.format.equals("DASH", ignoreCase = true) ||
            mediaUrl.substringBefore('?').substringBefore('#').endsWith(".mpd", ignoreCase = true)
        val isHls = source.format.equals("HLS", ignoreCase = true) ||
            mediaUrl.substringBefore('?').substringBefore('#').endsWith(".m3u8", ignoreCase = true)
        val mediaItem = MediaItem.Builder()
            .setUri(mediaUrl)
            .setMediaMetadata(metadata)
            .apply {
                if (isDash) {
                    setMimeType(MimeTypes.APPLICATION_MPD)
                } else if (isHls) {
                    setMimeType(MimeTypes.APPLICATION_M3U8)
                }
                if (isHls && cleanPath.startsWith("sports/")) {
                    setLiveConfiguration(
                        MediaItem.LiveConfiguration.Builder()
                            .setTargetOffsetMs(15_000L)
                            .setMinOffsetMs(10_000L)
                            .setMaxOffsetMs(30_000L)
                            .build()
                    )
                }
            }
            .build()

        val mediaSource = when {
            isDash -> DashMediaSource.Factory(cacheDataSourceFactory).createMediaSource(mediaItem)
            isHls -> HlsMediaSource.Factory(cacheDataSourceFactory).createMediaSource(mediaItem)
            else -> ProgressiveMediaSource.Factory(cacheDataSourceFactory).createMediaSource(mediaItem)
        }

        player.setMediaSource(mediaSource)
        player.prepare()
        if (startPositionMs > 0) {
            player.seekTo(startPositionMs)
        }
        player.playWhenReady = true
    }

    fun release() {
        try {
            mediaSession?.release()
        } catch (e: Exception) {
            // Ignore release exception if session was already destroyed
        }
        mediaSession = null
        exoPlayer?.stop()
        exoPlayer?.release()
        exoPlayer = null
    }
}
