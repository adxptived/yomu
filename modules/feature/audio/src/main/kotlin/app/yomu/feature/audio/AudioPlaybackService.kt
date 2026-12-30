package app.yomu.feature.audio

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaNotification
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import app.yomu.core.datastore.AppSettings
import app.yomu.core.network.NetworkClients
import app.yomu.data.audio.AudiobookStore
import app.yomu.data.audio.YouTubeClient
import app.yomu.data.source.SourceManager
import app.yomu.data.source.audiobookshelf.AbsSyncOutcome
import app.yomu.data.source.audiobookshelf.AudiobookshelfSync
import app.yomu.domain.audio.AudioGain
import app.yomu.domain.model.AudioNavEntry
import app.yomu.domain.model.AudioOrigin
import app.yomu.domain.model.AudioPositions
import app.yomu.domain.model.AudioTrack
import app.yomu.domain.model.AudiobookManifest
import app.yomu.domain.model.Book
import app.yomu.domain.model.Locator
import app.yomu.domain.model.ReadingStatus
import app.yomu.domain.privacy.IncognitoPolicy
import app.yomu.domain.privacy.PersistenceEvent
import app.yomu.domain.repository.BookRepository
import app.yomu.domain.repository.StatsRepository
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import java.io.File
import java.lang.ref.WeakReference
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.koin.android.ext.android.inject
import timber.log.Timber

/** Opens the app at a book from the notification and lock screen; provided by the app module. */
fun interface AudioSessionActivity {
    fun intent(context: Context, bookId: Long): PendingIntent?
}

/**
 * Plays audiobooks in the background with a media notification, lock-screen, headset and Bluetooth controls. The
 * service owns the playlist of the book: it loads tracks, resolves YouTube streams, restores and saves the position,
 * records listening time and runs the sleep timer.
 *
 * Android Auto (A03d) needs a browse tree, which only a `MediaLibraryService` exposes. The superclass is not swapped
 * without a head unit to exercise the browse/auth protocol; this session is already the single command owner such a
 * tree would call into.
 */
@OptIn(UnstableApi::class)
class AudioPlaybackService : MediaSessionService() {
    private val books: BookRepository by inject()
    private val store: AudiobookStore by inject()
    private val stats: StatsRepository by inject()
    private val network: NetworkClients by inject()
    private val appSettings: AppSettings by inject()
    private val sessionActivity: AudioSessionActivity by inject()
    private val sourceManager: SourceManager by inject()
    private val absSync: AudiobookshelfSync by inject()

    // Incognito keeps listening out of progress, status and statistics, like reading a text book. Kept current by a
    // collector and read explicitly on every load, where a suspend read is possible.
    @Volatile private var incognito = false
    @Volatile private var privacyGeneration = 0L

    /** "Hide on the lock screen" for the media notification (privacy without incognito keeps the shade content). */
    @Volatile private var hideOnLockScreen = false

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var player: ExoPlayer

    /**
     * The player the session exposes. Every manual seek (screen, notification, headset, Bluetooth, car kit) goes
     * through it, so the skip semantics and the seek journal have one owner inside the service.
     */
    private lateinit var seeking: ForwardingPlayer
    private var session: MediaSession? = null

    private var book: Book? = null
    private var tracks: List<AudioTrack> = emptyList()
    private var nav: List<AudioNavEntry> = emptyList()
    private val durations = mutableMapOf<Int, Long>()
    private val resolved = mutableSetOf<Int>()
    private val resolvedStreams = mutableMapOf<Int, Resolved>()
    private var loadJob: Job? = null
    private var saveJob: Job? = null
    private var sleepJob: Job? = null
    private var sleepAt = 0L
    private var sleepDurationMs = 0L
    private var sleepChapter = false
    private var listeningSince = 0L
    private var pausedAt = 0L
    private var skipSilence = false
    private var settings = AudioSettings()

    /** ReplayGain correction of the current track; 1 when gain is off or the track declares none. */
    private var gainFactor = 1f
    private var gainJob: Job? = null

    /** Volume left by the sleep fade, kept apart so a track change does not undo it. */
    private var sleepVolume = 1f
    private val historyStore by lazy { AudioHistoryStore(this) }

    /** The last manual jumps of the open book; published to the player screen and saved to a file per book. */
    private var recent = emptyList<AudioPositionEvent>()

    /** Why the next recorded seek happened; set around the skip commands. */
    private var seekReason = AudioHistory.SEEK
    private var lastWidgetState: AudioWidgetState? = null
    private var widgetPublished = false
    private val retriedAt = mutableMapOf<Int, Long>()
    private val expiresAt = mutableMapOf<Int, Long>()
    private val resolvingVersion = mutableMapOf<Int, Int>()
    private var streamVersion = 0

    // Bumped on every load: stream lookups still running for an earlier book (or an earlier load of the same one) are dropped.
    private var generation = 0
    private var retryJob: Job? = null
    private var resumeSyncJob: Job? = null
    private var networkRetries = 0
    private var boundVideoView: WeakReference<TextureView>? = null

