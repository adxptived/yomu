package app.yomu

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.yomu.core.datastore.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.koin.dsl.module

/** Each Robolectric application owns a store in its own data directory. */
class IsolatedSettingsApplication : YomuApp() {
    private val settingsScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    override fun applicationModules() = super.applicationModules() + module {
        single {
            AppSettings(PreferenceDataStoreFactory.create(scope = settingsScope) {
                filesDir.resolve("datastore/settings.preferences_pb")
            })
        }
    }

    override fun onTerminate() {
        settingsScope.cancel()
        super.onTerminate()
    }
}
