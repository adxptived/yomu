package app.yomu.feature.reader

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassTextField
import app.yomu.core.ui.components.YomuCard
import app.yomu.core.ui.components.YomuCheckbox
import app.yomu.core.ui.components.YomuDialog
import app.yomu.core.ui.components.YomuListItem
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.core.ui.components.YomuTextButton
import app.yomu.core.ui.R as CoreR

/**
 * Confirmation dialog shown when jumping more than one chapter away from saved reading progress:
 * lets the reader either peek without overwriting history/progress or move their reading progress.
 */
@Composable
internal fun ChapterJumpDialog(
    targetTitle: String,
    onPeek: (dontAskAgain: Boolean) -> Unit,
    onMoveProgress: (dontAskAgain: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var dontAskAgain by remember { mutableStateOf(false) }
    YomuDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.chapter_jump_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.chapter_jump_body, targetTitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
                YomuCard(modifier = Modifier.fillMaxWidth()) {
                    YomuListItem(
                        headlineContent = {
                            Text(
                                text = stringResource(R.string.chapter_jump_dont_ask),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        },
                        trailingContent = {
                            YomuCheckbox(checked = dontAskAgain, onCheckedChange = null)
                        },
                        modifier = Modifier.clickable(role = Role.Checkbox) { dontAskAgain = !dontAskAgain },
                    )
                }
            }
        },
        dismissButton = {
            YomuSecondaryButton(onClick = { onPeek(dontAskAgain) }) {
                Text(stringResource(R.string.chapter_jump_peek))
            }
        },
        confirmButton = {
            GlassButton(accent = true, onClick = { onMoveProgress(dontAskAgain) }) {
                Text(stringResource(R.string.chapter_jump_move))
            }
        },
    )
}

/** Editor dialog for optional user-supplied reader CSS (`TextReaderSettings.customCss`). */
@Composable
internal fun CustomCssDialog(
    initialCss: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember(initialCss) { mutableStateOf(initialCss) }
    YomuDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rs_custom_css)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.rs_custom_css_summary),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                GlassTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = { Text("p { text-indent: 1.5em; }") },
                    singleLine = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = 240.dp),
                )
                if (draft.isNotBlank()) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        YomuTextButton(onClick = { draft = "" }) {
                            Text(stringResource(R.string.stats_reset_confirm))
                        }
                    }
                }
            }
        },
        dismissButton = {
            YomuSecondaryButton(onClick = onDismiss) {
                Text(stringResource(CoreR.string.cancel))
            }
        },
        confirmButton = {
            GlassButton(accent = true, onClick = { onSave(draft) }) {
                Text(stringResource(CoreR.string.save))
            }
        },
    )
}
