package app.yomu.feature.audio

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaRouter2
import android.os.Build
import android.provider.Settings
import androidx.annotation.RequiresApi
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BluetoothAudio
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.SpeakerGroup
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.AnimatedCheckIcon
import app.yomu.core.ui.components.ExpressiveSlider
import app.yomu.core.ui.components.FilterActionOverlay
import dev.chrisbanes.haze.hazeSource
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassEase
import app.yomu.core.ui.components.GlassFinishRole
import app.yomu.core.ui.components.GlassPill
import app.yomu.core.ui.components.LocalSettingsStyle
import app.yomu.core.ui.components.PreferenceItem
import app.yomu.core.ui.components.PreferenceSwitch
import app.yomu.core.ui.components.SettingsGroup
import app.yomu.core.ui.components.SheetRowDivider
import app.yomu.core.ui.components.SheetSectionHeader
import app.yomu.core.ui.components.SheetTitle
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.core.ui.components.YomuSheet
import app.yomu.core.ui.components.glassFinish
import app.yomu.core.ui.components.motionSpec
import app.yomu.core.ui.components.pressPulse
import app.yomu.core.ui.components.selectionLift
import app.yomu.core.ui.theme.Dimens
import kotlin.math.roundToInt

/** Category of an active or connected audio playback endpoint. */
internal enum class AudioOutputKind {
    SPEAKER,
    BLUETOOTH,
    HEADPHONES,
    USB,
    OTHER,
}

/** Snapshot of one audio playback device from [AudioManager]. */
internal data class AudioOutputDevice(
    val id: Int,
    val label: String?,
    val kind: AudioOutputKind,
    val active: Boolean,
)

/** Current active audio route and list of available output sinks. */
internal data class AudioOutputState(
    val active: AudioOutputDevice,
    val devices: List<AudioOutputDevice>,
)

@Composable
internal fun rememberAudioOutputState(): AudioOutputState {
    val context = LocalContext.current
    val manager = remember(context) { context.getSystemService(AudioManager::class.java) }
    var state by remember(manager) { mutableStateOf(queryAudioOutput(manager)) }
    DisposableEffect(manager) {
        if (manager == null) return@DisposableEffect onDispose {}
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                state = queryAudioOutput(manager)
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                state = queryAudioOutput(manager)
            }
        }
        manager.registerAudioDeviceCallback(callback, null)
        onDispose { manager.unregisterAudioDeviceCallback(callback) }
    }
    return state
}

internal fun AudioOutputKind.icon(): ImageVector = when (this) {
    AudioOutputKind.SPEAKER -> Icons.Default.Speaker
    AudioOutputKind.BLUETOOTH -> Icons.Default.BluetoothAudio
    AudioOutputKind.HEADPHONES -> Icons.Default.Headphones
    AudioOutputKind.USB -> Icons.Default.Usb
    AudioOutputKind.OTHER -> Icons.AutoMirrored.Filled.VolumeUp
}

@Composable
internal fun AudioOutputDevice.displayName(): String = when (kind) {
    AudioOutputKind.SPEAKER -> stringResource(R.string.audio_output_speaker)
    AudioOutputKind.BLUETOOTH -> label ?: stringResource(R.string.audio_output_bluetooth)
    AudioOutputKind.HEADPHONES -> label ?: stringResource(R.string.audio_output_headphones)
    AudioOutputKind.USB -> label ?: stringResource(R.string.audio_output_usb)
    AudioOutputKind.OTHER -> label ?: stringResource(R.string.audio_output_other)
}

/** Opens Android 14+'s system media output switcher when available. */
internal fun openSystemOutputSwitcher(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return false
    return showSystemOutputSwitcherApi34(context)
}

@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
private fun showSystemOutputSwitcherApi34(context: Context): Boolean = runCatching {
    MediaRouter2.getInstance(context).showSystemOutputSwitcher()
}.getOrDefault(false)

