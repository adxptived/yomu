package app.yomu.feature.library

import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.RssFeed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.yomu.core.common.TimeFormat
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.ConfirmDialog
import app.yomu.core.ui.components.ExpressiveLoadingIndicator
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassFinishRole
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.SettingsGroup
import app.yomu.core.ui.components.SheetRowDivider
import app.yomu.core.ui.components.SheetTitle
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.core.ui.components.YomuSheet
import app.yomu.core.ui.components.YomuSwitch
import app.yomu.core.ui.components.glassFinish
import app.yomu.core.ui.theme.Dimens
import app.yomu.domain.audio.AudioSubscription
import app.yomu.core.ui.R as CoreR

/**
 * Bottom sheet for managing RSS/podcast subscriptions: enable/disable automatic checks, refresh one or all feeds,
 * open the linked audiobook, or unsubscribe without deleting already-downloaded episodes.
 */
@Composable
internal fun PodcastSubscriptionsSheet(
    subscriptions: List<AudioSubscription>,
    refreshingIds: Set<Long>,
    onOpenBook: (Long) -> Unit,
    onToggleEnabled: (Long, Boolean) -> Unit,
    onRefresh: (Long) -> Unit,
    onRefreshAll: () -> Unit,
    onRemove: (Long) -> Unit,
    onAddFeed: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var pendingRemove by remember { mutableStateOf<AudioSubscription?>(null) }

    YomuSheet(onDismiss = onDismiss) {
        SheetTitle(
            text = stringResource(R.string.subscriptions_title),
            subtitle = if (subscriptions.isNotEmpty()) stringResource(R.string.subscriptions_subtitle) else null,
        )
        if (subscriptions.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.l, vertical = Dimens.xl),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .size(72.dp)
                        .glassFinish(GlassFinishRole.Tool, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Outlined.RssFeed,
                        contentDescription = null,
                        modifier = Modifier.size(32.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                Spacer(Modifier.height(Dimens.l))
                Text(
                    text = stringResource(R.string.subscriptions_empty_title),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(Dimens.s))
                Text(
                    text = stringResource(R.string.subscriptions_empty_text),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(Dimens.l))
                GlassButton(
                    onClick = {
                        onDismiss()
                        onAddFeed()
                    },
                ) {
                    Text(stringResource(R.string.subscriptions_add_feed))
                }
            }
        } else {
            SettingsGroup {
                subscriptions.forEachIndexed { index, sub ->
                    if (index > 0) SheetRowDivider()
                    val busy = sub.id in refreshingIds
                    val host = remember(sub.feedUrl) {
                        runCatching { Uri.parse(sub.feedUrl).host.orEmpty() }.getOrDefault("")
                    }
                    val checkedLabel = if (sub.lastCheckedAt > 0L) {
                        TimeFormat.formatDateTime(context, "system", sub.lastCheckedAt)
                    } else {
                        stringResource(R.string.subscriptions_never_checked)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onDismiss()
                                onOpenBook(sub.bookId)
                            }
                            .heightIn(min = 64.dp)
                            .padding(horizontal = Dimens.l, vertical = Dimens.s),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = sub.title,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = listOfNotNull(host.takeIf { it.isNotBlank() }, checkedLabel).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (busy) {
                            ExpressiveLoadingIndicator(Modifier.size(24.dp))
                        } else {
                            GlassIconButton(onClick = { onRefresh(sub.id) }) {
                                Icon(ActionIcons.Refresh, stringResource(R.string.details_subscription_check))
                            }
                        }
                        YomuSwitch(
                            checked = sub.enabled,
                            onCheckedChange = { onToggleEnabled(sub.id, it) },
                        )
                        GlassIconButton(onClick = { pendingRemove = sub }) {
                            Icon(ActionIcons.Delete, stringResource(R.string.details_subscription_stop))
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.s),
                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
            ) {
                YomuSecondaryButton(
                    onClick = onRefreshAll,
                    enabled = refreshingIds.isEmpty(),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.subscriptions_refresh_all))
                }
                YomuSecondaryButton(
                    onClick = {
                        onDismiss()
                        onAddFeed()
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.subscriptions_add_feed))
                }
            }
        }
    }

    pendingRemove?.let { sub ->
        ConfirmDialog(
            title = stringResource(R.string.details_subscription_stop),
            text = stringResource(R.string.subscriptions_remove_confirm, sub.title),
            confirmLabel = stringResource(CoreR.string.delete),
            onConfirm = {
                onRemove(sub.id)
                pendingRemove = null
            },
            onDismiss = { pendingRemove = null },
            destructive = true,
        )
    }
}
