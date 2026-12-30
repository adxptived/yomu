package app.yomu.feature.audio

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.view.TextureView
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.suspendCancellableCoroutine

/** What the player is doing, for the player screen and the "now playing" bar. */
data class PlayerSnapshot(
    val bookId: Long,
    val bookTitle: String,
    val trackTitle: String,
    val artworkUri: String?,
    val isPlaying: Boolean,
    val isBuffering: Boolean,
    val playWhenReady: Boolean,
    val track: Int,
    val trackCount: Int,
    val positionMs: Long,
    val durationMs: Long,
    val speed: Float,
    val sleepAt: Long,
    val sleepEndOfChapter: Boolean,
    val skipSilence: Boolean,
    val error: String?,
    /** The source used by the current track: local file, network, cache, or an offline copy. */
    val source: AudioPlaybackSource = AudioPlaybackSource.LOCAL,
    /** Recent manual jumps of this book, oldest first. */
    val history: List<AudioPositionEvent> = emptyList(),
    val sleepDurationMs: Long = 0L,
)

/** The app's connection to [AudioPlaybackService]. Created on first use; all calls on the main thread. */
class AudioController(
    private val context: Context,
    private val clockMs: () -> Long = android.os.SystemClock::elapsedRealtime,
) {
    private var future: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var stopping = false
    private var stoppingSinceMs = 0L
    private val _state = MutableStateFlow<PlayerSnapshot?>(null)

    /** Null while no book is loaded (or the service has stopped). */
    val state: StateFlow<PlayerSnapshot?> = _state.asStateFlow()

    val videoSize: StateFlow<Pair<Int, Int>> = AudioPlaybackService.videoSize.asStateFlow()
    val firstFrameRendered: StateFlow<Boolean> = AudioPlaybackService.firstFrameRendered.asStateFlow()
    val videoModeEnabled: StateFlow<Boolean> = AudioPlaybackService.videoModeEnabled.asStateFlow()
    val videoMaxHeight: StateFlow<Int> = AudioPlaybackService.videoMaxHeight.asStateFlow()
    val availableVideoHeights: StateFlow<List<Int>> = AudioPlaybackService.availableVideoHeights.asStateFlow()
    val currentTrackIsYouTube: StateFlow<Boolean> = AudioPlaybackService.currentTrackIsYouTube.asStateFlow()

    /** [state] without the moving position, for views that do not show it (they would recompose on every tick). */
    val nowPlaying: Flow<PlayerSnapshot?> = _state.map { it?.copy(positionMs = 0, durationMs = 0, isBuffering = false) }.distinctUntilChanged()

    /**
     * [state] with the live position, sampled once a second while a book is loaded: the progress line of the mini
     * player is worth one recomposition per second, nothing more.
     */
    val miniState: Flow<PlayerSnapshot?> = _state.flatMapLatest { s ->
        if (s == null) {
            flowOf(null)
        } else {
            flow {
                while (true) {
                    val p = controller?.takeIf { it.isConnected }
                    emit(
                        s.copy(
                            positionMs = p?.currentPosition?.coerceAtLeast(0) ?: s.positionMs,
                            durationMs = p?.duration?.takeIf { it > 0 } ?: s.durationMs,
                        ),
                    )
                    // Paused, the position only changes on seeks (a player event that restarts this flow).
                    if (!s.playWhenReady) break
                    delay(1_000)
                }
            }
        }
    }

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = refresh()
    }

    suspend fun connect(): MediaController {
        controller?.takeIf { it.isConnected }?.let { return it }
        val f = future ?: MediaController.Builder(context, SessionToken(context, ComponentName(context, AudioPlaybackService::class.java)))
            .setListener(object : MediaController.Listener {
                override fun onExtrasChanged(controller: MediaController, extras: Bundle) = refresh()
                override fun onDisconnected(controller: MediaController) {
                    this@AudioController.controller = null
                    future = null
                    stopping = false
                    stoppingSinceMs = 0L
                    _state.value = null
                }
            })
            .buildAsync().also { created ->
                future = created
                created.addListener({
                    runCatching { created.get() }.onSuccess { c ->
                        if (controller !== c) {
                            c.addListener(listener)
                            controller = c
                        }
                        refresh()
                    }.onFailure {
                        if (future === created) future = null
                        runCatching { MediaController.releaseFuture(created) }
                    }
                }, ContextCompat.getMainExecutor(context))
            }
        return suspendCancellableCoroutine { cont ->
            f.addListener({
                runCatching { f.get() }.onSuccess { c ->
                    if (cont.isActive) cont.resume(c)
                }.onFailure { err ->
                    if (future === f) future = null
                    runCatching { MediaController.releaseFuture(f) }
                    if (cont.isActive) cont.resumeWithException(err)
                }
            }, ContextCompat.getMainExecutor(context))
        }
    }

    /** Loads [bookId] into the player (keeping it if it is already there) and starts it when [play]. */
    suspend fun open(bookId: Long, play: Boolean, videoEnabled: Boolean? = null) {
        stopping = false
        stoppingSinceMs = 0L
        val c = connect()
        c.sendCustomCommand(
            SessionCommand(AudioPlaybackService.CMD_LOAD, Bundle.EMPTY),
            Bundle().apply {
                putLong(AudioPlaybackService.KEY_BOOK, bookId)
                putBoolean(AudioPlaybackService.KEY_PLAY, play)
                if (videoEnabled != null) putBoolean(AudioPlaybackService.KEY_VIDEO_ENABLED, videoEnabled)
            },
        )
    }

    fun attachVideoView(view: TextureView) = AudioPlaybackService.attachVideoView(view)

    fun detachVideoView(view: TextureView) = AudioPlaybackService.detachVideoView(view)

    fun setVideoMode(enabled: Boolean) {
        AudioPlaybackService.videoModeEnabled.value = enabled
        controller?.sendCustomCommand(
            SessionCommand(AudioPlaybackService.CMD_VIDEO_MODE, Bundle.EMPTY),
            Bundle().apply { putBoolean(AudioPlaybackService.KEY_VIDEO_ENABLED, enabled) },
        )
    }

    fun setVideoMaxHeight(maxHeight: Int) {
        val clamped = maxHeight.coerceAtLeast(0)
        AudioPlaybackService.videoMaxHeight.value = clamped
        controller?.sendCustomCommand(
            SessionCommand(AudioPlaybackService.CMD_VIDEO_MODE, Bundle.EMPTY),
            Bundle().apply { putInt(AudioPlaybackService.KEY_VIDEO_MAX_HEIGHT, clamped) },
        )
    }

    /** Minutes until pause; [AudioPlaybackService.SLEEP_END_OF_CHAPTER] for the end of the chapter, 0 cancels. */
    fun sleep(minutes: Int) {
        controller?.sendCustomCommand(
            SessionCommand(AudioPlaybackService.CMD_SLEEP, Bundle.EMPTY),
            Bundle().apply { putInt(AudioPlaybackService.KEY_MINUTES, minutes) },
        )
    }

    /** Shortens pauses in speech; kept per book like the speed. */
    fun setSkipSilence(enabled: Boolean) {
        controller?.sendCustomCommand(
            SessionCommand(AudioPlaybackService.CMD_SKIP_SILENCE, Bundle.EMPTY),
            Bundle().apply { putBoolean(AudioPlaybackService.KEY_ENABLED, enabled) },
        )
    }

    fun setSkipIntervals(backSec: Int, forwardSec: Int) {
        controller?.sendCustomCommand(
            SessionCommand(AudioPlaybackService.CMD_SKIP_INTERVALS, Bundle.EMPTY),
            Bundle().apply {
                putInt(AudioPlaybackService.KEY_SKIP_BACK, backSec)
                putInt(AudioPlaybackService.KEY_SKIP_FORWARD, forwardSec)
            },
        )
    }

    /** The screen's skip buttons: the service applies the per-book interval and journals the jump once. */
    fun skipBack() = sendSkip(forward = false)

    fun skipForward() = sendSkip(forward = true)

    private fun sendSkip(forward: Boolean) {
        controller?.sendCustomCommand(
            SessionCommand(AudioPlaybackService.CMD_SKIP, Bundle.EMPTY),
            Bundle().apply { putBoolean(AudioPlaybackService.KEY_FORWARD, forward) },
        )
    }

    /** Rewind on resume: off, adaptive or a fixed number of seconds; kept with the book's settings. */
    fun setRewind(mode: RewindMode, seconds: Int) {
        controller?.sendCustomCommand(
            SessionCommand(AudioPlaybackService.CMD_REWIND, Bundle.EMPTY),
            Bundle().apply {
                putString(AudioPlaybackService.KEY_REWIND_MODE, mode.name)
                putInt(AudioPlaybackService.KEY_REWIND_SECONDS, seconds)
            },
        )
    }

    /** Replaces the book's bookmarks; the service keeps them with the other per-book settings. */
    fun setBookmarks(list: List<Bookmark>) {
        controller?.sendCustomCommand(
            SessionCommand(AudioPlaybackService.CMD_BOOKMARKS, Bundle.EMPTY),
            Bundle().apply { putString(AudioPlaybackService.KEY_BOOKMARKS, AudioSettings.encodeBookmarks(list).toString()) },
        )
    }

    /** Corrections to the player card, the shade and the lock screen; the service applies them right away. */
    fun setMetadata(meta: AudioMetadata) {
        controller?.sendCustomCommand(
            SessionCommand(AudioPlaybackService.CMD_METADATA, Bundle.EMPTY),
            Bundle().apply {
                putString(AudioPlaybackService.KEY_NARRATOR, meta.narrator)
                putString(AudioPlaybackService.KEY_SERIES, meta.series)
                putString(AudioPlaybackService.KEY_LANGUAGE, meta.language)
                putString(AudioPlaybackService.KEY_DESCRIPTION, meta.description)
            },
        )
    }

    /** ReplayGain correction on or off; the service reads the tag of the current track. */
    fun setGain(enabled: Boolean) {
        controller?.sendCustomCommand(
            SessionCommand(AudioPlaybackService.CMD_GAIN, Bundle.EMPTY),
            Bundle().apply { putBoolean(AudioPlaybackService.KEY_ENABLED, enabled) },
        )
    }

    /** Forgets the jumps of the open book ("Clear history"). */
    fun clearHistory() {
        controller?.sendCustomCommand(SessionCommand(AudioPlaybackService.CMD_HISTORY_CLEAR, Bundle.EMPTY), Bundle.EMPTY)
    }

    /** Retries the current track, forcing a fresh YouTube stream resolve when idle or failed. */
    fun retryNow() {
        controller?.sendCustomCommand(SessionCommand(AudioPlaybackService.CMD_RETRY, Bundle.EMPTY), Bundle.EMPTY)
    }

    /** Ends playback; the position is saved by the service before the playlist is cleared. */
    fun stop() {
        stopping = true
        stoppingSinceMs = clockMs()
        _state.value = null
        val p = player() ?: return
        p.pause()
        p.stop()
        p.clearMediaItems()
    }

    fun player(): Player? = controller?.takeIf { it.isConnected }

    fun togglePlay() {
        val p = player() ?: return
        if (p.playbackState == Player.STATE_ENDED) p.seekTo(0, 0)
        if (p.playWhenReady) {
            p.pause()
        } else {
            if (p.playbackState == Player.STATE_IDLE) p.prepare()
            p.play()
        }
    }

    fun seekTo(positionMs: Long) {
        player()?.seekTo(positionMs.coerceAtLeast(0))
    }

    /** Position updates are not events: the screen calls this on its own clock. */
    fun refresh() {
        val c = controller?.takeIf { it.isConnected } ?: return
        val extras = c.sessionExtras
        val bookId = extras.getLong(AudioPlaybackService.KEY_BOOK, -1)
        if (bookId < 0 || c.mediaItemCount == 0) {
            stopping = false
            stoppingSinceMs = 0L
            _state.value = null
            return
        }
        if (stopping) {
            val elapsed = clockMs() - stoppingSinceMs
            if (elapsed >= STOP_GRACE_MS && (c.isPlaying || c.playWhenReady)) {
                stopping = false
                stoppingSinceMs = 0L
            } else {
                return
            }
        }
        val meta = c.mediaMetadata
        _state.value = PlayerSnapshot(
            bookId = bookId,
            bookTitle = meta.albumTitle?.toString().orEmpty(),
            trackTitle = meta.title?.toString().orEmpty(),
            artworkUri = meta.artworkUri?.toString(),
            isPlaying = c.isPlaying,
            isBuffering = c.playbackState == Player.STATE_BUFFERING,
            playWhenReady = c.playWhenReady,
            track = c.currentMediaItemIndex,
            trackCount = c.mediaItemCount,
            positionMs = c.currentPosition.coerceAtLeast(0),
            durationMs = c.duration.coerceAtLeast(0),
            speed = c.playbackParameters.speed,
            sleepDurationMs = extras.getLong(AudioPlaybackService.KEY_SLEEP_DURATION, 0L),
            sleepAt = extras.getLong(AudioPlaybackService.KEY_SLEEP_AT, 0),
            sleepEndOfChapter = extras.getBoolean(AudioPlaybackService.KEY_SLEEP_CHAPTER, false),
            skipSilence = extras.getBoolean(AudioPlaybackService.KEY_SKIP_SILENCE, false),
            error = extras.getString(AudioPlaybackService.KEY_ERROR) ?: c.playerError?.let { it.localizedMessage ?: it.errorCodeName },
            source = AudioPlaybackSource.parse(extras.getString(AudioPlaybackService.KEY_SOURCE)),
            history = AudioHistory.decode(extras.getString(AudioPlaybackService.KEY_HISTORY)),
        )
    }

    private companion object {
        private const val STOP_GRACE_MS = 1_500L
    }
}
