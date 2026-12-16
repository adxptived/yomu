package app.yomu.feature.audio

import android.content.Context
import android.os.Bundle
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.session.MediaController
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class AudioControllerStopTest {
    @Test
    fun stopSuppressesStalePlayingRefreshWithinGraceWindowAndRecoversWhenCleared() {
        val context = mockk<Context>(relaxed = true)
        var nowMs = 1_000L
        val controller = AudioController(context) { nowMs }

        var playing = true
        var mediaCount = 2
        val extras = mockk<Bundle>(relaxed = true) {
            every { getLong(AudioPlaybackService.KEY_BOOK, -1) } returns 42L
            every { getLong(AudioPlaybackService.KEY_SLEEP_AT, 0) } returns 0L
            every { getBoolean(AudioPlaybackService.KEY_SLEEP_CHAPTER, false) } returns false
            every { getBoolean(AudioPlaybackService.KEY_SKIP_SILENCE, false) } returns false
            every { getString(AudioPlaybackService.KEY_SOURCE) } returns AudioPlaybackSource.LOCAL.name
        }
        val meta = MediaMetadata.Builder()
            .setAlbumTitle("Test Audiobook")
            .setTitle("Chapter 1")
            .build()
        val mc = mockk<MediaController>(relaxed = true) {
            every { isConnected } returns true
            every { mediaItemCount } answers { mediaCount }
            every { sessionExtras } returns extras
            every { mediaMetadata } returns meta
            every { playbackParameters } returns PlaybackParameters(1f)
            every { isPlaying } answers { playing }
            every { playWhenReady } answers { playing }
            every { currentPosition } returns 12_000L
            every { duration } returns 60_000L
        }

        AudioController::class.java.getDeclaredField("controller").apply {
            isAccessible = true
            set(controller, mc)
        }

        controller.refresh()
        assertEquals(42L, controller.state.value?.bookId)

        // Swiping away calls stop(): clears state immediately and issues pause/stop/clearMediaItems.
        controller.stop()
        assertNull(controller.state.value)
        verify { mc.pause() }
        verify { mc.stop() }
        verify { mc.clearMediaItems() }

        // Stale Media3 callbacks still reporting playing=true inside the grace window must not resurrect the bar.
        nowMs = 1_200L
        controller.refresh()
        assertNull(controller.state.value)

        nowMs = 2_400L
        controller.refresh()
        assertNull(controller.state.value)

        // Once the service clears its playlist (mediaItemCount == 0), stopping resets cleanly so future playback works.
        mediaCount = 0
        playing = false
        controller.refresh()
        assertNull(controller.state.value)

        mediaCount = 2
        playing = true
        controller.refresh()
        assertNotNull(controller.state.value)
        assertEquals(42L, controller.state.value?.bookId)
    }

    @Test
    fun stopGraceExpiresIfExternalPlaybackRemainsActivePastGraceWindow() {
        val context = mockk<Context>(relaxed = true)
        var nowMs = 5_000L
        val controller = AudioController(context) { nowMs }

        val extras = mockk<Bundle>(relaxed = true) {
            every { getLong(AudioPlaybackService.KEY_BOOK, -1) } returns 99L
            every { getString(AudioPlaybackService.KEY_SOURCE) } returns AudioPlaybackSource.LOCAL.name
        }
        val meta = MediaMetadata.Builder()
            .setAlbumTitle("Another Book")
            .setTitle("Part 1")
            .build()
        val mc = mockk<MediaController>(relaxed = true) {
            every { isConnected } returns true
            every { mediaItemCount } returns 1
            every { sessionExtras } returns extras
            every { mediaMetadata } returns meta
            every { playbackParameters } returns PlaybackParameters(1f)
            every { isPlaying } returns true
            every { playWhenReady } returns true
        }

        AudioController::class.java.getDeclaredField("controller").apply {
            isAccessible = true
            set(controller, mc)
        }

        controller.stop()
        assertNull(controller.state.value)

        nowMs = 6_600L
        controller.refresh()
        assertEquals(99L, controller.state.value?.bookId)
    }
}
