package app.yomu.core.datastore

import kotlinx.serialization.Serializable

@Serializable
data class SourceAppearance(
    val expanded: Boolean = false,
    val logo: Boolean = true,
    val language: Boolean = true,
    val version: Boolean = true,
    val repository: Boolean = true,
    val grouped: Boolean = true,
    val descending: Boolean = false,
)

@Serializable
data class SourceViews(
    val screens: Map<Int, SourceAppearance> = emptyMap(),
    val startTab: Int = 0,
    val shortcuts: List<Int> = emptyList(),
) {
    fun appearance(screen: Int) = screens[screen] ?: SourceAppearance(expanded = screen == WIZARD)
    fun shortcutOrder() = (shortcuts + (0..4)).filter { it in 0..4 }.distinct()

    companion object {
        const val WIZARD = 3
    }
}
