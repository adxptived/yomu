package app.yomu.feature.catalog

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.yomu.core.common.ScreenErrors
import app.yomu.data.catalog.CatalogRepository
import app.yomu.data.catalog.HistoryEntry
import app.yomu.data.download.DownloadRepository
import app.yomu.data.work.UpdateWorker
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Lightweight ViewModel for Activity → Updates.
 * Avoids spinning up [CatalogHomeViewModel] (sources, favorites, library tabs, history, extensions)
 * just to display the updates feed.
 */
class UpdatesViewModel(
    private val context: Context,
    private val catalog: CatalogRepository,
    private val downloads: DownloadRepository,
) : ViewModel() {
    private val _events = Channel<CatalogEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    val updatesLoaded: StateFlow<List<HistoryEntry>?> = catalog.observeUpdates()
        .map<List<HistoryEntry>, List<HistoryEntry>?> { it }
        .stateIn(viewModelScope, SharingStarted.Lazily, null)

    fun checkUpdates() {
        UpdateWorker.runNow(context)
        _events.trySend(CatalogEvent.Message(R.string.catalog_updates_started))
    }

    fun setChaptersRead(ids: Collection<Long>, read: Boolean) = viewModelScope.launch(ScreenErrors) {
        if (ids.isNotEmpty()) catalog.setRead(ids, read)
    }

    fun downloadChapters(ids: Collection<Long>) = viewModelScope.launch(ScreenErrors) {
        val chapters = ids.mapNotNull { catalog.chapter(it) }
        chapters.groupBy { it.entryId }.forEach { (entryId, list) -> downloads.enqueueChapters(entryId, list.map { it.id }) }
    }
}
