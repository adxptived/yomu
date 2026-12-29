package app.yomu.core.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.theme.Dimens
import app.yomu.core.ui.theme.isDarkScheme

/** One choice of [OptionTiles]: an icon or a custom [preview] (drawn in the content colour of the tile) and a label. */
data class TileOption<T>(
    val value: T,
    val label: String,
    val icon: ImageVector? = null,
    val iconRotation: Float = 0f,
    val preview: (@Composable (selected: Boolean) -> Unit)? = null,
)

/**
 * Visual single choice for a handful of options (reading mode, page size, tap zones): equal tiles in a row,
 * with balanced rows and a neutral selection. Supports both tapping and horizontal finger-scrubbing across tiles.
 */
@Composable
fun <T> OptionTiles(
    options: List<TileOption<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.xs)) {
        val minTileWidth = 88.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
        val capacity = ((maxWidth + Dimens.s) / (minTileWidth + Dimens.s)).toInt().coerceAtLeast(1)
        val rows = ((options.size + capacity - 1) / capacity).coerceAtLeast(1)
        val columns = ((options.size + rows - 1) / rows).coerceAtLeast(1)
        val tileBounds = remember(options.size) { mutableMapOf<Int, Rect>() }
        val latestOptions by rememberUpdatedState(options)
        val latestSelected by rememberUpdatedState(selected)
        val latestOnSelect by rememberUpdatedState(onSelect)
        val haptic = rememberHaptic()
        val scrubModifier = if (options.size <= 1) {
            Modifier
        } else {
            Modifier.pointerInput(options.size) {
                var lastIdx = latestOptions.indexOfFirst { it.value == latestSelected }
                fun hitAt(pos: Offset): Int? {
                    for ((i, rect) in tileBounds) {
                        if (pos.x in rect.left..rect.right && pos.y in rect.top..rect.bottom) return i
                    }
                    var bestIdx: Int? = null
                    var bestScore = Float.MAX_VALUE
                    for ((i, rect) in tileBounds) {
                        if (pos.y in rect.top..rect.bottom) {
                            val dx = when {
                                pos.x < rect.left -> rect.left - pos.x
                                pos.x > rect.right -> pos.x - rect.right
                                else -> 0f
                            }
                            if (dx < bestScore) {
                                bestScore = dx
                                bestIdx = i
                            }
                        }
                    }
                    return bestIdx
                }
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        lastIdx = latestOptions.indexOfFirst { it.value == latestSelected }
                        hitAt(offset)?.let { idx ->
                            if (idx != lastIdx) {
                                lastIdx = idx
                                haptic.tick()
                                latestOnSelect(latestOptions[idx].value)
                            }
                        }
                    },
                ) { change, _ ->
                    change.consume()
                    hitAt(change.position)?.let { idx ->
                        if (idx != lastIdx) {
                            lastIdx = idx
                            haptic.tick()
                            latestOnSelect(latestOptions[idx].value)
                        }
                    }
                }
            }
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth().selectableGroup().then(scrubModifier),
            maxItemsInEachRow = columns,
            horizontalArrangement = Arrangement.spacedBy(Dimens.s),
            verticalArrangement = Arrangement.spacedBy(Dimens.s),
        ) {
            options.forEachIndexed { index, o ->
                val isSelected = o.value == selected
                val interaction = remember(o.value) { MutableInteractionSource() }
                val scheme = MaterialTheme.colorScheme
                val dark = isDarkScheme()
                val tileShape = MaterialTheme.shapes.large
                val fill = animateColorAsState(
                    if (isSelected) {
                        scheme.primary.copy(alpha = if (dark) 0.20f else 0.14f)
                    } else {
                        scheme.onSurface.copy(alpha = if (dark) 0.065f else 0.05f)
                    },
                    motionSpec(tween(YomuMotion.SELECTION_MOVE_MS, easing = GlassEase)),
                    label = "tile-selection",
                )
                val rimTint = animateColorAsState(
                    if (isSelected) scheme.primary.copy(alpha = if (dark) 0.72f else 0.52f) else Color.Transparent,
                    motionSpec(tween(YomuMotion.SELECTION_COLOR_MS, easing = GlassEase)),
                    label = "tile-rim",
                )
                GlassControlSurface(
                    Modifier.weight(1f).heightIn(min = 76.dp)
                        .glassCardPress(interaction)
                        .onGloballyPositioned { if (it.isAttached) tileBounds[index] = it.boundsInParent() },
                    interaction, fill.value, tileShape,
                ) { surface, joined ->
                    Surface(
                        selected = isSelected,
                        onClick = {
                            haptic.tick()
                            onSelect(o.value)
                        },
                        interactionSource = interaction,
                        shape = tileShape,
                        color = if (joined) Color.Transparent else fill.value,
                        contentColor = if (isSelected) scheme.onSurface else scheme.onSurfaceVariant,
                        modifier = surface
                            .clip(tileShape)
                            .glassReflection(
                                role = if (isSelected) GlassFinishRole.Tool else GlassFinishRole.Search,
                                shape = tileShape,
                                dark = dark,
                                rimTint = rimTint.value,
                            )
                            .semantics { role = Role.RadioButton },
                    ) {
                        Column(
                            Modifier.padding(horizontal = Dimens.xs, vertical = Dimens.s),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(Dimens.xs, Alignment.CenterVertically),
                        ) {
                            val iconTint by animateColorAsState(
                                targetValue = if (isSelected) scheme.primary else scheme.onSurfaceVariant,
                                animationSpec = motionSpec(tween(YomuMotion.SELECTION_COLOR_MS, easing = GlassEase)),
                                label = "tile-icon-tint",
                            )
                            Box(
                                Modifier.heightIn(min = 28.dp).selectionLift(isSelected).actionIconPress(interaction),
                                contentAlignment = Alignment.Center,
                            ) {
                                when {
                                    o.preview != null -> o.preview.invoke(isSelected)
                                    o.icon != null -> Icon(
                                        o.icon,
                                        contentDescription = null,
                                        tint = iconTint,
                                        modifier = Modifier.size(26.dp).rotate(o.iconRotation),
                                    )
                                }
                            }
                            Text(
                                o.label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                ),
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** A row of colour swatches with labels (reader backgrounds). */
@Composable
fun ColorSwatches(
    options: List<Triple<Long, String, Any>>,
    selected: Any,
    onSelect: (Any) -> Unit,
    modifier: Modifier = Modifier,
) {
    OptionTiles(
        options = options.map { (argb, label, key) ->
            TileOption(key, label, preview = { isSelected ->
                val borderW by androidx.compose.animation.core.animateDpAsState(
                    targetValue = if (isSelected) 2.5.dp else 1.dp,
                    animationSpec = motionSpec(tween(YomuMotion.SELECTION_COLOR_MS, easing = GlassEase)),
                    label = "swatch-border-w",
                )
                val borderColor by animateColorAsState(
                    targetValue = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    animationSpec = motionSpec(tween(YomuMotion.SELECTION_COLOR_MS, easing = GlassEase)),
                    label = "swatch-border-color",
                )
                Surface(
                    shape = androidx.compose.foundation.shape.CircleShape,
                    color = Color(argb),
                    border = BorderStroke(borderW, borderColor),
                    modifier = Modifier.size(28.dp),
                ) {}
            })
        },
        selected = selected,
        onSelect = onSelect,
        modifier = modifier,
    )
}
