package app.yomu.core.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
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
