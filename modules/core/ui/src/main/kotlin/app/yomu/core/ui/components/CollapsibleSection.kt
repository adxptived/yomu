package app.yomu.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.theme.Dimens
import app.yomu.core.ui.theme.isDarkScheme

/**
 * A group of settings behind a header: the header says what the group is about and, while collapsed, what is inside
 * ([summary]); the body expands in place. Keeps long reader sheets readable and puts the rarely changed options away.
 */
@Composable
fun CollapsibleSection(
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    icon: ImageVector? = null,
    initiallyExpanded: Boolean = false,
    /** 0 in a list that already has its own horizontal padding (the profile overview). */
    horizontalPadding: Dp = Dimens.l,
    /** A settings search: a group whose title and summary do not contain it is hidden, a matching one opens. */
    query: String = "",
    content: @Composable ColumnScope.() -> Unit,
) {
    val needle = query.trim()
    if (needle.isNotEmpty() && !"$title ${summary.orEmpty()}".contains(needle, ignoreCase = true)) return
    var expanded by rememberSaveable(title) { mutableStateOf(initiallyExpanded || needle.isNotEmpty()) }
    LaunchedEffect(needle) { if (needle.isNotEmpty()) expanded = true }
    val cardShape = MaterialTheme.shapes.extraLarge
    val dark = isDarkScheme()
    Surface(
        shape = cardShape,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.055f),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = Dimens.xs)
            .clip(cardShape)
            .glassReflection(GlassFinishRole.Search, cardShape, dark, compactEdges = true),
    ) {
        Column {
            Row(
                Modifier.fillMaxWidth().heightIn(min = Dimens.touch + 8.dp)
                    .clip(MaterialTheme.shapes.extraLarge)
                    .toggleable(value = expanded, role = Role.Button, onValueChange = { expanded = it })
                    .padding(horizontal = Dimens.l, vertical = Dimens.m),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.m),
            ) {
                if (icon != null) PrefIcon(icon)
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    ExpandVisibility(!expanded && !summary.isNullOrBlank()) {
                        Text(
                            summary.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                ExpandChevronIcon(
                    expanded = expanded,
                    modifier = Modifier.size(22.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            ExpandVisibility(expanded) {
                Column(Modifier.padding(bottom = Dimens.s), content = content)
            }
        }
    }
}
