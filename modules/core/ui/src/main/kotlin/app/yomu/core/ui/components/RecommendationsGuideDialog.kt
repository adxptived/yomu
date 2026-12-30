package app.yomu.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.yomu.core.ui.R
import app.yomu.core.ui.theme.Dimens
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

/**
 * Fullscreen in-app guide explaining how Yomu's local recommendations engine works.
 * Accessible from both Settings -> Recommendations and Catalog -> For you -> "Why here?".
 */
@Composable
fun RecommendationsGuideDialog(
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            GlassOverlayHost {
                val backdrop = rememberHazeState()
                val density = LocalDensity.current
                var topBarHeightPx by remember { mutableIntStateOf(0) }
                var bottomBarHeightPx by remember { mutableIntStateOf(0) }
                val topBarPadding = with(density) { topBarHeightPx.toDp() }.coerceAtLeast(TopBarHeight)
                val bottomBarPadding = with(density) { bottomBarHeightPx.toDp() }.coerceAtLeast(80.dp)

                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 640.dp),
                    ) {
                        // Scrollable guide body extends behind transparent glass top and bottom bars
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .hazeSource(backdrop)
                                .verticalScroll(rememberScrollState())
                                .padding(
                                    start = Dimens.l,
                                    end = Dimens.l,
                                    top = topBarPadding + Dimens.s,
                                    bottom = bottomBarPadding + Dimens.m,
                                ),
                            verticalArrangement = Arrangement.spacedBy(Dimens.l),
                        ) {
                        // Local-first privacy highlight card
                        val heroShape = RoundedCornerShape(20.dp)
                        Surface(
                            shape = heroShape,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(
                                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.34f),
                                                MaterialTheme.colorScheme.surfaceContainerLow,
                                            ),
                                        ),
                                    )
                                    .padding(Dimens.m),
                                verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                                ) {
                                    Icon(
                                        Icons.Outlined.Lock,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = stringResource(R.string.rec_guide_local_badge),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.rec_guide_local_body),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }

                        // Section 1: What shapes your picks (with visual weight bars)
                        GuideSection(
                            icon = Icons.Outlined.AutoAwesome,
                            title = stringResource(R.string.rec_guide_section_signals),
                        ) {
                            GuideWeightRow(
                                title = stringResource(R.string.rec_guide_signal_genres_title),
                                body = stringResource(R.string.rec_guide_signal_genres_body),
                                percentLabel = "40%",
                                fraction = 0.40f,
                            )
                            GuideDivider()
                            GuideWeightRow(
                                title = stringResource(R.string.rec_guide_signal_ratings_title),
                                body = stringResource(R.string.rec_guide_signal_ratings_body),
                                percentLabel = "35%",
                                fraction = 0.35f,
                            )
                            GuideDivider()
                            GuideWeightRow(
                                title = stringResource(R.string.rec_guide_signal_history_title),
                                body = stringResource(R.string.rec_guide_signal_history_body),
                                percentLabel = "15%",
                                fraction = 0.15f,
                            )
                            GuideDivider()
                            GuideWeightRow(
                                title = stringResource(R.string.rec_guide_signal_format_title),
                                body = stringResource(R.string.rec_guide_signal_format_body),
                                percentLabel = "10%",
                                fraction = 0.10f,
                            )
                        }

                        // Section 2: Where picks come from
                        GuideSection(
                            icon = Icons.Outlined.Layers,
                            title = stringResource(R.string.rec_guide_section_sources),
                        ) {
                            GuideBulletRow(
                                title = stringResource(R.string.rec_guide_sources_pool_title),
                                body = stringResource(R.string.rec_guide_sources_pool_body),
                            )
                            GuideDivider()
                            GuideBulletRow(
                                title = stringResource(R.string.rec_guide_sources_mix_title),
                                body = stringResource(R.string.rec_guide_sources_mix_body),
                            )
                            GuideDivider()
                            GuideBulletRow(
                                title = stringResource(R.string.rec_guide_sources_traffic_title),
                                body = stringResource(R.string.rec_guide_sources_traffic_body),
                            )
                        }

                        // Section 3: Quick ways to steer the feed
                        GuideSection(
                            icon = Icons.Outlined.TouchApp,
                            title = stringResource(R.string.rec_guide_section_controls),
                        ) {
                            GuideBulletRow(
                                title = stringResource(R.string.rec_guide_ctrl_heart_title),
                                body = stringResource(R.string.rec_guide_ctrl_heart_body),
                            )
                            GuideDivider()
                            GuideBulletRow(
                                title = stringResource(R.string.rec_guide_ctrl_hide_title),
                                body = stringResource(R.string.rec_guide_ctrl_hide_body),
                            )
                            GuideDivider()
                            GuideBulletRow(
                                title = stringResource(R.string.rec_guide_ctrl_why_title),
                                body = stringResource(R.string.rec_guide_ctrl_why_body),
                            )
                        }

                        // Section 4: Privacy, Incognito & Reset
                        GuideSection(
                            icon = Icons.Outlined.Lock,
                            title = stringResource(R.string.rec_guide_section_privacy),
                        ) {
                            GuideBulletRow(
                                title = stringResource(R.string.rec_guide_privacy_incognito_title),
                                body = stringResource(R.string.rec_guide_privacy_incognito_body),
                            )
                            GuideDivider()
                            GuideBulletRow(
                                title = stringResource(R.string.rec_guide_privacy_reset_title),
                                body = stringResource(R.string.rec_guide_privacy_reset_body),
                            )
                        }
                    }

                    // Transparent Liquid Glass top bar
                    GlassTopBarBackground(
                        state = backdrop,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .onSizeChanged { if (it.height > 0) topBarHeightPx = it.height },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .heightIn(min = TopBarHeight)
                                .padding(start = Dimens.l, end = Dimens.xs),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(R.string.rec_guide_title),
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            GlassIconButton(onClick = onDismiss) {
                                Icon(
                                    ActionIcons.Close,
                                    contentDescription = stringResource(R.string.close),
                                )
                            }
                        }
                    }

                    // Transparent Liquid Glass bottom bar
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .navEdgeBackdrop(backdrop)
                            .onSizeChanged { if (it.height > 0) bottomBarHeightPx = it.height }
                            .navigationBarsPadding()
                            .padding(horizontal = Dimens.l, vertical = Dimens.m),
                    ) {
                        GlassButton(
                            onClick = onDismiss,
                            modifier = Modifier.fillMaxWidth(),
                            accent = true,
                            backdrop = backdrop,
                        ) {
                            Text(stringResource(R.string.got_it))
                        }
                    }
                }
            }
            }
        }
    }
}

@Composable
private fun GuideSection(
    icon: ImageVector,
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
            modifier = Modifier.padding(horizontal = 4.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.m, vertical = Dimens.s),
            ) {
                content()
            }
        }
    }
}

@Composable
private fun GuideWeightRow(
    title: String,
    body: String,
    percentLabel: String,
    fraction: Float,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Dimens.s),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
            ) {
                Text(
                    text = percentLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction.coerceIn(0.05f, 1f))
                    .height(5.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun GuideBulletRow(
    title: String,
    body: String,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Dimens.s),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun GuideDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
}
