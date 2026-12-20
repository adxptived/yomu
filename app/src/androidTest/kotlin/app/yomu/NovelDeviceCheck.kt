package app.yomu

import android.app.Presentation
import android.content.Context
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.media.ImageReader
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import app.yomu.core.common.UiState
import app.yomu.core.database.YomuDatabase
import app.yomu.core.datastore.AppSettings
import app.yomu.data.catalog.CatalogRepository
import app.yomu.data.repository.AnnotationRepositoryImpl
import app.yomu.data.repository.BookRepositoryImpl
import app.yomu.feature.reader.ReaderArgs
import app.yomu.feature.reader.ReaderContent
import app.yomu.feature.reader.ReaderViewModel
import app.yomu.feature.reader.epub.EpubWebView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.koin.core.context.GlobalContext

/** Render only the fixture in an app-owned virtual display. No screen capture or input injection. */
internal suspend fun exerciseNovel(
    context: Context,
    db: YomuDatabase,
    repo: CatalogRepository,
    settings: AppSettings,
    chapter: Long,
) = withContext(Dispatchers.Main) {
    val koin = GlobalContext.get()
    val sink = ImageReader.newInstance(1080, 2000, PixelFormat.RGBA_8888, 2)
    sink.setOnImageAvailableListener({ it.acquireLatestImage()?.close() }, Handler(Looper.getMainLooper()))
    val display = context.getSystemService(DisplayManager::class.java).createVirtualDisplay(
        "Yomu test chapter", 1080, 2000, 420, sink.surface,
        DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION or DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY,
    )
    suspend fun read(wait: Long, advance: Boolean): Int = withTimeout(20_000) {
        val store = ViewModelStore()
        val window = Presentation(context, display.display)
        val vm = ViewModelProvider(store, object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = ReaderViewModel(
                ReaderArgs(chapterId = chapter), context, BookRepositoryImpl(context, db, koin.get()),
                AnnotationRepositoryImpl(db), koin.get(), koin.get(), settings, repo,
                koin.get(), koin.get(), koin.get(), koin.get(), koin.get(), koin.get(), SavedStateHandle(),
            ) as T
        })[ReaderViewModel::class.java]
        try {
            val state = vm.content.first { it !is UiState.Loading }
            if (state is UiState.Error) throw state.error
            val controller = ((state as UiState.Data).value as ReaderContent.Text).controller
            val view = EpubWebView(window.context)
            window.setContentView(view)
            window.show()
            try {
                controller.attach(view)
                vm.onWebViewAttached(controller)
                vm.textReady.first { it }
                while (controller.progress.total == 0) delay(20)
                val start = controller.progress.offset
                if (advance) {
                    controller.goToPage(8)
                    while (controller.progress.offset <= start) delay(20)
                }
                delay(wait)
                val offset = controller.progress.offset
                Log.i("YomuAudit", "novel wait=$wait start=$start offset=$offset total=${controller.progress.total}")
                vm.onPause()
                offset
            } finally { controller.detach(view) }
        } finally {
            window.dismiss()
            store.clear()
        }
    }
    try {
        for (wait in listOf(100L, 1200L)) {
            repo.saveProgress(chapter, 0, false)
            val saved = read(wait, true)
            assertTrue(saved > 0)
            withTimeout(5000) { while (db.catalog().chapter(chapter)!!.lastPageRead != saved) delay(25) }
            assertEquals(saved, read(150, false))
        }
        val previous = db.catalog().chapter(chapter)!!.lastPageRead
        settings.textSettings.update { it.copy(fontSizePercent = 140) }
        val changed = read(200, false)
        assertTrue(changed > 0 && changed <= previous)
        delay(300)
        repo.saveProgress(chapter, Int.MAX_VALUE, false)
        assertEquals(0, read(200, false))
    } finally {
        display.release()
        sink.close()
    }
}
