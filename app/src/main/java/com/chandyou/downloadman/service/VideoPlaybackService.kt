package com.chandyou.downloadman.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.webkit.CookieManager
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MergingMediaSource
import com.chandyou.downloadman.MainActivity
import com.chandyou.downloadman.R
import com.chandyou.downloadman.core.browser.AdblockEngine
import com.chandyou.downloadman.core.browser.DetectedMediaItem
import android.util.Log
import com.chandyou.downloadman.core.browser.VideoExtractor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.net.URI

data class VideoPlaybackUiState(
    val item: DetectedMediaItem? = null,
    val userAgent: String = "",
    val selectedVariantIdx: Int = 0,
    val playUrl: String = "",
    val playAudioUrl: String = "",
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1f,
    val isSpeedBoosted: Boolean = false,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val detectedResolution: String = "",
    val errorText: String? = null,
    val attemptCount: Int = 0,
    val isUiVisible: Boolean = false,
    val isInlineVisible: Boolean = false,
    val isInPip: Boolean = false,
    val isBackgroundActive: Boolean = false
)

internal enum class HeaderStrategy { FULL_CAPTURED, ORIGIN_REFERER_ONLY, UA_COOKIES_ONLY }

internal fun sanitizeReplayHeaders(
    capturedHeaders: Map<String, String>,
    pageUrl: String,
    playUrl: String,
    userAgent: String,
    cookieHeader: String?,
    strategy: HeaderStrategy
): Map<String, String> {
    val dropKeys = setOf("range", "host", "content-length", "accept-encoding", "connection", "upgrade-insecure-requests")
    val out = LinkedHashMap<String, String>()

    if (strategy == HeaderStrategy.FULL_CAPTURED) {
        capturedHeaders.forEach { (k, v) ->
            val cleanKey = k.trim()
            val cleanVal = v.trim()
            if (cleanKey.isNotEmpty() && cleanVal.isNotEmpty() && cleanKey.lowercase() !in dropKeys) {
                out[cleanKey] = cleanVal
            }
        }
    }

    if (strategy != HeaderStrategy.UA_COOKIES_ONLY && pageUrl.isNotBlank()) {
        if (out.keys.none { it.equals("Referer", ignoreCase = true) }) {
            out["Referer"] = pageUrl
        }
        val origin = runCatching {
            val u = URI(pageUrl.trim())
            val scheme = u.scheme ?: "https"
            val host = u.host
            if (!host.isNullOrBlank()) {
                if (u.port > 0 && u.port != 80 && u.port != 443) "$scheme://$host:${u.port}" else "$scheme://$host"
            } else {
                ""
            }
        }.getOrDefault("")
        if (origin.isNotBlank() && out.keys.none { it.equals("Origin", ignoreCase = true) }) {
            out["Origin"] = origin
        }
    }

    if (!cookieHeader.isNullOrBlank() && out.keys.none { it.equals("Cookie", ignoreCase = true) }) {
        out["Cookie"] = cookieHeader
    }
    if (userAgent.isNotBlank() && out.keys.none { it.equals("User-Agent", ignoreCase = true) }) {
        out["User-Agent"] = userAgent
    }
    if (playUrl.isNotBlank() && out.keys.none { it.equals("Accept", ignoreCase = true) }) {
        out["Accept"] = "*/*"
    }
    return out
}

@OptIn(UnstableApi::class)
object VideoPlaybackManager {
    private val _state = MutableStateFlow(VideoPlaybackUiState())
    val state: StateFlow<VideoPlaybackUiState> = _state.asStateFlow()
    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private val mainHandler = Handler(Looper.getMainLooper())
    private var appContext: Context? = null
    private var playerInstance: ExoPlayer? = null
    private var listenerAttached = false
    private var simpleCache: SimpleCache? = null
    private var speedBeforeBoost: Float = 1f
    private var pendingRetryRunnable: Runnable? = null
    private val progressTicker = object : Runnable {
        override fun run() {
            val player = playerInstance ?: return
            val st = _state.value
            if (st.item == null) return
            val pos = player.currentPosition.coerceAtLeast(0L)
            val dur = player.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: st.durationMs
            val playing = player.isPlaying
            _positionMs.value = pos
            if (dur != st.durationMs || playing != st.isPlaying) {
                _state.value = st.copy(
                    positionMs = pos,
                    durationMs = dur,
                    isPlaying = playing
                )
            }
            if (playing) {
                mainHandler.postDelayed(this, 450L)
            }
        }
    }

