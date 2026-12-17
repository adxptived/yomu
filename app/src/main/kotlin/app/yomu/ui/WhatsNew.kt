package app.yomu.ui

import androidx.annotation.ArrayRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import app.yomu.core.ui.components.YomuSheet
import androidx.compose.material3.Text
import app.yomu.core.ui.components.GlassPill
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.yomu.R
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.LocalSheetDismiss
import app.yomu.core.ui.theme.Dimens
import app.yomu.feature.settings.ProjectLinks

/** Highlights of one release for the "What's new" sheet. */
@Immutable
data class WhatsNew(val versionCode: Long, val version: String, @ArrayRes val items: Int)

/**
 * Newest first. Every release adds its line here and its string array `whats_new_<version>` (see docs/RELEASING.md);
 * the sheet shows the releases newer than the one the user saw last, once, after the update.
 */
val WHATS_NEW = listOf(
    WhatsNew(46, "3.0.1", R.array.whats_new_3_0_1),
    WhatsNew(45, "3.0.0", R.array.whats_new_3_0_0),
    WhatsNew(44, "2.21.0", R.array.whats_new_2_21_0),
    WhatsNew(43, "2.20.0", R.array.whats_new_2_20_0),
    WhatsNew(42, "2.19.0", R.array.whats_new_2_19_0),
    WhatsNew(41, "2.18.0", R.array.whats_new_2_18_0),
    WhatsNew(40, "2.17.0", R.array.whats_new_2_17_0),
    WhatsNew(39, "2.16.0", R.array.whats_new_2_16_0),
    WhatsNew(38, "2.15.0", R.array.whats_new_2_15_0),
    WhatsNew(37, "2.14.0", R.array.whats_new_2_14_0),
    WhatsNew(36, "2.13.0", R.array.whats_new_2_13_0),
    WhatsNew(35, "2.12.0", R.array.whats_new_2_12_0),
    WhatsNew(34, "2.11.1", R.array.whats_new_2_11_1),
    WhatsNew(33, "2.11.0", R.array.whats_new_2_11_0),
    WhatsNew(32, "2.10.0", R.array.whats_new_2_10_0),
    WhatsNew(31, "2.9.4", R.array.whats_new_2_9_4),
    WhatsNew(28, "2.9.1", R.array.whats_new_2_9_1),
    WhatsNew(27, "2.8.0", R.array.whats_new_2_8_0),
    WhatsNew(26, "2.7.0", R.array.whats_new_2_7_0),
    WhatsNew(25, "2.6.0", R.array.whats_new_2_6_0),
    WhatsNew(24, "2.5.0", R.array.whats_new_2_5_0),
    WhatsNew(23, "2.4.0", R.array.whats_new_2_4_0),
    WhatsNew(22, "2.3.0", R.array.whats_new_2_3_0),
    WhatsNew(21, "2.2.0", R.array.whats_new_2_2_0),
    WhatsNew(20, "2.1.1", R.array.whats_new_2_1_1),
    WhatsNew(19, "2.1.0", R.array.whats_new_2_1_0),
    WhatsNew(18, "2.0.6", R.array.whats_new_2_0_6),
    WhatsNew(17, "2.0.5", R.array.whats_new_2_0_5),
    WhatsNew(16, "2.0.4", R.array.whats_new_2_0_4),
    WhatsNew(15, "2.0.3", R.array.whats_new_2_0_3),
    WhatsNew(14, "2.0.2", R.array.whats_new_2_0_2),
    WhatsNew(13, "2.0.1", R.array.whats_new_2_0_1),
    WhatsNew(12, "2.0.0", R.array.whats_new_2_0_0),
    WhatsNew(11, "1.9.0", R.array.whats_new_1_9_0),
    WhatsNew(10, "1.8.0", R.array.whats_new_1_8_0),
    WhatsNew(9, "1.7.0", R.array.whats_new_1_7_0),
)

/**
 * What the sheet shows after updating from [seen] to [current]: the releases in between, newest first.
 * [seen] 0 means an update from 1.6.0 or older, which did not remember it: the previous version is unknown, so only
 * [current] is shown rather than releases the user may have had for months.
 */
fun whatsNewSince(seen: Long, current: Long, all: List<WhatsNew> = WHATS_NEW): List<WhatsNew> = when {
    seen >= current -> emptyList()
    seen <= 0 -> all.filter { it.versionCode == current }
    else -> all.filter { it.versionCode in (seen + 1)..current }
}

@Composable
fun WhatsNewSheet(releases: List<WhatsNew>, onDismiss: () -> Unit) {
    val uri = LocalUriHandler.current
    YomuSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = Dimens.l)) {
            Text(stringResource(R.string.whats_new_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            Column(
                Modifier.weight(1f, fill = false).heightIn(max = 460.dp).verticalScroll(rememberScrollState()).padding(top = Dimens.m),
                verticalArrangement = Arrangement.spacedBy(Dimens.m),
            ) {
                releases.forEach { release ->
                    Text(release.version, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    stringArrayResource(release.items).forEach { line -> WhatsNewLine(line) }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(top = Dimens.l),
                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassPill(
                    onClick = { runCatching { uri.openUri(ProjectLinks.RELEASES_URL) } },
                    modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                ) {
                    Text(
                        stringResource(R.string.whats_new_all),
                        modifier = Modifier.padding(horizontal = Dimens.s),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                val hide = LocalSheetDismiss.current ?: onDismiss
                GlassButton(accent = true, onClick = hide, modifier = Modifier.weight(1f).heightIn(min = 44.dp)) {
                    Text(stringResource(R.string.whats_new_ok))
                }
            }
        }
    }
}

@Composable
private fun WhatsNewLine(text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.m)) {
        Box(Modifier.padding(top = 7.dp).size(6.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
        Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    }
}