    // Stream servers of YouTube expect the user agent of the client that asked for the address.
    // Bounded LRU map keyed by exact stream URL plus last-known YouTube headers fallback for HLS child manifests/segments.
    private val streamHeadersLock = Any()
    private val streamHeaders = object : LinkedHashMap<String, Map<String, String>>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Map<String, String>>?): Boolean = size > 64
    }
    @Volatile private var lastYouTubeHeaders: Map<String, String>? = null
    @Volatile private var networkEpoch: Long = 0L
    private val resolvedNetworkEpoch = mutableMapOf<Int, Long>()
    @Volatile private var protectedKeys: Set<String> = emptySet()
    @Volatile private var lastError: String? = null
    @Volatile private var lastAbsPushAt: Long = 0L
    private val settingsWriteLock = kotlinx.coroutines.sync.Mutex()

    private fun refreshProtectedKeys() {
        if (!::player.isInitialized) {
            protectedKeys = emptySet()
            return
        }
        val keys = HashSet<String>(4)
        val currentIdx = player.currentMediaItemIndex
        for (idx in listOf(currentIdx, currentIdx + 1)) {
            if (idx in 0 until player.mediaItemCount) {
                val cfg = player.getMediaItemAt(idx).localConfiguration ?: continue
                cfg.customCacheKey?.let(keys::add)
                keys.add(cfg.uri.toString())
            }
        }
        protectedKeys = keys
    }

    override fun onCreate() {
        super.onCreate()
        activeService = WeakReference(this)
        // The media notification is a notification too: "hide on the lock screen" applies to it, and incognito uses
        // generic metadata as well (see metadata()).
        setMediaNotificationProvider(
            PrivateMediaNotificationProvider(DefaultMediaNotificationProvider(this)) { hideOnLockScreen || incognito },
        )
        // Strip cookies for YouTube media hosts (googlevideo.com) to avoid bot-check failures and cookie leakage.
        val audioOkHttp = network.downloadClient.newBuilder()
            .cookieJar(object : okhttp3.CookieJar {
                override fun saveFromResponse(url: okhttp3.HttpUrl, cookies: List<okhttp3.Cookie>) {
                    if (isYouTubeMediaHost(url.host)) return
                    network.downloadClient.cookieJar.saveFromResponse(url, cookies)
                }

                override fun loadForRequest(url: okhttp3.HttpUrl): List<okhttp3.Cookie> =
                    if (isYouTubeMediaHost(url.host)) emptyList() else network.downloadClient.cookieJar.loadForRequest(url)
            })
            .build()
        val http = OkHttpDataSource.Factory(audioOkHttp)
        val chunkedHttp = androidx.media3.datasource.DataSource.Factory {
            YouTubeChunkedDataSource(http.createDataSource())
        }
        val upstream = androidx.media3.datasource.DefaultDataSource.Factory(this, chunkedHttp)
        val resolvingSource = ResolvingDataSource.Factory(upstream) { spec ->
            val urlStr = spec.uri.toString()
            val ytHeaders = synchronized(streamHeadersLock) { streamHeaders[urlStr] }
                ?: spec.uri.host?.takeIf(::isYouTubeMediaHost)?.let { lastYouTubeHeaders }
            val headers = ytHeaders ?: sourceManager.authHeadersForUrl(urlStr).takeIf { it.isNotEmpty() }
            headers?.let { spec.withAdditionalHeaders(it) } ?: spec
        }
        // Progressive playback must start immediately, while already-read ranges survive a short network drop.
        // The explicit offline action remains the durable, whole-track copy and is not evicted by this cache.
        // Wrapped in a lazy DataSource.Factory so SimpleCache + SQLite are opened on ExoPlayer's IO thread, never on Main.
        val appCtx = applicationContext
        val cachedSource = androidx.media3.datasource.DataSource.Factory {
            val cache = runCatching { getOrCreateStreamCache(appCtx) }
                .onFailure { Timber.w(it, "Audio stream cache unavailable; falling back to direct stream") }
                .getOrNull()
            if (cache == null) {
                resolvingSource.createDataSource()
            } else {
                CacheDataSource.Factory()
                    .setCache(cache)
                    .setUpstreamDataSourceFactory(resolvingSource)
                    .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
                    .createDataSource()
            }
        }
        app.yomu.core.common.CacheHooks.clearAudioStreamCache = {
            clearInactiveStreamCache(appCtx, activeService?.get()?.protectedKeys.orEmpty())
        }
        // Adapt buffer sizes to metered / Data Saver connections so mobile data isn't burned on unused buffer.
        val sharedAllocator = androidx.media3.exoplayer.upstream.DefaultAllocator(true, C.DEFAULT_BUFFER_SEGMENT_SIZE)
        val normalLoadControl = DefaultLoadControl.Builder()
            .setAllocator(sharedAllocator)
            .setBufferDurationsMs(MIN_BUFFER_MS, MAX_BUFFER_MS, DefaultLoadControl.DEFAULT_BUFFER_FOR_PLAYBACK_MS, DefaultLoadControl.DEFAULT_BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS)
            .setBackBuffer(BACK_BUFFER_MS, true)
            .build()
        val saverLoadControl = DefaultLoadControl.Builder()
            .setAllocator(sharedAllocator)
            .setBufferDurationsMs(SAVER_MIN_BUFFER_MS, SAVER_MAX_BUFFER_MS, DefaultLoadControl.DEFAULT_BUFFER_FOR_PLAYBACK_MS, DefaultLoadControl.DEFAULT_BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS)
            .setBackBuffer(SAVER_BACK_BUFFER_MS, true)
            .build()
        val loadControl = object : androidx.media3.exoplayer.LoadControl {
            private fun active(): DefaultLoadControl = if (app.yomu.core.network.DataSaver.active) saverLoadControl else normalLoadControl
            override fun onPrepared(playerId: androidx.media3.exoplayer.analytics.PlayerId) {
                normalLoadControl.onPrepared(playerId)
                saverLoadControl.onPrepared(playerId)
            }
            override fun onTracksSelected(
                parameters: androidx.media3.exoplayer.LoadControl.Parameters,
                trackGroups: androidx.media3.exoplayer.source.TrackGroupArray,
                trackSelections: Array<out androidx.media3.exoplayer.trackselection.ExoTrackSelection?>,
            ) {
                normalLoadControl.onTracksSelected(parameters, trackGroups, trackSelections)
                saverLoadControl.onTracksSelected(parameters, trackGroups, trackSelections)
            }
            override fun onStopped(playerId: androidx.media3.exoplayer.analytics.PlayerId) {
                normalLoadControl.onStopped(playerId)
                saverLoadControl.onStopped(playerId)
            }
            override fun onReleased(playerId: androidx.media3.exoplayer.analytics.PlayerId) {
                normalLoadControl.onReleased(playerId)
                saverLoadControl.onReleased(playerId)
            }
            override fun getAllocator(playerId: androidx.media3.exoplayer.analytics.PlayerId): androidx.media3.exoplayer.upstream.Allocator = sharedAllocator
            override fun getBackBufferDurationUs(playerId: androidx.media3.exoplayer.analytics.PlayerId): Long = active().getBackBufferDurationUs(playerId)
            override fun retainBackBufferFromKeyframe(playerId: androidx.media3.exoplayer.analytics.PlayerId): Boolean = active().retainBackBufferFromKeyframe(playerId)
            override fun shouldContinueLoading(parameters: androidx.media3.exoplayer.LoadControl.Parameters): Boolean {
                // While paused on mobile data saver, cap speculative pre-buffering at 10 seconds.
                if (!parameters.playWhenReady && app.yomu.core.network.DataSaver.active && parameters.bufferedDurationUs >= 10_000_000L) {
                    return false
                }
                return active().shouldContinueLoading(parameters)
            }
            override fun shouldStartPlayback(parameters: androidx.media3.exoplayer.LoadControl.Parameters): Boolean = active().shouldStartPlayback(parameters)
        }
        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(createMediaSourceFactory(resolvingSource, cachedSource))
            .setLoadControl(loadControl)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(), true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        applyVideoTrackSelection()
        pendingVideoView?.get()?.let(::bindVideoView)
        player.addListener(listener)
        // An ExoPlayer cannot change its seek increments once built; the skip intervals are per book.
        seeking = object : ForwardingPlayer(player) {
            override fun getSeekBackIncrement() = settings.skipBackSec * 1000L
            override fun getSeekForwardIncrement() = settings.skipForwardSec * 1000L

            // Every manual seek goes through the session player: the screen, the notification, a headset and a car
            // kit all pass here, so the journal covers the same places however the jump was made.
            override fun seekTo(mediaItemIndex: Int, positionMs: Long) {
                recordSeek(mediaItemIndex, positionMs.coerceAtLeast(0))
                super.seekTo(mediaItemIndex, positionMs)
            }

            override fun seekTo(positionMs: Long) = seekTo(currentMediaItemIndex, positionMs)

            override fun seekBack() {
                seekReason = AudioHistory.BACK
                seekTo((currentPosition - seekBackIncrement).coerceAtLeast(0))
                seekReason = AudioHistory.SEEK
            }

            override fun seekForward() {
                val target = currentPosition + seekForwardIncrement
                seekReason = AudioHistory.FORWARD
                val limit = duration.takeIf { it > 0 } ?: durations[currentMediaItemIndex]
                seekTo(if (limit != null) target.coerceAtMost(limit) else target)
                seekReason = AudioHistory.SEEK
            }
        }
        session = MediaSession.Builder(this, seeking)
            .setCallback(callback)
            .setMediaButtonPreferences(skipButtons())
            .build()
        scope.launch {
            combine(appSettings.incognito.flow, appSettings.notifyPrivacy.flow) { hidden, hide -> hidden to hide }
                .collect { (hidden, hide) ->
                    val incognitoChanged = incognito != hidden
                    val privacyChanged = hideOnLockScreen != hide
                    updateIncognito(hidden)
                    hideOnLockScreen = hide
                    // Turning incognito or lock-screen privacy on/off during playback must update the shade right away.
                    if (incognitoChanged || privacyChanged) {
                        if (incognitoChanged) applyMetadata()
                        publish()
                    }
                }
        }
    }

    private fun updateIncognito(enabled: Boolean) {
        if (incognito == enabled) return
        privacyGeneration++
        incognito = enabled
        listeningSince = if (!enabled && player.isPlaying) System.currentTimeMillis() else 0L
    }

    private suspend fun canPersistAudio(stamp: Long): Boolean =
        !appSettings.incognito.get() && !incognito && privacyGeneration == stamp

    // Rewind/forward instead of previous/next in the notification: chapters of an audiobook are long.
    private fun skipButtons(): ImmutableList<CommandButton> {
        val back = CommandButton.Builder(
            when (settings.skipBackSec) {
                5 -> CommandButton.ICON_SKIP_BACK_5
                15 -> CommandButton.ICON_SKIP_BACK_15
                30 -> CommandButton.ICON_SKIP_BACK_30
                else -> CommandButton.ICON_SKIP_BACK_10
            },
        )
            .setDisplayName(getString(R.string.audio_back_n, settings.skipBackSec))
            .setPlayerCommand(Player.COMMAND_SEEK_BACK)
            .setSlots(CommandButton.SLOT_BACK)
            .build()
        val forward = CommandButton.Builder(
            when (settings.skipForwardSec) {
                10 -> CommandButton.ICON_SKIP_FORWARD_10
                15 -> CommandButton.ICON_SKIP_FORWARD_15
                60 -> CommandButton.ICON_SKIP_FORWARD
                else -> CommandButton.ICON_SKIP_FORWARD_30
            },
        )
            .setDisplayName(getString(R.string.audio_forward_n, settings.skipForwardSec))
            .setPlayerCommand(Player.COMMAND_SEEK_FORWARD)
            .setSlots(CommandButton.SLOT_FORWARD)
            .build()
        val speedBtn = CommandButton.Builder(CommandButton.ICON_PLAYBACK_SPEED)
            .setDisplayName(String.format(java.util.Locale.US, "%.2gx", settings.speed))
            .setSessionCommand(SessionCommand(CMD_CYCLE_SPEED, Bundle.EMPTY))
            .setSlots(CommandButton.SLOT_OVERFLOW)
            .build()
        val bookmarkBtn = CommandButton.Builder(CommandButton.ICON_BOOKMARK_UNFILLED)
            .setDisplayName(getString(R.string.audio_bookmarks_short))
            .setSessionCommand(SessionCommand(CMD_QUICK_BOOKMARK, Bundle.EMPTY))
            .setSlots(CommandButton.SLOT_OVERFLOW)
            .build()
        return ImmutableList.of(back, forward, speedBtn, bookmarkBtn)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: android.content.Intent?) {
        // Swiping the app away while paused ends the session; while playing, the book keeps playing.
        if (!player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        savePosition(blocking = false, pushRemoteNow = true)
        // A paused session may be reclaimed at any time. Keep a resumable snapshot.
        if (book != null) publishWidget(stopping = true)
        endListening()
        scope.cancel()
        protectedKeys = emptySet()
        if (activeService?.get() === this) {
            activeService = null
            pendingVideoView = null
            videoSize.value = 0 to 0
            firstFrameRendered.value = false
            availableVideoHeights.value = emptyList()
            currentTrackIsYouTube.value = false
        }
        boundVideoView?.get()?.let { if (::player.isInitialized) player.clearVideoTextureView(it) }
        boundVideoView = null
        session?.release()
        session = null
        if (::player.isInitialized) player.release()
        super.onDestroy()
    }

    /** Routes video and HLS items through [resolvingSource] directly, keeping them out of the 256 MB audio cache. */
    private fun createMediaSourceFactory(
        resolvingSource: ResolvingDataSource.Factory,
        cachedSource: androidx.media3.datasource.DataSource.Factory,
    ): MediaSource.Factory {
        val defaultPolicy = DefaultLoadErrorHandlingPolicy(LOAD_RETRIES)
        val defaultFactory = DefaultMediaSourceFactory(cachedSource).setLoadErrorHandlingPolicy(defaultPolicy)
        val progressiveFactory = ProgressiveMediaSource.Factory(resolvingSource).setLoadErrorHandlingPolicy(defaultPolicy)
        val hlsFactory = HlsMediaSource.Factory(resolvingSource).setLoadErrorHandlingPolicy(defaultPolicy)
        return object : MediaSource.Factory {
            override fun setDrmSessionManagerProvider(drmSessionManagerProvider: DrmSessionManagerProvider): MediaSource.Factory {
                defaultFactory.setDrmSessionManagerProvider(drmSessionManagerProvider)
                progressiveFactory.setDrmSessionManagerProvider(drmSessionManagerProvider)
                hlsFactory.setDrmSessionManagerProvider(drmSessionManagerProvider)
                return this
            }

            override fun setLoadErrorHandlingPolicy(loadErrorHandlingPolicy: LoadErrorHandlingPolicy): MediaSource.Factory {
                defaultFactory.setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
                progressiveFactory.setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
                hlsFactory.setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
                return this
            }

            override fun getSupportedTypes(): IntArray = defaultFactory.supportedTypes

            override fun createMediaSource(mediaItem: MediaItem): MediaSource {
                val extras = mediaItem.requestMetadata.extras
                val videoUrl = extras?.getString(EXTRA_VIDEO_URL)
                if (!videoUrl.isNullOrBlank()) {
                    val videoItem = mediaItem.buildUpon()
                        .setUri(videoUrl)
                        .setMimeType(MimeTypes.VIDEO_MP4)
                        .setCustomCacheKey("video:$videoUrl")
                        .build()
                    // Keep the audio child inside SimpleCache so seeking/replaying audio never re-downloads it.
                    val audioCacheKey = extras.getString(EXTRA_AUDIO_CACHE_KEY)
                    val audioItem = if (audioCacheKey != null) {
                        mediaItem.buildUpon().setCustomCacheKey(audioCacheKey).build()
                    } else {
                        mediaItem
                    }
                    return MergingMediaSource(
                        progressiveFactory.createMediaSource(videoItem),
                        defaultFactory.createMediaSource(audioItem),
                    )
                }
                if (extras?.getBoolean(EXTRA_IS_HLS, false) == true) {
                    return hlsFactory.createMediaSource(mediaItem)
                }
                if (extras?.getBoolean(EXTRA_IS_VIDEO, false) == true) {
                    return progressiveFactory.createMediaSource(mediaItem)
                }
                return defaultFactory.createMediaSource(mediaItem)
            }
        }
    }

    private fun bindVideoView(view: TextureView) {
        if (!::player.isInitialized) return
        if (boundVideoView?.get() !== view) {
            firstFrameRendered.value = false
            boundVideoView = WeakReference(view)
        }
        player.setVideoTextureView(view)
        applyVideoTrackSelection()
    }

    private fun unbindVideoView(view: TextureView) {
        if (boundVideoView?.get() !== view) return
        boundVideoView = null
        firstFrameRendered.value = false
        if (::player.isInitialized) {
            player.clearVideoTextureView(view)
            applyVideoTrackSelection()
        }
    }

    private fun applyVideoTrackSelection() {
        if (!::player.isInitialized) return
        val active = videoModeEnabled.value && boundVideoView?.get() != null
        val builder = player.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, !active)
        val maxHeight = videoMaxHeight.value
        if (active && maxHeight > 0) {
            builder.setMaxVideoSize(Int.MAX_VALUE, maxHeight)
        } else {
            builder.clearVideoSizeConstraints()
        }
        player.trackSelectionParameters = builder.build()
    }

    private fun cyclePlaybackSpeed() {
        val steps = floatArrayOf(1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
        val cur = settings.speed
        val next = steps.firstOrNull { it > cur + 0.05f } ?: steps.first()
        settings = settings.copy(speed = next)
        player.setPlaybackSpeed(next)
        saveSettings()
        session?.setMediaButtonPreferences(skipButtons())
        publish()
    }

    override fun onStartCommand(intent: android.content.Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (::player.isInitialized && intent != null && (action == AudioWidgetContract.ACTION_TOGGLE ||
                action == AudioWidgetContract.ACTION_SPEED || action == AudioWidgetContract.ACTION_BACK || action == AudioWidgetContract.ACTION_FORWARD)
        ) {
            val gen = generation
            scope.launch {
                AudioWidgetContract.awaitReady()
                if (gen != generation || !AudioWidgetContract.canExposePlayback()) return@launch
                val saved = withContext(Dispatchers.IO) {
                    if (AudioWidgetContract.isWidgetCommand(applicationContext, intent)) {
                        AudioWidgetContract.read(applicationContext)
                    } else null
                } ?: return@launch
                if (gen != generation || !AudioWidgetContract.canExposePlayback()) return@launch
                if (player.mediaItemCount == 0) {
                    if (loadJob?.isActive == true) return@launch
                    load(saved.bookId, play = action == AudioWidgetContract.ACTION_TOGGLE, widgetAction = action)
                } else if (book?.id == saved.bookId) {
                    when (action) {
                        AudioWidgetContract.ACTION_TOGGLE -> if (player.playWhenReady) player.pause() else {
                            if (player.playbackState == Player.STATE_IDLE) player.prepare()
                            if (player.playbackState == Player.STATE_ENDED) player.seekToDefaultPosition()
                            player.play()
                        }
                        AudioWidgetContract.ACTION_SPEED -> cyclePlaybackSpeed()
                        AudioWidgetContract.ACTION_BACK -> {
                            seeking.seekBack()
                            if (!player.isPlaying) savePosition(blocking = false)
                        }
                        AudioWidgetContract.ACTION_FORWARD -> {
                            seeking.seekForward()
                            if (!player.isPlaying) savePosition(blocking = false)
                        }
                    }
                }
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    // ---------------------------------------------------------------- loading

    private fun load(bookId: Long, play: Boolean, widgetAction: String? = null) {
        if (book?.id == bookId && player.mediaItemCount > 0) {
            val currentBook = book
            val currentTracks = tracks
            if (!player.isPlaying && !incognito && currentBook != null && currentTracks.isNotEmpty()) {
                val gen = generation
                val localTrack = player.currentMediaItemIndex.coerceIn(0, currentTracks.lastIndex)
                val localPos = player.currentPosition.coerceAtLeast(0L)
                resumeSyncJob?.cancel()
                resumeSyncJob = scope.launch {
                    val (startIndex, position) = resolveAbsStartPosition(currentBook, currentTracks, localTrack, localPos)
                    if (gen != generation || book?.id != bookId || player.mediaItemCount == 0) return@launch
                    if (startIndex != localTrack || kotlin.math.abs(position - localPos) > 1_000L) {
                        player.seekTo(startIndex, position)
                    }
                    if (play) player.play()
                    currentTrackIsYouTube.value = isYouTube(player.currentMediaItemIndex)
                    resolveAhead()
                }
                return
            }
            if (play) player.play()
            currentTrackIsYouTube.value = isYouTube(player.currentMediaItemIndex)
            resolveAhead()
            return
        }
        resumeSyncJob?.cancel()
        savePosition(blocking = false)
        endListening()
        loadJob?.cancel()
        retryJob?.cancel()
        generation++
        streamVersion++
        loadJob = scope.launch {
            updateIncognito(withContext(Dispatchers.IO) { appSettings.incognito.get() })
            publish(error = null, loading = bookId)
            runCatching {
                val b = withContext(Dispatchers.IO) { books.getBook(bookId) } ?: error("Book $bookId not found")
                val list = store.tracks(b).ifEmpty { throw app.yomu.core.common.AppError.FileMissing(b.uri) }
                val origin = withContext(Dispatchers.IO) { store.origin(b) }
                val saved = withContext(Dispatchers.IO) { books.getProgress(bookId) }
                // The rewind setting belongs to the book and must be known before the restored position is computed.
                settings = AudioSettings.of(b.readerSettingsJson)
                val start = saved?.chapter?.coerceIn(0, list.lastIndex) ?: 0
                // Coming back after a while: repeat the last seconds heard, like after a pause.
                val pausedMs = b.lastReadAt?.let { System.currentTimeMillis() - it } ?: 0
                // A widget skip is relative to the paused position, not a resume.
                val rewind = if (widgetAction != null && !play) 0L else
                    rewindAfter(pausedMs, settings.rewindMode, settings.rewindSeconds)
                val localPos = ((saved?.let(AudioPositions::positionMs) ?: 0L) - rewind).coerceAtLeast(0)
                val (startIndex, position) = resolveAbsStartPosition(b, list, start, localPos)
                book = b
                tracks = list
                nav = AudioPositions.navigation(list)
                val hasYouTube = origin == AudioOrigin.YOUTUBE && list.any { AudiobookManifest.youtubeId(it.uri) != null }
                currentTrackIsYouTube.value = hasYouTube && isYouTube(startIndex)
                firstFrameRendered.value = false
                videoSize.value = 0 to 0
                availableVideoHeights.value = emptyList()
                recent = withContext(Dispatchers.IO) { historyStore.read(b.id) }
                durations.clear()
                list.forEachIndexed { i, t -> if (t.durationMs > 0) durations[i] = t.durationMs }
                // A paused player has no timeline yet. Reuse only the matching track's measured length.
                if (!incognito && startIndex !in durations) {
                    val cached = withContext(Dispatchers.IO) { AudioWidgetContract.read(applicationContext) }
                    if (cached?.bookId == b.id && cached.trackIndex == startIndex &&
                        cached.trackTitle == list[startIndex].title && cached.durationMs > 0
                    ) durations[startIndex] = cached.durationMs
                }
                resolved.clear()
                resolvedStreams.clear()
                resolvingVersion.clear()
                retriedAt.clear()
                expiresAt.clear()
                pausedAt = 0
                networkRetries = 0
                var startError: Throwable? = null
                val first = try {
                    resolve(list[startIndex], fresh = false)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    startError = e
                    null
                }
                first?.let { accept(startIndex, it) }
                val items = list.mapIndexed { i, t -> item(b, i, t, if (i == startIndex) first else null) }
                val needsNetwork = list.any { t ->
                    val scheme = Uri.parse(AudiobookStore.playableUri(t)).scheme
                    scheme != "file" && scheme != "content"
                }
                if (widgetAction != null && (incognito || !AudioWidgetContract.canExposePlayback())) {
                    publish()
                    return@launch
                }
                player.setWakeMode(if (needsNetwork) C.WAKE_MODE_NETWORK else C.WAKE_MODE_LOCAL)
                player.setMediaItems(items, startIndex, position)
                refreshProtectedKeys()
                session?.setMediaButtonPreferences(skipButtons())
                player.setPlaybackParameters(PlaybackParameters(settings.speed))
                skipSilence = settings.skipSilence
                player.skipSilenceEnabled = skipSilence
                applyGain()
                applyVideoTrackSelection()
                if (startError != null) {
                    // Do not prepare a raw unresolved "youtube:" URI (causes duplicate PlaybackException).
                    publish(error = startError.message ?: "YouTube")
                    return@launch
                }
                // Defer player.prepare() when opening paused so ExoPlayer does not eagerly download megabytes before Play.
                if (play) {
                    player.prepare()
                    player.playWhenReady = true
                } else {
                    player.playWhenReady = false
                    when (widgetAction) {
                        AudioWidgetContract.ACTION_SPEED -> cyclePlaybackSpeed()
                        AudioWidgetContract.ACTION_BACK -> {
                            seeking.seekBack()
                            savePosition(blocking = false)
                        }
                        AudioWidgetContract.ACTION_FORWARD -> {
                            seeking.seekForward()
                            savePosition(blocking = false)
                        }
                    }
                }
                if (b.status == ReadingStatus.NEW && !incognito) {
                    val stamp = privacyGeneration
                    withContext(Dispatchers.IO) {
                        if (canPersistAudio(stamp)) books.setStatus(listOf(b.id), ReadingStatus.READING)
                    }
                }
                sessionActivity.intent(this@AudioPlaybackService, b.id)?.let { session?.setSessionActivity(it) }
            }.onFailure {
                if (it is kotlinx.coroutines.CancellationException) throw it
                Timber.w(it, "Audiobook load failed")
                // Do not leave the previous book's playlist playing after a failed switch.
                // Session extras are reset below, so keeping stale MediaItems would expose a
                // different book from the one represented by the service state.
                player.stop()
                player.clearMediaItems()
                book = null
                tracks = emptyList()
                nav = emptyList()
                durations.clear()
                resolved.clear()
                resolvedStreams.clear()
                resolvingVersion.clear()
                retriedAt.clear()
                expiresAt.clear()
                currentTrackIsYouTube.value = false
                firstFrameRendered.value = false
                videoSize.value = 0 to 0
                availableVideoHeights.value = emptyList()
                publish(error = it.message ?: it.javaClass.simpleName)
                return@launch
            }
            publish()
            resolveAhead()
        }
    }

    /** A playable address for a YouTube track (null for other tracks, which play their own address). */
    private data class Resolved(
        val url: String,
        val mimeType: String?,
        val expiresAt: Long,
        val videoUrl: String? = null,
        val isHls: Boolean = false,
        val isVideo: Boolean = false,
        val videoHeight: Int? = null,
    ) {
        fun sameStreamSource(other: Resolved?): Boolean = other != null &&
            url == other.url &&
            mimeType == other.mimeType &&
            videoUrl == other.videoUrl &&
            isHls == other.isHls &&
            isVideo == other.isVideo
    }

    private suspend fun resolve(track: AudioTrack, fresh: Boolean): Resolved? {
        if (AudiobookStore.playableUri(track) != track.uri) return null
        val id = AudiobookManifest.youtubeId(track.uri) ?: return null
        val wantVideo = videoModeEnabled.value && !app.yomu.core.network.DataSaver.active
        val s = store.youtube.stream(id, progressive = false, fresh = fresh, preferVideo = wantVideo)
        s.headers.takeIf { it.isNotEmpty() }?.let { hdrs ->
            synchronized(streamHeadersLock) {
                streamHeaders[s.url] = hdrs
                s.videoUrl?.let { vUrl -> streamHeaders[vUrl] = hdrs }
            }
            lastYouTubeHeaders = hdrs
        }
        return Resolved(
            url = s.url,
            mimeType = if (s.isHls) MimeTypes.APPLICATION_M3U8 else s.mimeType,
            expiresAt = YouTubeClient.expiresAt(s.url),
            videoUrl = s.videoUrl,
            isHls = s.isHls,
            isVideo = s.hasVideo,
            videoHeight = s.videoHeight,
        )
    }

    /** Records a stream of track [index] of the current load. */
    private fun accept(index: Int, r: Resolved) {
        resolved += index
        resolvedStreams[index] = r
        expiresAt[index] = r.expiresAt
        resolvedNetworkEpoch[index] = networkEpoch
    }

    /** A YouTube track without an address yet, or whose address has expired, is about to, or predates a network switch. */
    private fun needsStream(i: Int): Boolean {
        if (!isYouTube(i)) return false
        if (i !in resolved) return true
        if (resolvedNetworkEpoch[i] != networkEpoch) return true
        val expires = expiresAt[i] ?: 0
        return expires > 0 && expires < System.currentTimeMillis() + EXPIRY_MARGIN_MS
    }

    private fun handleNetworkChanged() {
        networkEpoch++
        // IP-bound YouTube stream URLs become 403 on a new IP/VPN; mark non-current tracks stale immediately
        // and let active playback re-resolve seamlessly if the current connection drops.
        val current = if (::player.isInitialized) player.currentMediaItemIndex else -1
        resolved.removeAll { it != current }
        resolvedStreams.keys.removeAll { it != current }
        expiresAt.keys.removeAll { it != current }
        if (current >= 0 && isYouTube(current) && ::player.isInitialized &&
            (player.playbackState == Player.STATE_IDLE || player.playerError != null)
        ) {
            retriedAt.remove(current)
            resolveAhead(fresh = true)
        }
    }

    private fun retryCurrent() {
        if (!::player.isInitialized || book == null || tracks.isEmpty()) return
        val index = player.currentMediaItemIndex.coerceIn(0, tracks.lastIndex)
        retryJob?.cancel()
        networkRetries = 0
        retriedAt.remove(index)
        publish(error = null)
        if (isYouTube(index) && (needsStream(index) || player.playbackState == Player.STATE_IDLE || player.playerError != null)) {
            resolved.remove(index)
            resolvedStreams.remove(index)
            resolvingVersion.remove(index)
            player.playWhenReady = true
            resolveTrack(index = index, fresh = true)
            return
        }
        player.prepare()
        player.play()
    }

    private var cachedCoverPath: String? = null
    private var cachedCoverUri: Uri? = null

    private fun resolveCoverUri(coverPath: String?): Uri? {
        if (coverPath == null) {
            cachedCoverPath = null
            cachedCoverUri = null
            return null
        }
        if (coverPath == cachedCoverPath) return cachedCoverUri
        val uri = File(coverPath).takeIf { it.isFile }?.let { file ->
            runCatching {
                androidx.core.content.FileProvider.getUriForFile(this, "${packageName}.files", file)
            }.getOrElse { Uri.fromFile(file) }
        }
        cachedCoverPath = coverPath
        cachedCoverUri = uri
        return uri
    }

    /**
     * What the system may show about a track. Incognito replaces the title, the chapter, the author, the book and the
     * artwork with a generic label: the media notification, the lock screen, a car kit and Bluetooth all read this.
     */
    private fun metadata(b: Book, index: Int, t: AudioTrack): MediaMetadata {
        val builder = MediaMetadata.Builder()
            .setTrackNumber(index + 1)
            .setTotalTrackCount(tracks.size.takeIf { it > 0 })
            .setMediaType(MediaMetadata.MEDIA_TYPE_AUDIO_BOOK_CHAPTER)
        return if (IncognitoPolicy.persists(PersistenceEvent.MEDIA_METADATA, incognito)) {
            val overrides = settings.metadata
            val narrator = overrides.narrator?.takeIf { it.isNotBlank() }
            val authorOrNarrator = narrator ?: b.authorsText.ifBlank { null }
            // Compact media notifications often drop albumTitle; include the book title alongside author/narrator.
            val displayArtist = listOfNotNull(
                b.title.takeIf { it.isNotBlank() && it != t.title },
                authorOrNarrator,
            ).joinToString(" · ").ifBlank { null }
            val coverUri = resolveCoverUri(b.coverPath)
            builder.setTitle(t.title)
                .setArtist(displayArtist)
                .setAlbumArtist(authorOrNarrator)
                .setAlbumTitle(b.title)
                .setArtworkUri(coverUri)
            // A series and a description the reader corrected are what a car kit and a lock screen should show;
            // the language stays in the book's settings (Media3 has no metadata field for it).
            overrides.series?.takeIf { it.isNotBlank() }?.let { builder.setGenre(it) }
            overrides.description?.takeIf { it.isNotBlank() }?.let { builder.setDescription(it.take(MAX_METADATA_DESCRIPTION)) }
            val trackDur = t.durationMs.takeIf { it > 0L } ?: durations[index]
            if (trackDur != null && trackDur > 0L) builder.setDurationMs(trackDur)
            builder.build()
        } else {
            builder.setTitle(getString(app.yomu.data.R.string.notif_private_title))
                .setArtist(getString(app.yomu.data.R.string.notif_private_text))
                .build()
        }
    }

    private fun item(b: Book, index: Int, t: AudioTrack, stream: Resolved?): MediaItem {
        val streamVariant = stream?.let { s ->
            val itag = Uri.parse(s.url).getQueryParameter("itag")
            val subtype = s.mimeType?.substringAfter('/')?.substringBefore(';')
            listOfNotNull(itag?.takeIf { it.isNotBlank() }, subtype?.takeIf { it.isNotBlank() })
                .joinToString(":")
                .ifEmpty { "default" }
        }
        val extras = stream?.let { s ->
            Bundle().apply {
                s.videoUrl?.let { putString(EXTRA_VIDEO_URL, it) }
                AudiobookManifest.youtubeId(t.uri)?.let {
                    putString(EXTRA_AUDIO_CACHE_KEY, "yt-audio:$it:${streamVariant ?: "default"}")
                }
                putBoolean(EXTRA_IS_HLS, s.isHls)
                putBoolean(EXTRA_IS_VIDEO, s.isVideo)
                s.videoHeight?.let { putInt(EXTRA_VIDEO_HEIGHT, it) }
            }
        }
        val requestMetadata = MediaItem.RequestMetadata.Builder().apply {
            if (extras != null) setExtras(extras)
        }.build()
        val cacheBypassKey = stream?.let { s ->
            when {
                s.videoUrl != null -> "video:${s.videoUrl}"
                s.isHls -> "hls:${s.url}"
                s.isVideo -> "video:${s.url}"
                AudiobookManifest.youtubeId(t.uri) != null -> "yt:${t.uri}:${streamVariant ?: "default"}"
                else -> null
            }
        }
        return MediaItem.Builder()
            .setMediaId("${b.id}/$index")
            // Not yet resolved YouTube tracks keep their "youtube:" address until just before they play.
            // Downloaded copies play from the device.
            .setUri(stream?.url ?: AudiobookStore.playableUri(t))
            .setMimeType(stream?.mimeType)
            .setCustomCacheKey(cacheBypassKey)
            .setRequestMetadata(requestMetadata)
            .setMediaMetadata(metadata(b, index, t))
            .build()
    }

    /**
     * Rewrites the metadata of the loaded playlist in place (URI and stream stay as they are). Called when incognito
     * is turned on or off while a book is loaded, so the shade and the lock screen do not keep the other state.
     */
    private fun applyMetadata() {
        val b = book ?: return
        if (tracks.isEmpty()) return
        val count = minOf(player.mediaItemCount, tracks.size)
        if (count <= 0) return
        val current = player.currentMediaItemIndex
        val position = player.currentPosition
        val updatedItems = ArrayList<MediaItem>(count)
        for (i in 0 until count) {
            val resolvedStream = resolvedStreams[i]
            updatedItems += if (resolvedStream != null) {
                item(b, i, tracks[i], resolvedStream)
            } else {
                player.getMediaItemAt(i).buildUpon().setMediaMetadata(metadata(b, i, tracks[i])).build()
            }
        }
        player.replaceMediaItems(0, count, updatedItems)
        if (current in 0 until player.mediaItemCount) player.seekTo(current, position)
        refreshProtectedKeys()
    }

    /** Resolves the current YouTube track (when the user jumped to it or its address expired) and optionally the next one. */
    private fun resolveAhead(fresh: Boolean = false) {
        val current = player.currentMediaItemIndex
        val preloadNext = player.playWhenReady && (!app.yomu.core.network.DataSaver.active || nearTrackEnd())
        val targets = if (preloadNext) listOf(current, current + 1) else listOf(current)
        targets.filter {
            it !in resolvingVersion && (needsStream(it) || fresh && it == current && isYouTube(it))
        }.forEach { i ->
            resolveTrack(index = i, fresh = fresh && i == current)
        }
    }

    private fun nearTrackEnd(): Boolean {
        val d = player.duration
        return d > 0 && d - player.currentPosition <= 60_000L
    }

    private fun resolveTrack(
        index: Int,
        fresh: Boolean,
        previousStream: Resolved? = null,
        onApplied: (() -> Unit)? = null,
    ) {
        val b = book ?: return
        val gen = generation
        val ver = streamVersion
        resolvingVersion[index] = ver
        val track = tracks[index]
        scope.launch {
            val result = try {
                Result.success(resolve(track, fresh))
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
            if (gen != generation || resolvingVersion[index] != ver) return@launch
            resolvingVersion.remove(index)
            result.onSuccess { stream ->
                if (stream == null || index >= player.mediaItemCount) return@onSuccess
                accept(index, stream)
                if (!stream.sameStreamSource(previousStream)) {
                    val isCurrent = player.currentMediaItemIndex == index
                    val position = player.currentPosition.coerceAtLeast(0L)
                    val wasPlaying = player.playWhenReady
                    player.replaceMediaItem(index, item(b, index, track, stream))
                    refreshProtectedKeys()
                    if (isCurrent) {
                        player.seekTo(index, position)
                        if (wasPlaying) {
                            player.prepare()
                            player.playWhenReady = true
                        }
                    }
                }
                onApplied?.invoke()
            }.onFailure { e ->
                if (player.currentMediaItemIndex != index) return@onFailure
                if (e is java.io.IOException && e !is app.yomu.data.audio.YouTubeException) {
                    retryLater { resolveAhead(fresh) }
                } else {
                    publish(error = e.message ?: "YouTube")
                }
            }
        }
    }

    private fun updateVideoMode(enabled: Boolean, maxHeight: Int) {
        val modeChanged = videoModeEnabled.value != enabled
        videoModeEnabled.value = enabled
        videoMaxHeight.value = maxHeight.coerceAtLeast(0)
        if (!enabled) firstFrameRendered.value = false
        applyVideoTrackSelection()
        if (!modeChanged) return
        if (book == null) return
        val index = player.currentMediaItemIndex
        if (!isYouTube(index)) return
        resolved.remove(index)
        val prevStream = resolvedStreams.remove(index)
        if (isYouTube(index + 1)) {
            resolved.remove(index + 1)
            resolvedStreams.remove(index + 1)
            resolvingVersion.remove(index + 1)
        }
        streamVersion++
        resolveTrack(index = index, fresh = false, previousStream = prevStream) {
            resolveAhead()
        }
    }

    /** A YouTube track that streams (not one with a downloaded copy). */
    private fun isYouTube(i: Int) =
        i in tracks.indices && AudiobookManifest.youtubeId(tracks[i].uri) != null && AudiobookStore.playableUri(tracks[i]) == tracks[i].uri

    /**
     * Tries again after a network failure, waiting longer each time (2 s up to a minute), while the user still wants
     * to listen; a successful start resets the wait.
     */
    private fun retryLater(action: () -> Unit) {
        if (retryJob?.isActive == true) return
        val wait = networkBackoff(networkRetries++)
        publish(error = getString(R.string.audio_reconnecting))
        val gen = generation
        retryJob = scope.launch {
            delay(wait)
            if (gen == generation && book != null && player.playWhenReady) action()
        }
    }

    /**
     * Remembers a manual jump of the open book before it happens. Short moves and a repeat of the same swipe do not
     * fill the journal. Incognito seeks are excluded from the journal.
     */
    private fun recordSeek(toTrack: Int, toMs: Long) {
        if (incognito) return
        val b = book ?: return
        val fromTrack = player.currentMediaItemIndex
        val fromMs = player.currentPosition
        if (fromTrack == toTrack && kotlin.math.abs(toMs - fromMs) < MIN_JOURNAL_MS) return
        val event = AudioPositionEvent(fromTrack, fromMs, toTrack, toMs, seekReason, System.currentTimeMillis())
        recent = AudioHistory.append(recent, event)
        publish()
        val snapshot = recent
        val stamp = privacyGeneration
        scope.launch {
            historyWrites.withLock {
                if (canPersistAudio(stamp)) {
                    historyStore.write(b.id, snapshot) { !incognito && privacyGeneration == stamp }
                }
            }
        }
    }

    private fun clearHistory() {
        recent = emptyList()
        publish()
        val id = book?.id ?: return
        scope.launch { historyWrites.withLock { historyStore.clear(id) } }
    }

    private fun saveSettings() {
        val b = book ?: return
        val snapshot = settings.copy(speed = player.playbackParameters.speed, skipSilence = skipSilence)
        val bookId = b.id
        scope.launch(Dispatchers.IO) {
            settingsWriteLock.withLock {
                // Re-read the latest readerSettingsJson from Room so linkedEdition & offlinePlan saved by the UI are preserved.
                val latestJson = books.getBook(bookId)?.readerSettingsJson ?: b.readerSettingsJson
                val merged = snapshot.merge(latestJson)
                books.saveReaderSettings(bookId, merged)
                withContext(Dispatchers.Main) {
                    if (book?.id == bookId) book = book?.copy(readerSettingsJson = merged)
                }
            }
        }
    }

    // ---------------------------------------------------------------- state

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            if (events.containsAny(
                    Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_POSITION_DISCONTINUITY,
                    Player.EVENT_PLAY_WHEN_READY_CHANGED, Player.EVENT_PLAYBACK_STATE_CHANGED,
                    Player.EVENT_PLAYBACK_PARAMETERS_CHANGED, Player.EVENT_TIMELINE_CHANGED,
                )
            ) publishWidget()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                listeningSince = if (incognito) 0L else System.currentTimeMillis()
                startSaving()
            } else {
                endListening()
                savePosition(blocking = false, pushRemoteNow = true)
            }
        }

        override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
            refreshProtectedKeys()
            // "Stop" clears the playlist: save any paused seek before dropping the book state.
            if (timeline.isEmpty && book != null && loadJob?.isActive != true) {
                savePosition(blocking = false, pushRemoteNow = true)
                endListening()
                generation++
                streamVersion++
                retryJob?.cancel()
                book = null
                tracks = emptyList()
                nav = emptyList()
                resolved.clear()
                resolvedStreams.clear()
                resolvingVersion.clear()
                protectedKeys = emptySet()
                currentTrackIsYouTube.value = false
                firstFrameRendered.value = false
                videoSize.value = 0 to 0
                availableVideoHeights.value = emptyList()
                sleep(0)
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            refreshProtectedKeys()
            firstFrameRendered.value = false
            availableVideoHeights.value = emptyList()
            currentTrackIsYouTube.value = isYouTube(player.currentMediaItemIndex)
            savePosition(blocking = false, pushRemoteNow = true)
            applyGain()
            resolveAhead()
        }

        override fun onVideoSizeChanged(size: VideoSize) {
            val w = if (size.width > 0 && size.pixelWidthHeightRatio > 0f) {
                (size.width * size.pixelWidthHeightRatio).toInt()
            } else {
                size.width
            }
            videoSize.value = w to size.height
        }

        override fun onRenderedFirstFrame() {
            firstFrameRendered.value = true
        }

        override fun onTracksChanged(tracks: Tracks) {
            val heights = tracks.groups
                .asSequence()
                .filter { it.type == C.TRACK_TYPE_VIDEO }
                .flatMap { group ->
                    (0 until group.length).asSequence().mapNotNull { idx ->
                        group.getTrackFormat(idx).height.takeIf { it > 0 }
                    }
                }
                .distinct()
                .sortedDescending()
                .toList()
            val extras = player.currentMediaItem?.requestMetadata?.extras
            val fallback = extras
                ?.takeIf { !it.getBoolean(EXTRA_IS_HLS, false) }
                ?.getInt(EXTRA_VIDEO_HEIGHT, 0)
                ?.takeIf { it > 0 }
                ?: resolvedStreams[player.currentMediaItemIndex]?.takeIf { !it.isHls }?.videoHeight?.takeIf { it > 0 }
            availableVideoHeights.value = heights.ifEmpty { listOfNotNull(fallback) }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (!playWhenReady) {
                pausedAt = System.currentTimeMillis()
                return
            }
            val paused = pausedAt
            pausedAt = 0
            if (paused > 0) {
                val rewind = rewindAfter(System.currentTimeMillis() - paused, settings.rewindMode, settings.rewindSeconds)
                if (rewind > 0) {
                    // The automatic step goes through the session player like any other seek: it is journaled, and a
                    // sleep timer that was cancelled never rewinds because it does not resume playback.
                    seekReason = AudioHistory.RETURN
                    seeking.seekTo(player.currentMediaItemIndex, (player.currentPosition - rewind).coerceAtLeast(0))
                    seekReason = AudioHistory.SEEK
                }
            }
            if (player.playbackState == Player.STATE_IDLE) {
                player.prepare()
            }
            // Addresses expire after a few hours: a book paused overnight asks for a fresh one before it plays.
            resolveAhead()
        }

        override fun onPlaybackStateChanged(state: Int) {
            if (state == Player.STATE_READY) {
                val d = player.duration
                if (d > 0) durations[player.currentMediaItemIndex] = d
                if (networkRetries > 0 || lastError != null) {
                    networkRetries = 0
                    publish(error = null)
                }
            }
            if (state == Player.STATE_ENDED) {
                val b = book ?: return
                if (incognito) return
                val stamp = privacyGeneration
                val locator = AudioPositions.locator(tracks.lastIndex.coerceAtLeast(0), 0, 0, 1f, tracks.lastOrNull()?.title)
                val repo = books
                val totalDurationMs = tracks.indices.sumOf { (durations[it] ?: tracks[it].durationMs).coerceAtLeast(0L) }
                val sync = absSync
                enqueuePosition(b.id) {
                    if (!canPersistAudio(stamp)) return@enqueuePosition
                    repo.saveProgress(b.id, locator)
                    if (canPersistAudio(stamp)) repo.setStatus(listOf(b.id), ReadingStatus.FINISHED)
                }
                scheduleAbsPush(b.id, totalDurationMs, totalDurationMs, isFinished = true, stamp = stamp, sync = sync, canPersist = ::canPersistAudio)
            }
        }

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) = saveSettings()

        override fun onPlayerError(error: PlaybackException) {
            val index = player.currentMediaItemIndex
            if (index in resolvingVersion) return
            val httpStatus = (error.cause as? androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException)?.responseCode
            val now = System.currentTimeMillis()
            // Expired, IP-bound, or range-mismatched YouTube URLs (403/404/410/416) need a fresh InnerTube resolve.
            if (isYouTube(index) && (httpStatus in setOf(403, 404, 410, 416) ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE ||
                    needsStream(index))
            ) {
                if (now - (retriedAt[index] ?: 0) > RETRY_WINDOW_MS) {
                    retriedAt[index] = now
                    resolveAhead(fresh = true)
                    return
                }
            }
            // Transient network/server hiccups (tunnel, socket reset, 429/5xx): retry with backoff.
            if ((error.errorCode in NETWORK_ERRORS || httpStatus in setOf(429, 500, 502, 503, 504)) && book != null) {
                Timber.d(error, "Audiobook network error, retrying")
                retryLater {
                    if (isYouTube(index) && needsStream(index)) {
                        resolveAhead(fresh = true)
                    } else {
                        player.prepare()
                    }
                }
                return
            }
            // Any other YouTube playback error: ask for a fresh stream once per retry window before surfacing error.
            if (isYouTube(index) && now - (retriedAt[index] ?: 0) > RETRY_WINDOW_MS) {
                retriedAt[index] = now
                resolveAhead(fresh = true)
                return
            }
            Timber.w(error, "Audiobook playback error")
            publish(error = error.localizedMessage ?: error.errorCodeName)
        }
    }

    private fun startSaving() {
        if (saveJob?.isActive == true) return
        saveJob = scope.launch {
            while (isActive && player.isPlaying) {
                delay(SAVE_EVERY_MS)
                publishWidget()
                savePosition(blocking = false)
            }
        }
    }

    private fun savePosition(blocking: Boolean, pushRemoteNow: Boolean = false) {
        val b = book ?: return
        // Incognito: the listening position is kept only for this session (the player still remembers it in memory).
        if (incognito) return
        if (player.mediaItemCount == 0 || player.playbackState == Player.STATE_ENDED) return
        val index = player.currentMediaItemIndex.coerceIn(tracks.indices.takeIf { !it.isEmpty() } ?: return)
        val position = player.currentPosition.coerceAtLeast(0)
        val duration = player.duration.takeIf { it > 0 } ?: durations[index] ?: 0
        if (duration > 0) durations[index] = duration
        val total = AudioPositions.total(tracks.indices.map { durations[it] ?: 0 }, index, position)
        val title = nav.getOrNull(AudioPositions.current(nav, index, position))?.title ?: tracks[index].title
        val locator = AudioPositions.locator(index, position, duration, total, title)
        val stamp = privacyGeneration
        val booksRepo = books
        val sync = absSync
        val bookPositionMs = cumulativePositionMs(tracks, durations, index, position)
        val bookDurationMs = tracks.indices.sumOf { (durations[it] ?: tracks[it].durationMs).coerceAtLeast(0L) }
        val now = System.currentTimeMillis()
        val absInterval = if (app.yomu.core.network.DataSaver.active) ABS_PUSH_SAVER_MS else ABS_PUSH_EVERY_MS
        val shouldPushAbs = pushRemoteNow || (now - lastAbsPushAt >= absInterval)
        if (shouldPushAbs) lastAbsPushAt = now
        enqueuePosition(b.id) {
            if (canPersistAudio(stamp)) {
                booksRepo.saveProgress(b.id, locator)
            }
        }
        if (shouldPushAbs) {
            scheduleAbsPush(b.id, bookPositionMs, bookDurationMs, isFinished = false, stamp = stamp, sync = sync, canPersist = ::canPersistAudio)
        }
    }

    private suspend fun resolveAbsStartPosition(
        book: Book,
        list: List<AudioTrack>,
        localTrack: Int,
        localOffsetMs: Long,
    ): Pair<Int, Long> {
        if (incognito) return localTrack to localOffsetMs
        val localTotalMs = (0 until localTrack).sumOf { list[it].durationMs.coerceAtLeast(0L) } + localOffsetMs
        val totalDurMs = list.sumOf { it.durationMs.coerceAtLeast(0L) }
        val outcome = runCatching {
            kotlinx.coroutines.withTimeoutOrNull(ABS_OPEN_SYNC_TIMEOUT_MS) {
                absSync.syncBook(
                    bookId = book.id,
                    localPositionMs = localTotalMs,
                    localDurationMs = totalDurMs,
                    localUpdatedAtMs = book.lastReadAt ?: 0L,
                )
            }
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrNull()
        val pulled = outcome as? AbsSyncOutcome.Pulled ?: return localTrack to localOffsetMs
        var remaining = pulled.positionMs.coerceAtLeast(0L)
        list.forEachIndexed { i, track ->
            val dur = track.durationMs
            if (dur <= 0L || remaining < dur || i == list.lastIndex) return i to remaining
            remaining -= dur
        }
        return localTrack to localOffsetMs
    }

    private fun cumulativePositionMs(
        list: List<AudioTrack>,
        knownDurations: Map<Int, Long>,
        trackIndex: Int,
        trackPositionMs: Long,
    ): Long {
        var acc = 0L
        for (i in 0 until trackIndex.coerceIn(0, list.size)) {
            acc += (knownDurations[i] ?: list[i].durationMs).coerceAtLeast(0L)
        }
        return acc + trackPositionMs.coerceAtLeast(0L)
    }

    /** Listening time counts in the reading statistics like reading time. */
    private fun endListening() {
        val since = listeningSince
        val b = book
        listeningSince = 0
        if (since == 0L || b == null) return
        // Incognito: no reading history or statistics, like the text reader.
        if (incognito) return
        val duration = System.currentTimeMillis() - since
        if (duration < MIN_SESSION_MS) return
        val stamp = privacyGeneration
        val statsRepo = stats
        val bookId = b.id
        persistScope.launch(NonCancellable) {
            if (canPersistAudio(stamp)) runCatching { statsRepo.recordSession(bookId, since, duration, 0, 0) }
        }
    }

    /** Applies the track's ReplayGain (only when the reader turned it on) over the current sleep-fade volume. */
    private fun applyGain() {
        gainJob?.cancel()
        val index = player.currentMediaItemIndex
        val track = tracks.getOrNull(index)
        val bookId = book?.id
        if (!settings.gainEnabled || track == null || bookId == null) {
            gainFactor = 1f
            player.volume = sleepVolume
            return
        }
        val next = tracks.getOrNull(index + 1)
        gainJob = scope.launch {
            val gain = withContext(Dispatchers.IO) { runCatching { store.gain(track) }.getOrNull() }
            val target = gain?.let { AudioGain.factor(it.gainDb, it.peak) } ?: 1f
            val applied = rampGain(gainFactor, target, current = {
                book?.id == bookId && player.currentMediaItemIndex == index &&
                    tracks.getOrNull(index) == track && settings.gainEnabled
            }) { factor ->
                gainFactor = factor
                player.volume = (factor * sleepVolume).coerceIn(0f, 1f)
            }
            if (!applied) return@launch
            if (next != null) withContext(Dispatchers.IO) { runCatching { store.gain(next) } }
        }
    }

    // ---------------------------------------------------------------- sleep timer

    private fun sleep(minutes: Int) {
        sleepJob?.cancel()
        sleepVolume = 1f
        player.volume = gainFactor.coerceIn(0f, 1f)
        sleepAt = 0
        sleepDurationMs = 0L
        sleepChapter = false
        when {
            minutes > 0 -> {
                sleepDurationMs = minutes * 60_000L
                val deadlineRealtime = android.os.SystemClock.elapsedRealtime() + sleepDurationMs
                sleepAt = System.currentTimeMillis() + sleepDurationMs
                sleepJob = scope.launch {
                    val fadeStartRealtime = deadlineRealtime - SLEEP_FADE_MS
                    while (isActive) {
                        val remaining = fadeStartRealtime - android.os.SystemClock.elapsedRealtime()
                        if (remaining <= 0L) break
                        delay(minOf(remaining, 1_000L))
                    }
                    // Fade out instead of cutting off mid-sentence (clamp base volume so ReplayGain > 1 never stalls fade).
                    val steps = 20
                    for (i in 1..steps) {
                        sleepVolume = 1f - i.toFloat() / steps
                        player.volume = (sleepVolume * gainFactor.coerceIn(0f, 1f)).coerceIn(0f, 1f)
                        delay(SLEEP_FADE_MS / steps)
                    }
                    player.pause()
                    sleepVolume = 1f
                    player.volume = gainFactor.coerceIn(0f, 1f)
                    sleepAt = 0
                    sleepDurationMs = 0L
                    publish()
                }
            }
            minutes == SLEEP_END_OF_CHAPTER -> {
                sleepChapter = true
                val start = currentNav()
                sleepJob = scope.launch {
                    while (isActive) {
                        val remainingMs = (player.duration - player.currentPosition).takeIf { player.duration > 0L } ?: 2_000L
                        val pollMs = if (remainingMs <= 3_000L) 250L else 1_000L
                        delay(pollMs)
                        if (currentNav() > start || player.playbackState == Player.STATE_ENDED) {
                            player.pause()
                            sleepChapter = false
                            publish()
                            break
                        }
                    }
                }
            }
        }
        publish()
    }

    private fun currentNav() = AudioPositions.current(nav, player.currentMediaItemIndex, player.currentPosition)

    private fun publish(error: String? = null, loading: Long? = null) {
        lastError = error
        val syncSource = playbackSource(loading)
        session?.setSessionExtras(
            Bundle().apply {
                putLong(KEY_BOOK, loading ?: book?.id ?: -1)
                putLong(KEY_SLEEP_AT, sleepAt)
                putLong(KEY_SLEEP_DURATION, sleepDurationMs)
                putBoolean(KEY_SLEEP_CHAPTER, sleepChapter)
                putBoolean(KEY_SKIP_SILENCE, skipSilence)
                putString(KEY_SOURCE, syncSource.name)
                if (!incognito) putString(KEY_HISTORY, AudioHistory.encode(recent.takeLast(HISTORY_IN_EXTRAS)))
                error?.let { putString(KEY_ERROR, it) }
            },
        )
        if (loading == null || incognito) publishWidget()
    }

    @Volatile private var lastCachedSourceKey: String? = null
    @Volatile private var lastCachedSource: AudioPlaybackSource = AudioPlaybackSource.STREAMING
    private var sourceCheckJob: Job? = null

    /** Uses the stream cache only as a read-through aid; downloaded files still win over it. Never queries SimpleCache on Main. */
    private fun playbackSource(loading: Long? = null): AudioPlaybackSource {
        val track = tracks.getOrNull(player.currentMediaItemIndex) ?: return AudioPlaybackSource.LOCAL
        val playable = AudiobookStore.playableUri(track)
        if (playable != track.uri) return AudioPlaybackSource.DOWNLOADED
        val scheme = Uri.parse(playable).scheme
        if (scheme == "file" || scheme == "content") return AudioPlaybackSource.LOCAL
        // CacheDataSource keys remote media by the resolved stream URI. For sources such as
        // YouTube, `playable` remains the provider URI while the player holds the resolved URL.
        // Use the current media item URI so cached ranges are reported correctly.
        val cacheKey = player.currentMediaItem?.localConfiguration?.let { cfg ->
            cfg.customCacheKey ?: cfg.uri.toString()
        } ?: playable
        val cache = sharedStreamCache ?: return AudioPlaybackSource.STREAMING
        val cached = if (lastCachedSourceKey == cacheKey) lastCachedSource else AudioPlaybackSource.STREAMING
        if (sourceCheckJob?.isActive != true || lastCachedSourceKey != cacheKey) {
            sourceCheckJob?.cancel()
            val expectedLoading = loading
            sourceCheckJob = scope.launch {
                val hasCachedRange = withContext(Dispatchers.IO) {
                    runCatching { cache.getCachedSpans(cacheKey).isNotEmpty() }.getOrDefault(false)
                }
                val resolved = if (hasCachedRange) AudioPlaybackSource.CACHED else AudioPlaybackSource.STREAMING
                if (lastCachedSourceKey != cacheKey || lastCachedSource != resolved) {
                    lastCachedSourceKey = cacheKey
                    lastCachedSource = resolved
                    session?.setSessionExtras(
                        Bundle().apply {
                            putLong(KEY_BOOK, expectedLoading ?: book?.id ?: -1)
                            putLong(KEY_SLEEP_AT, sleepAt)
                            putLong(KEY_SLEEP_DURATION, sleepDurationMs)
                            putBoolean(KEY_SLEEP_CHAPTER, sleepChapter)
                            putBoolean(KEY_SKIP_SILENCE, skipSilence)
                            putString(KEY_SOURCE, resolved.name)
                            if (!incognito) putString(KEY_HISTORY, AudioHistory.encode(recent.takeLast(HISTORY_IN_EXTRAS)))
                            lastError?.let { putString(KEY_ERROR, it) }
                        },
                    )
                }
            }
        }
        return cached
    }

    private fun protectedCacheKeys(): Set<String> {
        if (!::player.isInitialized) return emptySet()
        val keys = HashSet<String>(4)
        val currentIdx = player.currentMediaItemIndex
        for (idx in listOf(currentIdx, currentIdx + 1)) {
            if (idx in 0 until player.mediaItemCount) {
                val cfg = player.getMediaItemAt(idx).localConfiguration ?: continue
                cfg.customCacheKey?.let(keys::add)
                keys.add(cfg.uri.toString())
            }
        }
        return keys
    }

    /** Keeps the transport widget current without redrawing it on every position tick. */
    private fun publishWidget(stopping: Boolean = false) {
        val b = book
        val isIncognito = incognito
        val snapshot = if (!isIncognito && b != null && tracks.isNotEmpty() && ::player.isInitialized && player.mediaItemCount > 0) {
            val index = player.currentMediaItemIndex
            AudioWidgetState(
                bookId = b.id,
                bookTitle = b.title,
                trackTitle = tracks.getOrNull(index)?.title.orEmpty(),
                trackIndex = index,
                backSeconds = settings.skipBackSec,
                forwardSeconds = settings.skipForwardSec,
                playing = !stopping && player.playWhenReady && player.playbackState != Player.STATE_ENDED,
                positionMs = player.currentPosition.coerceAtLeast(0),
                durationMs = player.duration.takeIf { it > 0 } ?: durations[index] ?: 0,
                coverPath = b.coverPath,
                speed = player.playbackParameters.speed,
            )
        } else {
            null
        }
        // A loading event can precede a ready player by milliseconds. Never throttle
        // the first usable snapshot, paused seeks, or changes to transport controls.
        if (widgetPublished && snapshot == lastWidgetState) return
        widgetPublished = true
        lastWidgetState = snapshot
        val appCtx = applicationContext
        val gen = widgetGen.incrementAndGet()
        persistScope.launch {
            widgetLock.withLock {
                if (widgetGen.get() != gen) return@withLock
                if (snapshot == null) AudioWidgetContract.clear(appCtx) else AudioWidgetContract.save(appCtx, snapshot)
                appCtx.sendBroadcast(AudioWidgetContract.updateIntent(appCtx))
            }
        }
    }

    // ---------------------------------------------------------------- session

    private val callback = object : MediaSession.Callback {
        override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
            // Play/pause/skip stay available to the system UI, Bluetooth and other controllers; only Yomu's own
            // screens may load books, read bookmarks or change the player's settings.
            val own = controller.packageName == packageName
            val notifController = session.isMediaNotificationController(controller)
            val builder = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
            if (own || notifController) {
                builder.add(SessionCommand(CMD_CYCLE_SPEED, Bundle.EMPTY))
                    .add(SessionCommand(CMD_QUICK_BOOKMARK, Bundle.EMPTY))
            }
            if (own) {
                builder.add(SessionCommand(CMD_LOAD, Bundle.EMPTY))
                    .add(SessionCommand(CMD_SLEEP, Bundle.EMPTY))
                    .add(SessionCommand(CMD_SKIP, Bundle.EMPTY))
                    .add(SessionCommand(CMD_REWIND, Bundle.EMPTY))
                    .add(SessionCommand(CMD_METADATA, Bundle.EMPTY))
                    .add(SessionCommand(CMD_GAIN, Bundle.EMPTY))
                    .add(SessionCommand(CMD_SKIP_SILENCE, Bundle.EMPTY))
                    .add(SessionCommand(CMD_SKIP_INTERVALS, Bundle.EMPTY))
                    .add(SessionCommand(CMD_BOOKMARKS, Bundle.EMPTY))
                    .add(SessionCommand(CMD_HISTORY_CLEAR, Bundle.EMPTY))
                    .add(SessionCommand(CMD_VIDEO_MODE, Bundle.EMPTY))
                    .add(SessionCommand(CMD_RETRY, Bundle.EMPTY))
            }
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session).setAvailableSessionCommands(builder.build()).build()
        }

        override fun onCustomCommand(session: MediaSession, controller: MediaSession.ControllerInfo, customCommand: SessionCommand, args: Bundle): ListenableFuture<SessionResult> {
            val own = controller.packageName == packageName
            val notifAllowed = session.isMediaNotificationController(controller) &&
                customCommand.customAction in setOf(CMD_CYCLE_SPEED, CMD_QUICK_BOOKMARK)
            if (!own && !notifAllowed)
                return Futures.immediateFuture(SessionResult(androidx.media3.session.SessionError.ERROR_NOT_SUPPORTED))
            when (customCommand.customAction) {
                CMD_CYCLE_SPEED -> {
                    cyclePlaybackSpeed()
                }
                CMD_QUICK_BOOKMARK -> {
                    val b = book
                    if (b != null) {
                        val idx = player.currentMediaItemIndex.coerceIn(0, (tracks.size - 1).coerceAtLeast(0))
                        val pos = player.currentPosition.coerceAtLeast(0L)
                        val title = tracks.getOrNull(idx)?.title ?: b.title
                        val bm = Bookmark(
                            track = idx,
                            positionMs = pos,
                            note = title,
                            createdAt = System.currentTimeMillis(),
                        )
                        settings = settings.copy(
                            bookmarks = (settings.bookmarks + bm)
                                .sortedWith(compareBy({ it.track }, { it.positionMs }))
                                .takeLast(100),
                        )
                        saveSettings()
                        publish()
                    }
                }
                CMD_LOAD -> {
                    val id = args.getLong(KEY_BOOK, -1)
                    if (args.containsKey(KEY_VIDEO_ENABLED)) {
                        val nextEnabled = args.getBoolean(KEY_VIDEO_ENABLED, true)
                        if (book?.id == id && player.mediaItemCount > 0) {
                            updateVideoMode(nextEnabled, videoMaxHeight.value)
                        } else if (videoModeEnabled.value != nextEnabled) {
                            videoModeEnabled.value = nextEnabled
                            applyVideoTrackSelection()
                        }
                    }
                    load(id, args.getBoolean(KEY_PLAY, false))
                }
                CMD_SLEEP -> sleep(args.getInt(KEY_MINUTES, 0))
                // The screen's skip buttons use the same ForwardingPlayer the notification and a headset reach.
                CMD_SKIP -> if (args.getBoolean(KEY_FORWARD, false)) seeking.seekForward() else seeking.seekBack()
                CMD_REWIND -> {
                    val mode = args.getString(KEY_REWIND_MODE)
                        ?.let { name -> RewindMode.entries.firstOrNull { it.name.equals(name, ignoreCase = true) } }
                        ?: settings.rewindMode
                    settings = settings.copy(
                        rewindMode = mode,
                        rewindSeconds = args.getInt(KEY_REWIND_SECONDS, settings.rewindSeconds)
                            .coerceIn(AudioSettings.REWIND_MIN, AudioSettings.REWIND_MAX),
                    )
                    saveSettings()
                }
                CMD_METADATA -> {
                    settings = settings.copy(
                        metadata = AudioMetadata(
                            narrator = args.getString(KEY_NARRATOR)?.trim()?.takeIf { it.isNotEmpty() },
                            series = args.getString(KEY_SERIES)?.trim()?.takeIf { it.isNotEmpty() },
                            language = args.getString(KEY_LANGUAGE)?.trim()?.takeIf { it.isNotEmpty() },
                            description = args.getString(KEY_DESCRIPTION)?.trim()?.takeIf { it.isNotEmpty() },
                        ),
                    )
                    saveSettings()
                    // The shade, the lock screen and a car kit show the corrected card right away.
                    applyMetadata()
                    publish()
                }
                CMD_GAIN -> {
                    settings = settings.copy(gainEnabled = args.getBoolean(KEY_ENABLED, false))
                    applyGain()
                    saveSettings()
                    publish()
                }
                CMD_SKIP_SILENCE -> {
                    skipSilence = args.getBoolean(KEY_ENABLED, false)
                    player.skipSilenceEnabled = skipSilence
                    saveSettings()
                    publish()
                }
                CMD_SKIP_INTERVALS -> {
                    settings = settings.copy(
                        skipBackSec = args.getInt(KEY_SKIP_BACK).takeIf { it in AudioSettings.SKIP_BACK_OPTIONS } ?: settings.skipBackSec,
                        skipForwardSec = args.getInt(KEY_SKIP_FORWARD).takeIf { it in AudioSettings.SKIP_FORWARD_OPTIONS } ?: settings.skipForwardSec,
                    )
                    session?.setMediaButtonPreferences(skipButtons())
                    saveSettings()
                }
                CMD_BOOKMARKS -> {
                    settings = settings.copy(bookmarks = AudioSettings.decodeBookmarks(args.getString(KEY_BOOKMARKS)))
                    saveSettings()
                }
                CMD_HISTORY_CLEAR -> clearHistory()
                CMD_VIDEO_MODE -> updateVideoMode(
                    enabled = args.getBoolean(KEY_VIDEO_ENABLED, videoModeEnabled.value),
                    maxHeight = args.getInt(KEY_VIDEO_MAX_HEIGHT, videoMaxHeight.value),
                )
                CMD_RETRY -> retryCurrent()
                else -> return Futures.immediateFuture(SessionResult(androidx.media3.session.SessionError.ERROR_NOT_SUPPORTED))
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }
    }

    companion object {
        const val CMD_LOAD = "app.yomu.audio.LOAD"
        const val CMD_SLEEP = "app.yomu.audio.SLEEP"
        const val CMD_SKIP = "app.yomu.audio.SKIP"
        const val CMD_REWIND = "app.yomu.audio.REWIND"
        const val CMD_METADATA = "app.yomu.audio.METADATA"
        const val CMD_GAIN = "app.yomu.audio.GAIN"
        const val CMD_SKIP_SILENCE = "app.yomu.audio.SKIP_SILENCE"
        const val CMD_SKIP_INTERVALS = "app.yomu.audio.SKIP_INTERVALS"
        const val CMD_BOOKMARKS = "app.yomu.audio.BOOKMARKS"
        const val CMD_HISTORY_CLEAR = "app.yomu.audio.HISTORY_CLEAR"
        const val CMD_VIDEO_MODE = "app.yomu.audio.VIDEO_MODE"
        const val CMD_RETRY = "app.yomu.audio.RETRY"
        const val KEY_HISTORY = "history"
        const val KEY_SKIP_BACK = "skipBack"
        const val KEY_SKIP_FORWARD = "skipForward"
        const val KEY_FORWARD = "forward"
        const val KEY_REWIND_MODE = "rewindMode"
        const val KEY_REWIND_SECONDS = "rewindSeconds"
        const val KEY_NARRATOR = "narrator"
        const val KEY_SERIES = "series"
        const val KEY_LANGUAGE = "language"
        const val KEY_DESCRIPTION = "description"
        const val KEY_BOOKMARKS = "bookmarks"
        const val KEY_ENABLED = "enabled"
        const val KEY_SKIP_SILENCE = "skipSilence"
        const val KEY_BOOK = "book"
        const val KEY_PLAY = "play"
        const val KEY_MINUTES = "minutes"
        const val KEY_SLEEP_DURATION = "sleepDurationMs"
        const val KEY_SLEEP_AT = "sleepAt"
        const val KEY_SLEEP_CHAPTER = "sleepChapter"
        const val KEY_ERROR = "error"
        const val KEY_SOURCE = "source"
        const val KEY_VIDEO_ENABLED = "videoEnabled"
        const val KEY_VIDEO_MAX_HEIGHT = "videoMaxHeight"
        const val SLEEP_END_OF_CHAPTER = -1

        private const val EXTRA_VIDEO_URL = "videoUrl"
        private const val EXTRA_AUDIO_CACHE_KEY = "audioCacheKey"
        private const val EXTRA_IS_HLS = "isHls"
        private const val EXTRA_IS_VIDEO = "isVideo"
        private const val EXTRA_VIDEO_HEIGHT = "videoHeight"

        private var activeService: WeakReference<AudioPlaybackService>? = null
        private var pendingVideoView: WeakReference<TextureView>? = null
        private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

        val videoSize = MutableStateFlow(0 to 0)
        val firstFrameRendered = MutableStateFlow(false)
        val videoModeEnabled = MutableStateFlow(false)
        val videoMaxHeight = MutableStateFlow(0)
        val availableVideoHeights = MutableStateFlow<List<Int>>(emptyList())
        val currentTrackIsYouTube = MutableStateFlow(false)

        fun attachVideoView(view: TextureView) {
            runOnMain {
                pendingVideoView = WeakReference(view)
                activeService?.get()?.bindVideoView(view)
            }
        }

        fun detachVideoView(view: TextureView) {
            runOnMain {
                if (pendingVideoView?.get() === view) pendingVideoView = null
                activeService?.get()?.unbindVideoView(view)
            }
        }

        fun onNetworkChanged() {
            runOnMain { activeService?.get()?.handleNetworkChanged() }
        }

        private val pendingPositions = mutableMapOf<Long, Job>()
        private val pendingAbsPushes = ConcurrentHashMap<Long, PendingAbsPush>()
        private val absPushJobs = ConcurrentHashMap<Long, Job>()
        private val historyWrites = Mutex()
        private val widgetGen = java.util.concurrent.atomic.AtomicLong(0L)
        private val widgetLock = Mutex()

        private data class PendingAbsPush(
            val positionMs: Long,
            val durationMs: Long,
            val isFinished: Boolean,
            val stamp: Long,
            val canPersist: suspend (Long) -> Boolean,
        )

        /**
         * Conflated per-book remote progress pusher: keeps only the latest pending position so a slow or unreachable
         * Audiobookshelf server never delays local DB saves or queues up stale network requests.
         */
        private fun scheduleAbsPush(
            bookId: Long,
            positionMs: Long,
            durationMs: Long,
            isFinished: Boolean,
            stamp: Long,
            sync: AudiobookshelfSync,
            canPersist: suspend (Long) -> Boolean,
        ) {
            pendingAbsPushes[bookId] = PendingAbsPush(positionMs, durationMs, isFinished, stamp, canPersist)
            absPushJobs.compute(bookId) { _, existing ->
                if (existing?.isActive == true) {
                    existing
                } else {
                    persistScope.launch {
                        val selfJob = coroutineContext[Job]
                        try {
                            while (true) {
                                val next = pendingAbsPushes.remove(bookId) ?: break
                                if (!next.canPersist(next.stamp)) continue
                                runCatching {
                                    sync.pushProgress(bookId, next.positionMs, next.durationMs, isFinished = next.isFinished)
                                }.onFailure { Timber.w(it, "Audiobookshelf remote push") }
                            }
                        } finally {
                            if (selfJob != null) absPushJobs.remove(bookId, selfJob) else absPushJobs.remove(bookId)
                            // Re-kick if a new update arrived right as the loop exited.
                            if (pendingAbsPushes.containsKey(bookId)) {
                                pendingAbsPushes[bookId]?.let { retry ->
                                    scheduleAbsPush(bookId, retry.positionMs, retry.durationMs, retry.isFinished, retry.stamp, sync, retry.canPersist)
                                }
                            }
                        }
                    }
                }
            }
        }

        private fun isYouTubeMediaHost(host: String): Boolean =
            host == "googlevideo.com" || host.endsWith(".googlevideo.com")

        private fun enqueuePosition(bookId: Long, write: suspend () -> Unit) {
            synchronized(pendingPositions) {
                val previous = pendingPositions[bookId]
                val job = persistScope.launch {
                    previous?.join()
                    runCatching { write() }.onFailure { Timber.w(it, "Audio position") }
                }
                pendingPositions[bookId] = job
                job.invokeOnCompletion {
                    synchronized(pendingPositions) {
                        if (pendingPositions[bookId] === job) pendingPositions.remove(bookId)
                    }
                }
            }
        }

        private val persistScope = CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)

        @Volatile
        private var sharedStreamCache: SimpleCache? = null
        private val streamCacheLock = Any()

        private fun getOrCreateStreamCache(appContext: Context): SimpleCache {
            sharedStreamCache?.let { return it }
            return synchronized(streamCacheLock) {
                sharedStreamCache ?: SimpleCache(
                    File(appContext.cacheDir, STREAM_CACHE_DIR).also { it.mkdirs() },
                    LeastRecentlyUsedCacheEvictor(STREAM_CACHE_BYTES),
                    StandaloneDatabaseProvider(appContext),
                ).also { sharedStreamCache = it }
            }
        }

        fun clearInactiveStreamCache(appContext: Context, protectedKeys: Set<String> = emptySet()): Long {
            val cache = sharedStreamCache
            if (cache == null) {
                return synchronized(streamCacheLock) {
                    if (sharedStreamCache != null) return@synchronized 0L
                    val dir = File(appContext.cacheDir, STREAM_CACHE_DIR)
                    if (!dir.exists()) return@synchronized 0L
                    val freed = dir.walkBottomUp().filter { it.isFile }.sumOf { it.length() }
                    runCatching { dir.deleteRecursively() }
                    freed
                }
            }
            var freed = 0L
            runCatching {
                val keys = cache.keys.toList()
                for (key in keys) {
                    if (key in protectedKeys) continue
                    val spans = cache.getCachedSpans(key).toList()
                    for (span in spans) freed += span.length
                    cache.removeResource(key)
                }
            }.onFailure { Timber.w(it, "Clearing audio stream cache failed") }
            return freed
        }

        private fun runOnMain(block: () -> Unit) {
            if (Looper.myLooper() == Looper.getMainLooper()) block()
            else mainHandler.post(block)
        }
        private const val SAVE_EVERY_MS = 10_000L
        private const val ABS_PUSH_EVERY_MS = 60_000L
        private const val ABS_PUSH_SAVER_MS = 120_000L
        private const val MIN_JOURNAL_MS = 700L

        /** How many recent jumps travel in the session extras (the sheet reads the newest first). */
        const val HISTORY_IN_EXTRAS = 30
        private const val MIN_SESSION_MS = 15_000L
        private const val MAX_METADATA_DESCRIPTION = 4000
        private const val SLEEP_FADE_MS = 20_000L
        private const val RETRY_WINDOW_MS = 60_000L
        private const val EXPIRY_MARGIN_MS = 5 * 60_000L
        private const val MIN_BUFFER_MS = 60_000
        private const val MAX_BUFFER_MS = 180_000
        private const val BACK_BUFFER_MS = 30_000
        private const val SAVER_MIN_BUFFER_MS = 15_000
        private const val SAVER_MAX_BUFFER_MS = 45_000
        private const val SAVER_BACK_BUFFER_MS = 15_000
        private const val LOAD_RETRIES = 6
        private const val STREAM_CACHE_DIR = "audio-streams"
        private const val STREAM_CACHE_BYTES = 256L * 1024L * 1024L
        private val NETWORK_ERRORS = setOf(
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
            PlaybackException.ERROR_CODE_TIMEOUT,
        )

        /** Wait before network retry number [attempt] (from 0): 2, 4, 8, 16, 32 s, then a minute. */
        fun networkBackoff(attempt: Int): Long = (2_000L shl attempt.coerceIn(0, 5)).coerceAtMost(60_000L)

        /**
         * How far to step back when playback resumes after [pausedMs]. Adaptive repeats the last seconds heard; a
         * custom mode always steps the chosen number of seconds; off never moves. A blip shorter than
         * [PAUSE_BLIP_MS] (a focus loss, an incoming notification) does not count as a pause.
         */
        fun rewindAfter(
            pausedMs: Long,
            mode: RewindMode = RewindMode.ADAPTIVE,
            customSeconds: Int = AudioSettings.DEFAULT_REWIND_SECONDS,
        ): Long {
            if (pausedMs < PAUSE_BLIP_MS) return 0
            return when (mode) {
                RewindMode.OFF -> 0
                RewindMode.CUSTOM -> customSeconds.coerceIn(AudioSettings.REWIND_MIN, AudioSettings.REWIND_MAX) * 1000L
                RewindMode.ADAPTIVE -> when {
                    pausedMs < 60_000L -> 0
                    pausedMs < 10 * 60_000L -> 3_000
                    pausedMs < 60 * 60_000L -> 10_000
                    pausedMs < 24 * 60 * 60_000L -> 20_000
                    else -> 30_000
                }
            }
        }

        private const val PAUSE_BLIP_MS = 3_000L
        private const val ABS_OPEN_SYNC_TIMEOUT_MS = 3_000L
        const val CMD_CYCLE_SPEED = "app.yomu.audio.CYCLE_SPEED"
        const val CMD_QUICK_BOOKMARK = "app.yomu.audio.QUICK_BOOKMARK"
    }
}