    fun getPlayer(): ExoPlayer? = playerInstance

    fun openMedia(
        context: Context,
        item: DetectedMediaItem,
        userAgent: String,
        inline: Boolean = false
    ) {
        val ctx = context.applicationContext
        appContext = ctx
        cancelPendingRetry()
        speedBeforeBoost = 1f
        val initialIdx = item.variants.indexOfFirst {
            it.url == item.url && it.audioUrl == item.audioUrl
        }.coerceAtLeast(0)
        val activeVariant = item.variants.getOrNull(initialIdx)
        val playUrl = activeVariant?.url ?: item.url
        val playAudioUrl = activeVariant?.audioUrl ?: item.audioUrl

        _state.value = VideoPlaybackUiState(
            item = item,
            userAgent = userAgent,
            selectedVariantIdx = initialIdx,
            playUrl = playUrl,
            playAudioUrl = playAudioUrl,
            isBuffering = true,
            detectedResolution = item.resolution,
            playbackSpeed = 1f,
            isSpeedBoosted = false,
            attemptCount = 0,
            isUiVisible = !inline,
            isInlineVisible = inline,
            isInPip = false,
            isBackgroundActive = !inline
        )
        loadCurrentSource(ctx)
        if (!inline) {
            startForegroundMediaService(ctx)
        }
    }

    fun selectVariant(index: Int) {
        val ctx = appContext ?: return
        val cur = _state.value
        val item = cur.item ?: return
        val variant = item.variants.getOrNull(index) ?: return
        cancelPendingRetry()
        _state.value = cur.copy(
            selectedVariantIdx = index,
            playUrl = variant.url,
            playAudioUrl = variant.audioUrl,
            errorText = null,
            isBuffering = true,
            attemptCount = 0
        )
        loadCurrentSource(ctx)
        syncServiceState(ctx)
    }

    fun retryPlayback(manualBump: Boolean = true) {
        val ctx = appContext ?: return
        val cur = _state.value
        if (cur.item == null) return
        cancelPendingRetry()
        val nextAttempt = if (manualBump) (cur.attemptCount + 1) % 4 else cur.attemptCount
        _state.value = cur.copy(errorText = null, isBuffering = true, attemptCount = nextAttempt)
        loadCurrentSource(ctx)
        syncServiceState(ctx)
    }

