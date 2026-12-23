package app.yomu.feature.catalog

import android.os.Bundle
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.core.os.bundleOf
import androidx.fragment.compose.AndroidFragment
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.preference.DialogPreference
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceGroup
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.EmptyState
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.GlassTopBarBackground
import app.yomu.core.ui.components.SkeletonList
import app.yomu.core.ui.components.aboveNavBar
import app.yomu.core.ui.components.glassTopBarColors
import app.yomu.data.source.SourceManager
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import app.yomu.data.source.tachiyomi.TachiyomiSource
import eu.kanade.tachiyomi.source.ConfigurableSource
import eu.kanade.tachiyomi.source.preferenceKey
import org.koin.compose.koinInject
import org.koin.core.context.GlobalContext
import timber.log.Timber
import app.yomu.core.ui.R as CoreR

/** Settings of a Mihon/Tachiyomi source (its own androidx.preference screen, as in Mihon). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SourceSettingsScreen(sourceId: Long, onBack: () -> Unit) {
    val sources = koinInject<SourceManager>()
    val ready by sources.ready.collectAsStateWithLifecycle()
    val registered by sources.sources.collectAsStateWithLifecycle()
    val anySource = registered.firstOrNull { it.id == sourceId }
    val source = anySource as? TachiyomiSource
    val topBarBackdrop = rememberHazeState()
    Scaffold(
        topBar = {
            GlassTopBarBackground(topBarBackdrop) {
                TopAppBar(
                    colors = glassTopBarColors(),
                    title = {
                        Column {
                            Text(
                                text = anySource?.name ?: stringResource(R.string.ext_source_settings),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (anySource != null) {
                                Text(
                                    text = langLabel(anySource.lang, single = true),
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    },
                    navigationIcon = {
                        GlassIconButton(onClick = onBack) {
                            Icon(ActionIcons.Back, stringResource(CoreR.string.back))
                        }
                    },
                )
            }
        },
    ) { padding ->
        // A source's own preference screen cannot scroll under the pill: it ends above it.
        val modifier = Modifier.padding(padding.aboveNavBar()).fillMaxSize().hazeSource(topBarBackdrop)
        val context = LocalContext.current
        when {
            !ready -> SkeletonList(modifier)
            source?.hasPreferences == true -> AndroidFragment<SourcePreferencesFragment>(
                modifier = modifier,
                arguments = bundleOf(SourcePreferencesFragment.ARG_SOURCE to sourceId),
            )
            anySource != null -> EmptyState(
                title = anySource.name,
                message = listOfNotNull(
                    contentLabel(context, anySource.content),
                    anySource.homeUrl ?: (anySource as? app.yomu.source.HttpSource)?.baseUrl,
                ).joinToString(" · "),
                modifier = modifier,
            )
            else -> EmptyState(title = stringResource(R.string.ext_source_settings_unavailable), modifier = modifier)
        }
    }
}

/** Lets the extension build its preference screen into the source's own SharedPreferences ("source_<id>"). */
class SourcePreferencesFragment : PreferenceFragmentCompat() {
    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        val id = requireArguments().getLong(ARG_SOURCE)
        val source = GlobalContext.getOrNull()?.get<SourceManager>()?.get(id) as? TachiyomiSource
        val configurable = source?.delegate as? ConfigurableSource
        preferenceManager.sharedPreferencesName = configurable?.preferenceKey() ?: "source_$id"
        val screen = preferenceManager.createPreferenceScreen(requireContext())
        preferenceScreen = screen
        if (configurable == null) return
        runCatching { configurable.setupPreferenceScreen(screen) }.onFailure { e ->
            Timber.e(e, "Source $id preferences")
            screen.addPreference(Preference(requireContext()).apply {
                title = getString(R.string.ext_source_settings_unavailable)
                isSelectable = false
            })
        }
        tidy(screen)
    }

    /** Same clean-ups Mihon applies: no reserved icon space, multi-line titles, dialog titles. */
    private fun tidy(group: PreferenceGroup) {
        for (i in 0 until group.preferenceCount) {
            val p = group.getPreference(i)
            p.isIconSpaceReserved = false
            p.isSingleLineTitle = false
            if (p is DialogPreference && p.dialogTitle.isNullOrEmpty()) p.dialogTitle = p.title
            if (p is PreferenceGroup) tidy(p)
        }
    }

    companion object {
        const val ARG_SOURCE = "source_id"
    }
}
