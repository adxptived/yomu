package app.yomu

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import app.yomu.core.datastore.AppSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.koin.dsl.module

/** Each Robolectric application owns an isolated in-memory preferences store. */
class IsolatedSettingsApplication : YomuApp() {
    override fun onCreate() {
        // Warm up Robolectric native graphics on the main thread before any background thread
        // triggers lazy JNI FindClass("java/nio/FloatBuffer" / "ShortBuffer"), which aborts with SIGABRT (134).
        runCatching {
            java.nio.FloatBuffer.allocate(1)
            java.nio.ShortBuffer.allocate(1)
            val bmp = android.graphics.Bitmap.createBitmap(1, 1, android.graphics.Bitmap.Config.ARGB_8888)
            android.graphics.Canvas(bmp).drawColor(0)
            bmp.recycle()
        }
        super.onCreate()
    }

    override fun applicationModules() = super.applicationModules() + module {
        single { AppSettings(InMemoryPreferencesDataStore()) }
    }
}

private class InMemoryPreferencesDataStore : DataStore<Preferences> {
    private val mutex = Mutex()
    private val state = MutableStateFlow<Preferences>(emptyPreferences())
    override val data: Flow<Preferences> = state

    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
        mutex.withLock {
            val updated = transform(state.value.toPreferences()).toPreferences()
            state.value = updated
            updated
        }
}
