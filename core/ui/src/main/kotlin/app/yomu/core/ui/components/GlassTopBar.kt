package app.yomu.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
    val colors = glassTopBarColors(solid = true)
    BoxWithConstraints(
        Modifier.fillMaxWidth().background(colors.containerColor).windowInsetsPadding(TopAppBarDefaults.windowInsets),
    ) {
        val titleRoom = maxWidth - Dimens.touch * (actionCount + 1) - 24.dp
        val stacked = titleRoom < 112.dp * LocalDensity.current.fontScale
        Column {
            TopAppBar(
                windowInsets = WindowInsets(0),
                colors = colors,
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
