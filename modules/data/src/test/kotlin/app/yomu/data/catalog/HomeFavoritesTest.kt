package app.yomu.data.catalog

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeFavoritesTest {
    @Test
    fun threePanesReuseOneSubscriptionAndReceiveChanges() = runBlocking {
        val scope = CoroutineScope(coroutineContext + Job())
        try {
            withTimeout(5_000) {
                var subscriptions = 0
                val stopped = Channel<Unit>(Channel.CONFLATED)
                val titles = MutableStateFlow(listOf("Book"))
                val shared = titles.onStart { subscriptions++ }
                    .onCompletion { stopped.trySend(Unit) }
                    .shareHomeFavorites(scope)
                val panes = List(3) { Channel<List<String>>(Channel.UNLIMITED) }
                val collectors = panes.map { pane ->
                    launch { shared.collect { pane.send(it) } }.also {
                        assertEquals(listOf("Book"), pane.receive())
                    }
                }
                assertEquals(1, subscriptions)
                titles.value = listOf("Book", "Manga")
                panes.forEach { assertEquals(titles.value, it.receive()) }
                collectors.forEach { it.cancel() }
                stopped.receive()
                assertEquals(1, subscriptions)
            }
        } finally {
            scope.cancel()
        }
    }
}
