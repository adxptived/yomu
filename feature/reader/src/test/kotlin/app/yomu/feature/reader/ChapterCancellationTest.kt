package app.yomu.feature.reader

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChapterCancellationTest {
    @Test
    fun `cancelling in-flight chapter navigation rethrows CancellationException without emitting errors`() = runTest {
        val nav = ChapterNavigator(StandardTestDispatcher(testScheduler))
        val errors = mutableListOf<Throwable>()

        nav.navigate {
            runCatching {
                delay(10_000)
            }.onFailure { e ->
                if (e is CancellationException) throw e
                errors += e
            }
        }
        nav.navigate { /* supersede previous chapter open */ }
        advanceUntilIdle()

        assertEquals(emptyList<Throwable>(), errors)
        nav.dispose()
    }
}
