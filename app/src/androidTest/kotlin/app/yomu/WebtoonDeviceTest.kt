package app.yomu

import android.app.Presentation
import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.media.ImageReader
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import androidx.test.platform.app.InstrumentationRegistry
import app.yomu.data.book.PageSource
import app.yomu.domain.model.MangaDirection
import app.yomu.domain.reader.ImageSize
import app.yomu.feature.reader.manga.MangaController
import app.yomu.feature.reader.manga.MangaListener
import app.yomu.feature.reader.manga.MangaReaderView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class WebtoonDeviceTest {
    private class Owner : SavedStateRegistryOwner {
        override val lifecycle = LifecycleRegistry(this)
        private val state = SavedStateRegistryController.create(this)
        override val savedStateRegistry get() = state.savedStateRegistry
        init {
            state.performRestore(null)
            lifecycle.currentState = Lifecycle.State.RESUMED
        }
    }

    @Test fun nextTapReportsVisiblePage() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val image = File.createTempFile("webtoon", ".png", context.cacheDir)
        val bitmap = Bitmap.createBitmap(810, 1440, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(android.graphics.Color.BLUE)
        image.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        try {
            withContext(Dispatchers.Main) { checkPage(context, image) }
        } finally {
            image.delete()
        }
    }

    private suspend fun checkPage(context: Context, image: File) {
        val sink = ImageReader.newInstance(1080, 2376, PixelFormat.RGBA_8888, 2)
        sink.setOnImageAvailableListener({ it.acquireLatestImage()?.close() }, Handler(Looper.getMainLooper()))
        val display = context.getSystemService(DisplayManager::class.java).createVirtualDisplay(
            "Yomu webtoon", 1080, 2376, 420, sink.surface,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION or DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY,
        )
        val owner = Owner()
        val window = Presentation(context, display.display)
        val view = ComposeView(window.context)
        try {
            val controller = MangaController(object : PageSource {
                override val count = 20
                override fun name(index: Int) = "Page $index"
                override suspend fun file(index: Int) = image
                override suspend fun size(index: Int) = ImageSize(810, 1440)
                override fun close() = Unit
            })
            controller.page = 2
            controller.settings = controller.settings.copy(direction = MangaDirection.WEBTOON)
            var last = -1
            val listener = object : MangaListener {
                override fun onPageChanged(page: Int) { last = page }
            }
            window.window!!.decorView.setViewTreeLifecycleOwner(owner)
            window.window!!.decorView.setViewTreeSavedStateRegistryOwner(owner)
            view.setContent { MangaReaderView(controller, listener, false, false, false) }
            window.setContentView(view)
            window.show()
            withTimeout(8000) { while (last != 2 || view.width == 0) delay(25) }
            delay(450)
            // Direct events to this private view, even if another app owns the foreground.
            val down = SystemClock.uptimeMillis()
            for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, view.width * 0.9f, view.height * 0.5f, 0)
                try { view.dispatchTouchEvent(event) } finally { event.recycle() }
                delay(50)
            }
            delay(500)
            controller.awaitIdle()
            assertEquals(3, last)
            assertEquals(3, controller.page)
        } finally {
            owner.lifecycle.currentState = Lifecycle.State.DESTROYED
            view.disposeComposition()
            window.dismiss()
            display.release()
            sink.close()
        }
    }
}
