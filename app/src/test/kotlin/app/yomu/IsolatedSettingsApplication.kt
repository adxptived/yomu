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
