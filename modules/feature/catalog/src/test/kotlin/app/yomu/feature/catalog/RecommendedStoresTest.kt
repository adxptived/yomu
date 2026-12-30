package app.yomu.feature.catalog

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RecommendedStoresTest {
    private val keiyoushi = RECOMMENDED_STORES.first { it.name == "Keiyoushi" }
    private val lnReader = RECOMMENDED_STORES.first { it.name == "LNReader" }

    @Test
    fun `an added repository is recognised in any address form`() {
        assertTrue(keiyoushi.matches("https://raw.githubusercontent.com/keiyoushi/extensions/repo/index.min.json"))
        assertTrue(keiyoushi.matches("https://raw.githubusercontent.com/keiyoushi/extensions/repo"))
        assertTrue(keiyoushi.matches("https://github.com/Keiyoushi/Extensions"))
        assertTrue(keiyoushi.matches("https://cdn.jsdelivr.net/gh/keiyoushi/extensions@repo/index.min.json"))
    }

    @Test
    fun `lnreader recommended repository matches raw github and jsdelivr forms`() {
        assertTrue(lnReader.kind == RecommendedStoreKind.LNREADER)
        assertTrue(lnReader.matches("https://raw.githubusercontent.com/LNReader/lnreader-plugins/plugins/v3.0.0/.dist/plugins.min.json"))
        assertTrue(lnReader.matches("https://github.com/lnreader/lnreader-plugins"))
        assertTrue(lnReader.matches("https://cdn.jsdelivr.net/gh/LNReader/lnreader-plugins@plugins/v3.0.0/.dist/plugins.min.json"))
        assertFalse(lnReader.matches("https://raw.githubusercontent.com/someone/lnreader-plugins/main/plugins.min.json"))
    }

    @Test
    fun `other repositories do not match`() {
        assertFalse(keiyoushi.matches("https://raw.githubusercontent.com/keiyoushi/extensions-fork/repo"))
        assertFalse(keiyoushi.matches("https://raw.githubusercontent.com/notkeiyoushi/extensions/repo"))
    }

    @Test
    fun `repoDisplayName resolves known stores, github owner-repo, and host fallback`() {
        assertEquals("LNReader", repoDisplayName("https://raw.githubusercontent.com/LNReader/lnreader-plugins/plugins/v3.0.0/.dist/plugins.min.json"))
        assertEquals("Keiyoushi", repoDisplayName("https://raw.githubusercontent.com/keiyoushi/extensions/repo/index.json"))
        assertEquals("alice/my-novels", repoDisplayName("https://raw.githubusercontent.com/alice/my-novels/main/plugins.min.json"))
        assertEquals("novels.example.org", repoDisplayName("https://novels.example.org/plugins.min.json"))
        assertEquals("Custom Repo", repoDisplayName("https://novels.example.org/plugins.min.json", customName = "Custom Repo"))
    }
}
