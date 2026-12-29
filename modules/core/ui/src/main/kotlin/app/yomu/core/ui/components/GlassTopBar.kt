package app.yomu.core.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.R
import app.yomu.core.ui.theme.Dimens
import dev.chrisbanes.haze.HazeState

// Keep custom reader, player and browser rows aligned with Material 3 TopAppBar.
val TopBarHeight = 64.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Modifier.topBarRow(): Modifier = windowInsetsPadding(TopAppBarDefaults.windowInsets)
    .heightIn(min = TopBarHeight)
    .padding(horizontal = Dimens.xs)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Modifier.topBarCorner(): Modifier = windowInsetsPadding(TopAppBarDefaults.windowInsets)
    .padding(horizontal = Dimens.xs, vertical = (TopBarHeight - Dimens.touch) / 2)

/** Put both states in the same title slot so actions cannot squeeze the field during dismissal. */
@Composable
fun SearchableBarTitle(
    searching: Boolean,
    onOpen: () -> Unit,
    onClose: () -> Unit,
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    title: @Composable () -> Unit,
    searchLabel: String = stringResource(R.string.search),
    beforeSearch: @Composable () -> Unit = {},
    actions: @Composable () -> Unit,
) {
    val focus = remember { FocusRequester() }
    val trailingWidth = remember { mutableIntStateOf(0) }
    SearchTransition(searching, focus) { active ->
        if (active) {
            val reveal = LocalSearchReveal.current
            val direction = if (LocalLayoutDirection.current == LayoutDirection.Rtl) 1f else -1f
            CancelableSearchField(
                query, onQueryChange, placeholder, focus, onCancel = onClose,
                // Keep the final layout fixed, including IME focus and the Back hit target.
                // Only the drawing layer tracks the extra actions beside the original lens.
                modifier = Modifier.graphicsLayer {
                    val extra = trailingWidth.intValue - Dimens.touch.toPx()
                    translationX = direction * extra * (1f - (reveal?.value ?: 1f))
                },
            )
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { title() }
                beforeSearch()
                GlassIconButton(onClick = onOpen) { Icon(ActionIcons.Search, searchLabel) }
                Row(Modifier.onSizeChanged { trailingWidth.intValue = it.width }, verticalAlignment = Alignment.CenterVertically) {
                    actions()
                }
            }
        }
    }
}

/** Inherit the bar typography and keep long localized titles clear of the actions. */
@Composable
fun TopBarTitle(text: String) {
    val compact = LocalConfiguration.current.screenWidthDp < 360
    Text(
        text,
        style = if (compact) MaterialTheme.typography.titleMedium else LocalTextStyle.current,
        maxLines = if (text.any { it.isWhitespace() }) 2 else 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Keep the editor title readable when undo, redo and tools take nearly the whole row. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorActionBar(
    actionCount: Int,
    title: @Composable () -> Unit,
    navigationIcon: @Composable () -> Unit,
    actions: @Composable RowScope.() -> Unit,
) {
    BoxWithConstraints(
        Modifier.fillMaxWidth().windowInsetsPadding(TopAppBarDefaults.windowInsets),
    ) {
        val titleRoom = maxWidth - Dimens.touch * (actionCount + 1) - 24.dp
        val stacked = titleRoom < 112.dp * LocalDensity.current.fontScale
        Column {
            TopAppBar(
                windowInsets = WindowInsets(0),
                colors = glassTopBarColors(),
                navigationIcon = navigationIcon,
                title = { if (!stacked) title() },
                actions = actions,
            )
            if (stacked) {
                Box(Modifier.fillMaxWidth().padding(horizontal = Dimens.l).padding(bottom = Dimens.s)) {
                    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                        ProvideTextStyle(MaterialTheme.typography.titleMedium, title)
                    }
                }
            }
        }
    }
}

val LocalDimTopBars = compositionLocalOf { false }

/** State for the app-wide top-bar update badge shown whenever a newer release is available. */
@Immutable
data class AppUpdateBadgeState(
    val version: String,
    val onClick: () -> Unit,
)

val LocalAppUpdateBadge = compositionLocalOf<AppUpdateBadgeState?> { null }

/** Compact Liquid Glass pill badge in top bars indicating a new version is available. */
@Composable
fun UpdateTopBarBadge(
    modifier: Modifier = Modifier,
    state: AppUpdateBadgeState? = LocalAppUpdateBadge.current,
) {
    val badge = state ?: return
    val interaction = remember { MutableInteractionSource() }
    val label = stringResource(R.string.update_available_badge, badge.version)
    val fill = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.88f)
    GlassControlSurface(modifier.padding(horizontal = Dimens.xs), interaction, fill) { surface, joined ->
        Surface(
            onClick = badge.onClick,
            interactionSource = interaction,
            shape = CircleShape,
            color = if (joined) Color.Transparent else fill,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = surface
                .semantics { contentDescription = label },
        ) {
            Row(
                modifier = Modifier.heightIn(min = 32.dp).padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.SystemUpdate,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = badge.version,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

/**
 * Colours of a top bar drawn on a glass backdrop: the material container is transparent, so the blurred layer
 * behind the whole bar (title, actions and tabs) is what the user sees, instead of an opaque strip that hides the
 * content passing under it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun glassTopBarColors(solid: Boolean = false): TopAppBarColors {
    val fill = when {
        !solid -> Color.Transparent
        LocalDimTopBars.current -> MaterialTheme.colorScheme.surfaceContainerHigh
        else -> MaterialTheme.colorScheme.background
    }
    return TopAppBarDefaults.topAppBarColors(containerColor = fill, scrolledContainerColor = fill)
}

/**
 * The single backdrop shared by a top app bar and the row of tabs below it: [content] is laid out over the blur, and
 * the scrolling page supplies the haze capture.
 */
@Composable
fun GlassTopBarBackground(
    state: HazeState,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier
            .fillMaxWidth()
            .clipToBounds()
            .barBackdrop(state)
            // The bar owns touches in its gaps as well as on its controls, so a tap between two icons never reaches
            // the list scrolling underneath.
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } },
        content = content,
    )
}