/** Compact pill displaying the active audio route in the bottom player bar. */
@Composable
internal fun AudioOutputPill(
    output: AudioOutputState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    soundEffectsActive: Boolean = false,
) {
    val label = output.active.displayName()
    val highlighted = output.active.kind != AudioOutputKind.SPEAKER || soundEffectsActive
    val contentTint by animateColorAsState(
        targetValue = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        animationSpec = motionSpec(tween(220, easing = GlassEase)),
        label = "audio-output-pill-tint",
    )
    GlassPill(
        onClick = onClick,
        selected = highlighted,
        contentColor = contentTint,
        modifier = modifier.widthIn(max = 196.dp),
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                output.active.kind.icon(),
                contentDescription = stringResource(R.string.audio_output),
                modifier = Modifier.size(18.dp).selectionLift(highlighted),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (soundEffectsActive) {
                Box(
                    Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
        }
    }
}

/** Yomu Glass sheet for inspecting the active output route, volume and playback sound toggles. */
@Composable
internal fun AudioOutputSheet(
    output: AudioOutputState,
    skipSilence: Boolean,
    gainEnabled: Boolean,
    onToggleSkipSilence: () -> Unit,
    onToggleGain: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val manager = remember(context) { context.getSystemService(AudioManager::class.java) }
    val maxVolume = remember(manager) { manager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 15 }
    val initialVolume = remember(manager) { manager?.getStreamVolume(AudioManager.STREAM_MUSIC)?.toFloat() ?: maxVolume.toFloat() }
    var volumeSlider by remember(initialVolume) { mutableFloatStateOf(initialVolume) }

    YomuSheet(onDismiss = onDismiss) {
        SheetTitle(stringResource(R.string.audio_output), subtitle = output.active.displayName())
        FilterActionOverlay(
            modifier = Modifier.weight(1f, fill = false),
            action = { backdrop ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    GlassButton(
                        accent = true,
                        backdrop = backdrop,
                        onClick = {
                            if (!openSystemOutputSwitcher(context)) openBluetoothSettings(context)
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = Dimens.touch),
                    ) {
                        Icon(Icons.Default.SpeakerGroup, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text(stringResource(R.string.audio_output_system))
                    }
                } else {
                    GlassButton(
                        accent = true,
                        backdrop = backdrop,
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(app.yomu.core.ui.R.string.done))
                    }
                }
            },
        ) { bottom, backdrop ->
            Column(Modifier.hazeSource(backdrop).verticalScroll(rememberScrollState()).padding(bottom = bottom)) {
                SheetSectionHeader(stringResource(R.string.audio_output_active))
                SettingsGroup {
                    output.devices.forEachIndexed { index, device ->
                        if (index > 0) SheetRowDivider()
                        OutputDeviceRow(device) {
                            if (!openSystemOutputSwitcher(context)) {
                                openBluetoothSettings(context)
                            }
                        }
                    }
                }

                if (manager != null) {
                    SheetSectionHeader(stringResource(R.string.audio_volume), Modifier.padding(top = Dimens.s))
                    SettingsGroup {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.s),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                            ExpressiveSlider(
                                value = (volumeSlider / maxVolume).coerceIn(0f, 1f),
                                onValueChange = { fraction ->
                                    val nextStep = (fraction * maxVolume).roundToInt().coerceIn(0, maxVolume)
                                    volumeSlider = nextStep.toFloat()
                                    runCatching { manager.setStreamVolume(AudioManager.STREAM_MUSIC, nextStep, 0) }
                                },
                                valueRange = 0f..1f,
                                valueLabel = { "${((volumeSlider / maxVolume) * 100).roundToInt()}%" },
                                compact = true,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                SheetSectionHeader(stringResource(R.string.audio_sound_options), Modifier.padding(top = Dimens.s))
                CompositionLocalProvider(LocalSettingsStyle provides true) {
                    SettingsGroup {
                        PreferenceSwitch(
                            title = stringResource(R.string.audio_skip_silence),
                            checked = skipSilence,
                            onCheckedChange = { onToggleSkipSilence() },
                            icon = Icons.Default.GraphicEq,
                        )
                        SheetRowDivider()
                        PreferenceSwitch(
                            title = stringResource(R.string.audio_gain),
                            checked = gainEnabled,
                            onCheckedChange = { onToggleGain() },
                            icon = Icons.Default.GraphicEq,
                        )
                    }

                    SettingsGroup {
                        PreferenceItem(
                            title = stringResource(R.string.audio_output_bluetooth_settings),
                            icon = Icons.Default.BluetoothAudio,
                            onClick = {
                                openBluetoothSettings(context)
                                onDismiss()
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OutputDeviceRow(device: AudioOutputDevice, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val active = device.active
    val interaction = remember { MutableInteractionSource() }
    val bg by animateColorAsState(
        targetValue = if (active) colors.primary.copy(alpha = 0.12f) else Color.Transparent,
        animationSpec = motionSpec(tween(220, easing = GlassEase)),
        label = "output-device-bg",
    )
    val iconTint by animateColorAsState(
        targetValue = if (active) colors.primary else colors.onSurfaceVariant,
        animationSpec = motionSpec(tween(220, easing = GlassEase)),
        label = "output-device-tint",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .pressPulse(interaction)
            .heightIn(min = Dimens.touch)
            .clickable(interactionSource = interaction, indication = androidx.compose.foundation.LocalIndication.current, role = Role.Button, onClick = onClick)
            .padding(horizontal = Dimens.l, vertical = Dimens.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.m),
    ) {
        Box(
            Modifier.size(36.dp).glassFinish(GlassFinishRole.Tool, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                device.kind.icon(),
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp).selectionLift(active),
            )
        }
        Text(
            device.displayName(),
            style = MaterialTheme.typography.bodyLarge,
            color = if (active) colors.primary else colors.onSurface,
            fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
            modifier = Modifier.weight(1f),
        )
        AnimatedCheckIcon(visible = active, tint = colors.primary, modifier = Modifier.size(20.dp))
    }
}

private fun openBluetoothSettings(context: Context) {
    runCatching {
        context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

private fun queryAudioOutput(manager: AudioManager?): AudioOutputState {
    if (manager == null) {
        val fallback = AudioOutputDevice(id = -1, label = null, kind = AudioOutputKind.SPEAKER, active = true)
        return AudioOutputState(fallback, listOf(fallback))
    }
    val allOutputs = manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).filter { isMediaSink(it.type) }
    val activeIds = queryActiveIdsApi33(manager)
    val preferred = if (activeIds.isNotEmpty()) {
        allOutputs.firstOrNull { it.id in activeIds }
    } else {
        allOutputs.maxByOrNull { kindPriority(deviceKind(it.type)) }
    }
    val preferredKey = preferred?.let { deviceKind(it.type) to deviceLabel(it) }
    val rawMapped = allOutputs
        .sortedByDescending { (it.id == preferred?.id) || (it.id in activeIds) }
        .distinctBy { deviceKind(it.type) to deviceLabel(it) }
        .map { info ->
            val kind = deviceKind(info.type)
            val label = deviceLabel(info)
            AudioOutputDevice(
                id = info.id,
                label = label,
                kind = kind,
                active = preferredKey == (kind to label),
            )
        }
        .sortedWith(compareByDescending<AudioOutputDevice> { it.active }.thenByDescending { kindPriority(it.kind) })
    val mapped = if (rawMapped.isNotEmpty() && rawMapped.none { it.active }) {
        rawMapped.mapIndexed { idx, dev -> if (idx == 0) dev.copy(active = true) else dev }
    } else {
        rawMapped
    }
    val list = mapped.ifEmpty {
        listOf(AudioOutputDevice(id = 0, label = null, kind = AudioOutputKind.SPEAKER, active = true))
    }
    val activeDevice = list.firstOrNull { it.active } ?: list.first()
    return AudioOutputState(active = activeDevice, devices = list)
}

private fun queryActiveIdsApi33(manager: AudioManager): Set<Int> {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return emptySet()
    return fetchActiveDeviceIdsApi33(manager)
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun fetchActiveDeviceIdsApi33(manager: AudioManager): Set<Int> {
    val attrs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()
    return runCatching { manager.getAudioDevicesForAttributes(attrs).map { it.id }.toSet() }.getOrDefault(emptySet())
}

private fun deviceLabel(info: AudioDeviceInfo): String? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
    val raw = info.productName?.toString()?.trim().orEmpty()
    if (raw.isEmpty() || raw.equals(Build.MODEL, ignoreCase = true)) return null
    return raw
}

private fun isMediaSink(type: Int): Boolean = when (type) {
    AudioDeviceInfo.TYPE_TELEPHONY,
    AudioDeviceInfo.TYPE_BUILTIN_EARPIECE,
    -> false
    else -> true
}

private fun deviceKind(type: Int): AudioOutputKind = when (type) {
    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
    AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
    AudioDeviceInfo.TYPE_HEARING_AID,
    BLE_HEADSET_TYPE,
    BLE_SPEAKER_TYPE,
    -> AudioOutputKind.BLUETOOTH
    AudioDeviceInfo.TYPE_WIRED_HEADSET,
    AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
    -> AudioOutputKind.HEADPHONES
    AudioDeviceInfo.TYPE_USB_DEVICE,
    AudioDeviceInfo.TYPE_USB_HEADSET,
    AudioDeviceInfo.TYPE_USB_ACCESSORY,
    -> AudioOutputKind.USB
    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> AudioOutputKind.SPEAKER
    else -> AudioOutputKind.OTHER
}

private fun kindPriority(kind: AudioOutputKind): Int = when (kind) {
    AudioOutputKind.BLUETOOTH -> 4
    AudioOutputKind.USB -> 3
    AudioOutputKind.HEADPHONES -> 2
    AudioOutputKind.OTHER -> 1
    AudioOutputKind.SPEAKER -> 0
}

private const val BLE_HEADSET_TYPE = 26
private const val BLE_SPEAKER_TYPE = 27