    fun togglePlayPause() {
        val player = playerInstance ?: return
        if (player.isPlaying) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_ENDED) {
                player.seekTo(0L)
            }
            player.play()
        }
        appContext?.let(::syncServiceState)
    }

    fun seekTo(positionMs: Long) {
        val player = playerInstance ?: return
        val clamped = positionMs.coerceAtLeast(0L)
        player.seekTo(clamped)
        _state.value = _state.value.copy(positionMs = clamped)
        appContext?.let(::syncServiceState)
    }

    fun seekBy(deltaMs: Long) {
        val player = playerInstance ?: return
        val dur = player.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: Long.MAX_VALUE
        val target = (player.currentPosition + deltaMs).coerceIn(0L, dur)
        seekTo(target)
    }

    fun cycleSpeed() {
        val player = playerInstance ?: return
        val cur = _state.value.playbackSpeed
        val next = when {
            cur < 1f -> 1f
            cur == 1f -> 1.25f
            cur == 1.25f -> 1.5f
            cur == 1.5f -> 2f
            else -> 0.75f
        }
        speedBeforeBoost = next
        player.setPlaybackSpeed(next)
        _state.value = _state.value.copy(playbackSpeed = next, isSpeedBoosted = false)
        appContext?.let(::syncServiceState)
    }

    fun setTemporaryBoost(active: Boolean) {
        val player = playerInstance ?: return
        val cur = _state.value
        if (active) {
            if (cur.isSpeedBoosted) return
            speedBeforeBoost = cur.playbackSpeed
            player.setPlaybackSpeed(2f)
            _state.value = cur.copy(playbackSpeed = 2f, isSpeedBoosted = true)
            appContext?.let(::syncServiceState)
        } else {
            if (!cur.isSpeedBoosted) return
            val restored = speedBeforeBoost
            player.setPlaybackSpeed(restored)
            _state.value = cur.copy(playbackSpeed = restored, isSpeedBoosted = false)
            appContext?.let(::syncServiceState)
        }
    }

    fun showPlayerUi() {
        val cur = _state.value
        if (cur.item == null) return
        _state.value = cur.copy(
            isUiVisible = true,
            isInlineVisible = false,
            isInPip = false
        )
        appContext?.let(::startForegroundMediaService)
        startTicker()
    }

    fun minimizeToBackground() {
        val cur = _state.value
        if (cur.item == null) return
        _state.value = cur.copy(
            isUiVisible = false,
            isInlineVisible = false,
            isInPip = false,
            isBackgroundActive = true
        )
        appContext?.let(::startForegroundMediaService)
    }

    fun collapseInlineIfActive() {
        val cur = _state.value
        if (cur.isInlineVisible && !cur.isUiVisible && !cur.isBackgroundActive) {
            stopAndRelease()
        }
    }

    fun setPipActive(inPip: Boolean) {
        val cur = _state.value
        if (cur.item == null) return
        _state.value = cur.copy(
            isInPip = inPip,
            isUiVisible = if (inPip) false else cur.isUiVisible,
            isInlineVisible = if (inPip) false else cur.isInlineVisible
        )
    }

    fun stopAndRelease() {
        cancelPendingRetry()
        mainHandler.removeCallbacks(progressTicker)
        playerInstance?.let { p ->
            runCatching {
                p.stop()
                p.release()
            }
        }
        playerInstance = null
        listenerAttached = false
        speedBeforeBoost = 1f
        if (_state.value.item != null) {
            Log.i("PLAYER", "Stopped and released playback")
        }
        _state.value = VideoPlaybackUiState()
        appContext?.let { ctx ->
            runCatching { ctx.stopService(Intent(ctx, VideoPlaybackService::class.java)) }
        }
    }

    private fun cancelPendingRetry() {
        pendingRetryRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingRetryRunnable = null
    }

    @Synchronized
    private fun getOrCreateVideoCache(ctx: Context): SimpleCache? {
        simpleCache?.let { return it }
        return runCatching {
            val cacheDir = File(ctx.cacheDir, "video_cache")
            val evictor = LeastRecentlyUsedCacheEvictor(150L * 1024L * 1024L)
            val dbProvider = StandaloneDatabaseProvider(ctx.applicationContext)
            SimpleCache(cacheDir, evictor, dbProvider).also { simpleCache = it }
        }.getOrNull()
    }

    private fun ensurePlayer(ctx: Context): ExoPlayer {
        val existing = playerInstance
        if (existing != null) return existing
        val audioAttrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()
        val created = ExoPlayer.Builder(ctx)
            .setAudioAttributes(audioAttrs, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        if (!listenerAttached) {
            listenerAttached = true
            created.addListener(object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    _state.value = _state.value.copy(isPlaying = isPlaying)
                    if (isPlaying) startTicker()
                    appContext?.let(::syncServiceState)
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    val cur = _state.value
                    val dur = created.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: cur.durationMs
                    _state.value = cur.copy(
                        isBuffering = playbackState == Player.STATE_BUFFERING,
                        durationMs = dur,
                        errorText = if (playbackState == Player.STATE_READY) null else cur.errorText
                    )
                    appContext?.let(::syncServiceState)
                }

                override fun onVideoSizeChanged(videoSize: VideoSize) {
                    if (videoSize.width > 0 && videoSize.height > 0) {
                        _state.value = _state.value.copy(
                            videoWidth = videoSize.width,
                            videoHeight = videoSize.height,
                            detectedResolution = "${videoSize.width}x${videoSize.height}"
                        )
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    val cur = _state.value
                    val nextAttempt = cur.attemptCount + 1
                    Log.w("PLAYER", "Playback error (attempt $nextAttempt): ${error.errorCodeName} - ${error.message}")
                    cancelPendingRetry()
                    if (nextAttempt <= 3 && cur.item != null) {
                        _state.value = cur.copy(
                            attemptCount = nextAttempt,
                            isBuffering = true,
                            errorText = null
                        )
                        val r = Runnable {
                            pendingRetryRunnable = null
                            if (_state.value.item != null && _state.value.attemptCount == nextAttempt) {
                                appContext?.let(::loadCurrentSource)
                            }
                        }
                        pendingRetryRunnable = r
                        mainHandler.postDelayed(r, 250L)
                    } else {
                        val host = AdblockEngine.extractHost(cur.playUrl).ifBlank { cur.playUrl }
                        Log.e(
                            "PLAYER",
                            "Playback failed permanently on $host: ${error.errorCodeName} - ${error.message}",
                            error
                        )
                        _state.value = cur.copy(
                            isBuffering = false,
                            isPlaying = false,
                            errorText = error.localizedMessage
                                ?: appContext?.getString(R.string.video_player_error)
                        )
                        appContext?.let(::syncServiceState)
                    }
                }
            })
        }
        playerInstance = created
        return created
    }

    private fun loadCurrentSource(ctx: Context) {
        val st = _state.value
        val item = st.item ?: return
        val playUrl = st.playUrl
        val playAudioUrl = st.playAudioUrl
        val strategy = when (st.attemptCount) {
            0 -> HeaderStrategy.FULL_CAPTURED
            1 -> HeaderStrategy.ORIGIN_REFERER_ONLY
            else -> HeaderStrategy.UA_COOKIES_ONLY
        }
        val mergedCookies = linkedSetOf<String>()
        val cookieSources = if (item.pageUrl.isNotBlank() && VideoExtractor.isSameRegistrableDomain(playUrl, item.pageUrl)) {
            listOf(playUrl, item.pageUrl)
        } else {
            listOf(playUrl)
        }
        cookieSources.filter { it.isNotBlank() }.forEach { target ->
            runCatching { CookieManager.getInstance().getCookie(target) }
                .getOrNull()
                ?.split(';')
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.let { mergedCookies.addAll(it) }
        }
        val rawHeaders = sanitizeReplayHeaders(
            capturedHeaders = item.capturedHeaders,
            pageUrl = item.pageUrl,
            playUrl = playUrl,
            userAgent = st.userAgent,
            cookieHeader = mergedCookies.takeIf { it.isNotEmpty() }?.joinToString("; "),
            strategy = strategy
        )
        val headers = VideoExtractor.sanitizeHeadersForOrigin(playUrl, item.pageUrl.ifBlank { playUrl }, rawHeaders)
        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(false)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(20_000)
            .apply {
                val ua = headers.entries.firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }?.value
                    ?: st.userAgent
                if (ua.isNotBlank()) setUserAgent(ua)
                if (headers.isNotEmpty()) setDefaultRequestProperties(headers)
            }
        val upstreamFactory = DefaultDataSource.Factory(ctx, httpFactory)
        val cache = getOrCreateVideoCache(ctx)
        val dataSourceFactory = if (cache != null) {
            CacheDataSource.Factory()
                .setCache(cache)
                .setUpstreamDataSourceFactory(upstreamFactory)
                .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        } else {
            upstreamFactory
        }
        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)

        val lower = playUrl.lowercase()
        val looksHlsUrl = ".m3u8" in lower || "format=m3u8" in lower || "type=m3u8" in lower
        val isStreamHint = item.sourceType == "Stream" && ".mpd" !in lower && playAudioUrl.isBlank() && "/dlink" !in lower
        val flipMime = st.attemptCount == 3 && playAudioUrl.isBlank() && ".mp4" !in lower && ".webm" !in lower
        val forceHls = if (flipMime) !looksHlsUrl && !isStreamHint else (looksHlsUrl || isStreamHint)

        val itemBuilder = MediaItem.Builder().setUri(playUrl)
        when {
            forceHls -> itemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
            ".mpd" in lower -> itemBuilder.setMimeType(MimeTypes.APPLICATION_MPD)
        }

        val player = ensurePlayer(ctx)
        if (playAudioUrl.isNotBlank()) {
            player.setMediaSource(
                MergingMediaSource(
                    mediaSourceFactory.createMediaSource(itemBuilder.build()),
                    mediaSourceFactory.createMediaSource(MediaItem.fromUri(playAudioUrl))
                )
            )
        } else {
            player.setMediaItem(itemBuilder.build())
        }
        player.setPlaybackSpeed(st.playbackSpeed)
        player.playWhenReady = true
        player.prepare()
        startTicker()
    }

    private fun startTicker() {
        mainHandler.removeCallbacks(progressTicker)
        mainHandler.post(progressTicker)
    }

    private fun startForegroundMediaService(ctx: Context) {
        val intent = Intent(ctx, VideoPlaybackService::class.java).apply {
            action = VideoPlaybackService.ACTION_SYNC
        }
        runCatching { ContextCompat.startForegroundService(ctx, intent) }
    }

    private fun syncServiceState(ctx: Context) {
        if (_state.value.item == null) return
        val intent = Intent(ctx, VideoPlaybackService::class.java).apply {
            action = VideoPlaybackService.ACTION_SYNC
        }
        runCatching { ContextCompat.startForegroundService(ctx, intent) }
    }
}

