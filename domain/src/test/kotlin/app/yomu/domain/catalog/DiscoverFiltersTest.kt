package app.yomu.domain.catalog

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DiscoverFiltersTest {
    @Test fun `include expands BL and GL synonyms`() {
        assertTrue(DiscoverFilters(include = setOf("Yaoi")).accepts(setOf("Boys' Love")))
        assertFalse(DiscoverFilters(include = setOf("Yaoi")).accepts(setOf("Fantasy")))
    }

    @Test fun `adult tags are hidden by default`() {
        assertFalse(DiscoverFilters().accepts(setOf("Action", "18+")))
        assertTrue(DiscoverFilters(hideAdult = false).accepts(setOf("Action", "18+")))
    }
}
