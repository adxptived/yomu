package app.yomu.core.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.theme.Dimens

/** Expandable text block with smooth height animation (`460 ms`, [YomuMotion.IconEase]) and [ExpandChevronIcon]. */
@Composable
fun ExpandableText(
    text: String,
    modifier: Modifier = Modifier,
    collapsedMaxLines: Int = 4,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    color: Color = LocalContentColor.current,
    expandLabel: String? = null,
    collapseLabel: String? = null,
    selectableWhenExpanded: Boolean = false,
    header: (@Composable () -> Unit)? = null,
) {
    var expanded by rememberSaveable(text) { mutableStateOf(false) }
    var overflows by rememberSaveable(text) { mutableStateOf(false) }
    val selectable = expanded && selectableWhenExpanded
    val toggle: @Composable () -> Unit = {
        Row(
            Modifier.then(
                if (selectable) {
                    Modifier
                        .clip(CircleShape)
                        .clickable(role = Role.Button) { expanded = false }
                        .heightIn(min = 36.dp)
                        .padding(horizontal = Dimens.s, vertical = Dimens.xxs)
                } else {
                    Modifier
                },
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.xxs),
        ) {
            val label = if (expanded) collapseLabel else expandLabel
            if (label != null) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
            ExpandChevronIcon(expanded = expanded, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
        }
    }
    Column(
        modifier
            .fillMaxWidth()
            .then(
                if (!selectable && (overflows || expanded)) {
                    Modifier
                        .clip(MaterialTheme.shapes.small)
                        .clickable(role = Role.Button) { expanded = !expanded }
                } else {
                    Modifier
                },
            ),
        verticalArrangement = Arrangement.spacedBy(Dimens.xs),
    ) {
        if (header != null) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                header()
                if (overflows || expanded) toggle()
            }
        }
        val body: @Composable () -> Unit = {
            Text(
                text = text,
                style = style,
                color = color,
                maxLines = if (expanded) Int.MAX_VALUE else collapsedMaxLines,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { if (!expanded) overflows = it.hasVisualOverflow },
            )
        }
        Box(Modifier.yomuAnimateContentSize(YomuMotion.ICON_MORPH_MS)) {
            if (selectable) SelectionContainer { body() } else body()
        }
        if (header == null && (overflows || expanded)) {
            Box(Modifier.align(Alignment.Start)) { toggle() }
        }
    }
}