class VideoPlaybackService : Service() {

    private var mediaSession: MediaSession? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        mediaSession = MediaSession(this, "DownloadManMedia").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() {
                    VideoPlaybackManager.getPlayer()?.play()
                }

                override fun onPause() {
                    VideoPlaybackManager.getPlayer()?.pause()
                }

                override fun onSeekTo(pos: Long) {
                    VideoPlaybackManager.seekTo(pos)
                }

                override fun onRewind() {
                    VideoPlaybackManager.seekBy(-10_000L)
                }

                override fun onFastForward() {
                    VideoPlaybackManager.seekBy(10_000L)
                }

                override fun onStop() {
                    VideoPlaybackManager.stopAndRelease()
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            })
            isActive = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE_PLAY_PAUSE -> VideoPlaybackManager.togglePlayPause()
            ACTION_SEEK_BACK -> VideoPlaybackManager.seekBy(-10_000L)
            ACTION_SEEK_FORWARD -> VideoPlaybackManager.seekBy(10_000L)
            ACTION_STOP -> {
                VideoPlaybackManager.stopAndRelease()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
        }
        updateMediaSessionAndNotification()
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        Log.i("PLAYER", "Task removed — stopping playback service")
        VideoPlaybackManager.stopAndRelease()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        mediaSession?.run {
            isActive = false
            release()
        }
        mediaSession = null
        super.onDestroy()
    }

    private fun ensureChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.media_playback_channel),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private val openAppPendingIntent: PendingIntent by lazy {
        PendingIntent.getActivity(
            this,
            100,
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra(EXTRA_OPEN_VIDEO_PLAYER, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
    private val rewindPendingIntent: PendingIntent by lazy { servicePendingIntent(101, ACTION_SEEK_BACK) }
    private val togglePendingIntent: PendingIntent by lazy { servicePendingIntent(102, ACTION_TOGGLE_PLAY_PAUSE) }
    private val forwardPendingIntent: PendingIntent by lazy { servicePendingIntent(103, ACTION_SEEK_FORWARD) }
    private val stopPendingIntent: PendingIntent by lazy { servicePendingIntent(104, ACTION_STOP) }

    private fun updateMediaSessionAndNotification() {
        val st = VideoPlaybackManager.state.value
        val item = st.item
        if (item == null) {
            val emptyNotif = Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_video)
                .setContentTitle(getString(R.string.browser_videos))
                .build()
            runCatching {
                startForeground(
                    NOTIFICATION_ID,
                    emptyNotif,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        val session = mediaSession ?: return
        val pbState = PlaybackState.Builder()
            .setActions(
                PlaybackState.ACTION_PLAY or
                    PlaybackState.ACTION_PAUSE or
                    PlaybackState.ACTION_PLAY_PAUSE or
                    PlaybackState.ACTION_SEEK_TO or
                    PlaybackState.ACTION_REWIND or
                    PlaybackState.ACTION_FAST_FORWARD or
                    PlaybackState.ACTION_STOP
            )
            .setState(
                when {
                    st.isPlaying -> PlaybackState.STATE_PLAYING
                    st.isBuffering -> PlaybackState.STATE_BUFFERING
                    else -> PlaybackState.STATE_PAUSED
                },
                st.positionMs,
                st.playbackSpeed
            )
            .build()
        session.setPlaybackState(pbState)

        val host = AdblockEngine.extractHost(item.pageUrl).ifBlank { AdblockEngine.extractHost(item.url) }
        session.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, item.title.ifBlank { host.ifBlank { getString(R.string.browser_videos) } })
                .putString(MediaMetadata.METADATA_KEY_ARTIST, host)
                .putLong(MediaMetadata.METADATA_KEY_DURATION, st.durationMs.coerceAtLeast(0L))
                .build()
        )

        val notification = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_video)
            .setContentTitle(item.title.ifBlank { getString(R.string.browser_videos) })
            .setContentText(host)
            .setContentIntent(openAppPendingIntent)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setOngoing(st.isPlaying)
            .setStyle(
                Notification.MediaStyle()
                    .setMediaSession(session.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2)
            )
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, R.drawable.ic_back),
                    getString(R.string.rewind_10s),
                    rewindPendingIntent
                ).build()
            )
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, if (st.isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                    getString(if (st.isPlaying) R.string.pause else R.string.resume),
                    togglePendingIntent
                ).build()
            )
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, R.drawable.ic_forward),
                    getString(R.string.forward_10s),
                    forwardPendingIntent
                ).build()
            )
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, R.drawable.ic_close),
                    getString(R.string.close),
                    stopPendingIntent
                ).build()
            )
            .build()

        startForeground(
            NOTIFICATION_ID,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        )
    }

    private fun servicePendingIntent(reqCode: Int, action: String): PendingIntent =
        PendingIntent.getService(
            this,
            reqCode,
            Intent(this, VideoPlaybackService::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    companion object {
        private const val CHANNEL_ID = "downloadman_media_playback"
        private const val NOTIFICATION_ID = 4092
        const val EXTRA_OPEN_VIDEO_PLAYER = "com.chandyou.downloadman.OPEN_VIDEO_PLAYER"
        const val ACTION_SYNC = "com.chandyou.downloadman.media.SYNC"
        const val ACTION_TOGGLE_PLAY_PAUSE = "com.chandyou.downloadman.media.TOGGLE_PLAY_PAUSE"
        const val ACTION_SEEK_BACK = "com.chandyou.downloadman.media.SEEK_BACK"
        const val ACTION_SEEK_FORWARD = "com.chandyou.downloadman.media.SEEK_FORWARD"
        const val ACTION_STOP = "com.chandyou.downloadman.media.STOP"
    }
}
