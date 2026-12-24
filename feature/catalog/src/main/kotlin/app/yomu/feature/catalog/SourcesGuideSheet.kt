package app.yomu.feature.catalog

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.components.GlassPill
import app.yomu.core.ui.components.SettingsGroup
import app.yomu.core.ui.components.SheetRowDivider
import app.yomu.core.ui.components.SheetSectionHeader
import app.yomu.core.ui.components.SheetTitle
import app.yomu.core.ui.components.YomuSheet
import app.yomu.core.ui.theme.Dimens

/**
 * Per-source-type in-app guide explaining how to add every supported content source in Yomu
 * (local files/folders, OPDS, catalog packs, podcasts/YouTube audio, Audiobookshelf, manga extensions,
 * and LNReader novel plugins), with direct actions to jump straight into each setup flow.
 */
@Composable
internal fun SourcesGuideSheet(
    onDismiss: () -> Unit,
    onPickFolder: (() -> Unit)? = null,
    onOpenOpds: (() -> Unit)? = null,
    onOpenAudiobookshelf: (() -> Unit)? = null,
    onOpenAudio: (() -> Unit)? = null,
    onOpenRepositories: (() -> Unit)? = null,
    onOpenAvailable: (() -> Unit)? = null,
) {
    fun runAction(action: (() -> Unit)?): (() -> Unit)? = action?.let {
        {
            onDismiss()
            it()
        }
    }

    YomuSheet(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = Dimens.xl),
            verticalArrangement = Arrangement.spacedBy(Dimens.m),
        ) {
            SheetTitle(
                text = stringResource(R.string.sources_guide_title),
                subtitle = stringResource(R.string.sources_guide_subtitle),
            )

            SettingsGroup {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Dimens.l, vertical = Dimens.m),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                ) {
                    GuideIconBadge(Icons.Filled.AutoAwesome, primary = true)
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.sources_guide_auto_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = stringResource(R.string.sources_guide_auto_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                SheetSectionHeader(
                    title = stringResource(R.string.sources_guide_group_books_audio),
                    modifier = Modifier.padding(horizontal = Dimens.xs),
                )
                SettingsGroup {
                    GuideSourceRow(
                        icon = Icons.Filled.FolderOpen,
                        title = stringResource(R.string.sources_guide_local_title),
                        body = stringResource(R.string.sources_guide_local_body),
                        example = stringResource(R.string.sources_guide_local_example),
                        actionLabel = stringResource(R.string.sources_guide_action_folder),
                        onAction = runAction(onPickFolder),
                    )
                    SheetRowDivider()
                    GuideSourceRow(
                        icon = Icons.AutoMirrored.Filled.MenuBook,
                        title = stringResource(R.string.sources_guide_opds_title),
                        body = stringResource(R.string.sources_guide_opds_body),
                        example = stringResource(R.string.sources_guide_opds_example),
                        actionLabel = stringResource(R.string.sources_guide_action_connect),
                        onAction = runAction(onOpenOpds),
                    )
                    SheetRowDivider()
                    GuideSourceRow(
                        icon = Icons.Filled.Inventory2,
                        title = stringResource(R.string.sources_guide_packs_title),
                        body = stringResource(R.string.sources_guide_packs_body),
                        example = stringResource(R.string.sources_guide_packs_example),
                        actionLabel = stringResource(R.string.sources_guide_action_repos),
                        onAction = runAction(onOpenRepositories),
                    )
                    SheetRowDivider()
                    GuideSourceRow(
                        icon = Icons.Filled.RssFeed,
                        title = stringResource(R.string.sources_guide_audio_title),
                        body = stringResource(R.string.sources_guide_audio_body),
                        example = stringResource(R.string.sources_guide_audio_example),
                        actionLabel = stringResource(R.string.sources_guide_action_audio),
                        onAction = runAction(onOpenAudio),
                    )
                    SheetRowDivider()
                    GuideSourceRow(
                        icon = Icons.Filled.Storage,
                        title = stringResource(R.string.sources_guide_abs_title),
                        body = stringResource(R.string.sources_guide_abs_body),
                        example = stringResource(R.string.sources_guide_abs_example),
                        actionLabel = stringResource(R.string.sources_guide_action_connect),
                        onAction = runAction(onOpenAudiobookshelf),
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                SheetSectionHeader(
                    title = stringResource(R.string.sources_guide_group_manga_novels),
                    modifier = Modifier.padding(horizontal = Dimens.xs),
                )
                SettingsGroup {
                    GuideSourceRow(
                        icon = Icons.Filled.Extension,
                        title = stringResource(R.string.sources_guide_manga_title),
                        body = stringResource(R.string.sources_guide_manga_body),
                        example = stringResource(R.string.sources_guide_manga_example),
                        actionLabel = stringResource(R.string.sources_guide_action_available),
                        onAction = runAction(onOpenAvailable),
                    )
                    SheetRowDivider()
                    GuideSourceRow(
                        icon = Icons.Filled.Description,
                        title = stringResource(R.string.sources_guide_novels_title),
                        body = stringResource(R.string.sources_guide_novels_body),
                        example = stringResource(R.string.sources_guide_novels_example),
                        actionLabel = stringResource(R.string.sources_guide_action_repos),
                        onAction = runAction(onOpenRepositories),
                    )
                }
            }
        }
    }
}

@Composable
private fun GuideSourceRow(
    icon: ImageVector,
    title: String,
    body: String,
    example: String,
    actionLabel: String,
    onAction: (() -> Unit)?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.l, vertical = Dimens.m),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(Dimens.m),
    ) {
        GuideIconBadge(icon)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = example,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.primary,
            )
            if (onAction != null) {
                Box(Modifier.padding(top = 2.dp)) {
                    GlassPill(
                        onClick = onAction,
                        contentColor = MaterialTheme.colorScheme.primary,
                    ) {
                        Text(
                            text = actionLabel,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GuideIconBadge(
    icon: ImageVector,
    primary: Boolean = false,
) {
    val bg = if (primary) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
    } else {
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
    }
    val fg = if (primary) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSecondaryContainer
    }
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(19.dp),
        )
    }
}