/**
 * The default media notification with its lock-screen visibility set by the app's privacy settings. Metadata is
 * already generic in incognito; this covers "hide on the lock screen" without hiding the shade content in the normal
 * mode, which is exactly the notification contract.
 */
@OptIn(UnstableApi::class)
private class PrivateMediaNotificationProvider(
    private val delegate: MediaNotification.Provider,
    private val hideOnLockScreen: () -> Boolean,
) : MediaNotification.Provider {
    override fun createNotification(
        mediaSession: MediaSession,
        mediaButtons: ImmutableList<CommandButton>,
        actionFactory: MediaNotification.ActionFactory,
        onNotificationChangedCallback: MediaNotification.Provider.Callback,
    ): MediaNotification {
        val result = delegate.createNotification(mediaSession, mediaButtons, actionFactory, onNotificationChangedCallback)
        if (hideOnLockScreen()) result.notification.visibility = Notification.VISIBILITY_SECRET
        return result
    }

    override fun handleCustomCommand(session: MediaSession, action: String, args: Bundle): Boolean =
        delegate.handleCustomCommand(session, action, args)

    override fun getNotificationChannelInfo(): MediaNotification.Provider.NotificationChannelInfo =
        delegate.getNotificationChannelInfo()
}

/**
 * Splits unbounded progressive `googlevideo.com` requests into ~9 MB HTTP Range chunks, matching YouTube's
 * own mobile clients and avoiding YouTube's bandwidth throttling / mid-stream connection resets on long reads.
 */
