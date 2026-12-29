package app.yomu.core.ui.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DataUsage
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.yomu.core.common.Files
import app.yomu.core.ui.R
import app.yomu.core.ui.theme.Dimens
import app.yomu.core.ui.theme.isDarkScheme
import dev.chrisbanes.haze.HazeState

/**
 * Floating pill aligned to the start edge of the floating navigation bar while Data Saver is active,
 * mirroring [IncognitoIndicator] on the opposite edge so the two never overlap.
 */
@Composable
fun DataSaverIndicator(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    backdrop: HazeState? = null,
    translucentFallback: Boolean = false,
) {
    val label = stringResource(R.string.data_saver_badge)
    val dark = isDarkScheme()
    val signal = if (dark) Color(0xFF4ADE80) else Color(0xFF15803D)
    val tint = signal.copy(alpha = 0.08f)
    val interaction = remember { MutableInteractionSource() }
    val haptic = rememberHaptic()
    val glassBackdrop = backdrop?.let { GlassBackdrop.Capture(it) }
        ?: if (translucentFallback) GlassBackdrop.AlreadyBlurred else GlassBackdrop.Solid
    val group = if (supportsGlassMaterial()) LocalGlassSurfaces.current else null
    val material = rememberGlassMaterial(group, glassBackdrop, tint)

    Box(
        modifier.fillMaxWidth().padding(horizontal = Dimens.l).padding(bottom = Dimens.xs),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.widthIn(max = FloatingNavBarDefaults.maxWidth).fillMaxWidth(),
            contentAlignment = Alignment.CenterStart,
        ) {
            Surface(
                modifier = Modifier.dockActionPull(interaction, material),
                shape = CircleShape,
                color = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                Box(
                    Modifier
                        .clickable(
                            interactionSource = interaction,
                            indication = if (LocalReduceMotion.current) LocalIndication.current else null,
                            role = Role.Button,
                            onClick = {
                                haptic.perform()
                                onClick()
                            },
                        )
                        .semantics { contentDescription = label },
                    contentAlignment = Alignment.Center,
                ) {
                    Spacer(
                        Modifier
                            .matchParentSize()
                            .unjoinedGlass(material)
                            .glassFinish(
                                GlassFinishRole.Dock,
                                CircleShape,
                                glassBackdrop,
                                tintOverlay = tint,
                                rimTint = signal,
                            ),
                    )
                    Row(
                        Modifier.padding(horizontal = Dimens.m, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                    ) {
                        Icon(
                            Icons.Outlined.DataUsage,
                            contentDescription = null,
                            tint = signal,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(label, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

/** Quick dialog to switch Data Saver mode/preset or jump straight to Settings -> Network. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DataSaverQuickDialog(
    mode: String,
    preset: String,
    sessionBytes: Long,
    onSelectMode: (String) -> Unit,
    onSelectPreset: (String) -> Unit,
    onOpenSettings: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    YomuDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.data_saver_badge)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                Text(
                    stringResource(R.string.data_saver_mode_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                    verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                ) {
                    YomuFilterChip(
                        selected = mode == "OFF",
                        onClick = { onSelectMode("OFF") },
                        label = { Text(stringResource(R.string.data_saver_mode_off)) },
                    )
                    YomuFilterChip(
                        selected = mode == "MOBILE_ONLY",
                        onClick = { onSelectMode("MOBILE_ONLY") },
                        label = { Text(stringResource(R.string.data_saver_mode_mobile)) },
                    )
                    YomuFilterChip(
                        selected = mode == "ALWAYS",
                        onClick = { onSelectMode("ALWAYS") },
                        label = { Text(stringResource(R.string.data_saver_mode_always)) },
                    )
                }
                if (mode != "OFF") {
                    Text(
                        stringResource(R.string.data_saver_preset_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = Dimens.xs),
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                        verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                    ) {
                        YomuFilterChip(
                            selected = preset == "BALANCED",
                            onClick = { onSelectPreset("BALANCED") },
                            label = { Text(stringResource(R.string.data_saver_preset_balanced)) },
                        )
                        YomuFilterChip(
                            selected = preset == "STRICT",
                            onClick = { onSelectPreset("STRICT") },
                            label = { Text(stringResource(R.string.data_saver_preset_strict)) },
                        )
                    }
                    val hintRes = when (preset) {
                        "STRICT" -> R.string.data_saver_preset_strict_hint
                        "BALANCED" -> R.string.data_saver_preset_balanced_hint
                        else -> null
                    }
                    if (hintRes != null) {
                        Text(
                            stringResource(hintRes),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Text(
                    stringResource(R.string.data_saver_session_used, Files.humanSize(sessionBytes)),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = Dimens.xs),
                )
            }
        },
        confirmButton = {
            GlassButton(accent = true, onClick = onDismiss) {
                Text(stringResource(R.string.data_saver_done))
            }
        },
        dismissButton = if (onOpenSettings != null) {
            {
                YomuSecondaryButton(
                    onClick = {
                        onDismiss()
                        onOpenSettings()
                    },
                ) {
                    Text(stringResource(R.string.data_saver_open_settings))
                }
            }
        } else null,
    )
}