@OptIn(UnstableApi::class)
private class YouTubeChunkedDataSource(
    private val upstream: androidx.media3.datasource.DataSource,
) : androidx.media3.datasource.DataSource {
    private var baseSpec: androidx.media3.datasource.DataSpec? = null
    private var chunked = false
    private var nextOffset = 0L
    private var remainingTotal = C.LENGTH_UNSET.toLong()
    private var opened = false

    override fun addTransferListener(transferListener: androidx.media3.datasource.TransferListener) {
        upstream.addTransferListener(transferListener)
    }

    override fun open(dataSpec: androidx.media3.datasource.DataSpec): Long {
        baseSpec = dataSpec
        val uri = dataSpec.uri
        val host = uri.host.orEmpty()
        val path = uri.path.orEmpty()
        val isProgressiveYt = (host == "googlevideo.com" || host.endsWith(".googlevideo.com")) &&
            !path.contains(".m3u8") && !path.contains("/hls_playlist/") &&
            dataSpec.length == C.LENGTH_UNSET.toLong()
        chunked = isProgressiveYt
        if (!chunked) {
            val len = upstream.open(dataSpec)
            opened = true
            return len
        }
        nextOffset = dataSpec.position
        val chunkSpec = dataSpec.buildUpon()
            .setPosition(nextOffset)
            .setLength(YOUTUBE_CHUNK_SIZE)
            .build()
        val len = upstream.open(chunkSpec)
        opened = true
        val contentRangeTotal = parseContentRangeTotal(upstream.responseHeaders)
        if (contentRangeTotal != null && contentRangeTotal > nextOffset) {
            remainingTotal = contentRangeTotal - nextOffset
            return remainingTotal
        }
        chunked = false
        return len
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        val read = upstream.read(buffer, offset, length)
        if (read != C.RESULT_END_OF_INPUT) {
            if (chunked) {
                nextOffset += read
                if (remainingTotal != C.LENGTH_UNSET.toLong()) remainingTotal = (remainingTotal - read).coerceAtLeast(0L)
            }
            return read
        }
        if (!chunked || remainingTotal <= 0L) return C.RESULT_END_OF_INPUT
        val spec = baseSpec ?: return C.RESULT_END_OF_INPUT
        upstream.close()
        opened = false
        val nextLen = minOf(YOUTUBE_CHUNK_SIZE, remainingTotal)
        val nextSpec = spec.buildUpon()
            .setPosition(nextOffset)
            .setLength(nextLen)
            .build()
        upstream.open(nextSpec)
        opened = true
        val nextRead = upstream.read(buffer, offset, length)
        if (nextRead > 0) {
            nextOffset += nextRead
            remainingTotal = (remainingTotal - nextRead).coerceAtLeast(0L)
        }
        return nextRead
    }

    override fun getUri(): Uri? = upstream.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() {
        if (opened) {
            opened = false
            upstream.close()
        }
        baseSpec = null
        chunked = false
    }

    private fun parseContentRangeTotal(headers: Map<String, List<String>>): Long? {
        val header = headers.entries.firstOrNull { it.key.equals("Content-Range", ignoreCase = true) }
            ?.value?.firstOrNull() ?: return null
        val slash = header.lastIndexOf('/')
        if (slash < 0) return null
        return header.substring(slash + 1).trim().toLongOrNull()
    }

    private companion object {
        const val YOUTUBE_CHUNK_SIZE = 9L * 1024L * 1024L
    }
}
