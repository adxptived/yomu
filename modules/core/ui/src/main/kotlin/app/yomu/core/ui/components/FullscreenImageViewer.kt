package app.yomu.core.ui.components

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import app.yomu.core.ui.theme.Dimens
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import app.yomu.core.ui.R
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.saket.telephoto.zoomable.coil3.ZoomableAsyncImage
import me.saket.telephoto.zoomable.rememberZoomableImageState
import me.saket.telephoto.zoomable.rememberZoomableState

/** A single image entry shown inside [FullscreenImageViewer]. */
data class ImageViewerItem(
    val model: Any?,
    val label: String? = null,
    val title: String? = null,
)

/**
 * Unified full-screen image viewer with pinch-to-zoom, double-tap zoom, panning,
 * vertical swipe-to-dismiss, image resolution badge, save to gallery, share,
 * and an optional switcher (e.g. source cover vs tracker cover).
 */
@Composable
fun FullscreenImageViewer(
    model: Any?,
    contentDescription: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    items: List<ImageViewerItem> = emptyList(),
    initialIndex: Int = 0,
    allowSaveAndShare: Boolean = true,
) {
    val effectiveItems = remember(items, model, contentDescription) {
        if (items.isNotEmpty()) items
        else listOf(ImageViewerItem(model = model, title = contentDescription))
    }
    var selectedIndex by rememberSaveable(effectiveItems.size, initialIndex) {
        mutableIntStateOf(initialIndex.coerceIn(0, (effectiveItems.size - 1).coerceAtLeast(0)))
    }
    val currentItem = effectiveItems.getOrElse(selectedIndex) { effectiveItems.first() }
    val currentModel = currentItem.model
    val currentTitle = currentItem.title ?: contentDescription

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val reduceMotion = LocalReduceMotion.current
    val density = LocalDensity.current
    val dismissThresholdPx = with(density) { 140.dp.toPx() }

    val zoomState = rememberZoomableState()
    val imageState = rememberZoomableImageState(zoomState)
    val offsetY = remember { Animatable(0f) }
    var resolution by remember(currentModel) { mutableStateOf<Pair<Int, Int>?>(null) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(selectedIndex) {
        zoomState.resetZoom(animationSpec = if (reduceMotion) androidx.compose.animation.core.snap() else spring())
    }

    LaunchedEffect(currentModel) {
        resolution = null
        if (currentModel == null) return@LaunchedEffect
        val size = withContext(Dispatchers.IO) {
            resolveImageSize(context, currentModel)
        }
        resolution = size
    }

    val isZoomedIn = (zoomState.zoomFraction ?: 0f) > 0.02f
    val currentOnDismiss by androidx.compose.runtime.rememberUpdatedState(onDismiss)
    val dismissProgress = (abs(offsetY.value) / (dismissThresholdPx * 2.2f)).coerceIn(0f, 1f)
    val backdropAlpha = (1f - dismissProgress * 0.75f).coerceIn(0.25f, 1f)

    GlassDialogWindow(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = backdropAlpha))
                .pointerInput(isZoomedIn, dismissThresholdPx, reduceMotion) {
                    if (isZoomedIn) return@pointerInput
                    detectVerticalDragGestures(
                        onDragEnd = {
                            if (abs(offsetY.value) >= dismissThresholdPx) {
                                currentOnDismiss()
                            } else {
                                scope.launch {
                                    if (reduceMotion) offsetY.snapTo(0f)
                                    else offsetY.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                                }
                            }
                        },
                        onDragCancel = {
                            scope.launch {
                                if (reduceMotion) offsetY.snapTo(0f)
                                else offsetY.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                            }
                        },
                        onVerticalDrag = { _, dragAmount ->
                            scope.launch {
                                offsetY.snapTo(offsetY.value + dragAmount)
                            }
                        },
                    )
                },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .offset { IntOffset(0, offsetY.value.roundToInt()) }
                    .graphicsLayer {
                        val scale = 1f - (dismissProgress * 0.12f)
                        scaleX = scale
                        scaleY = scale
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (currentModel != null) {
                    ZoomableAsyncImage(
                        model = currentModel,
                        state = imageState,
                        contentDescription = currentTitle,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    CoverImage(null, currentTitle, Modifier.fillMaxSize())
                }
            }

            // Top bar: resolution pill + close button aligned with standard topBarRow()
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .topBarRow()
                    .graphicsLayer { alpha = (1f - dismissProgress * 1.4f).coerceIn(0f, 1f) },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                resolution?.let { (w, h) ->
                    Box(
                        modifier = Modifier.padding(start = Dimens.m).glassFinish(GlassFinishRole.Tool, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "${w} × ${h}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                } ?: Spacer(Modifier.width(1.dp))

                GlassIconButton(onClick = onDismiss) {
                    Icon(ActionIcons.Close, stringResource(R.string.close), tint = Color.White)
                }
            }

            // Bottom controls: optional switcher + save/share buttons
            val hasSwitcher = effectiveItems.size > 1
            val hasActions = allowSaveAndShare && currentModel != null
            if (hasSwitcher || hasActions) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .graphicsLayer { alpha = (1f - dismissProgress * 1.4f).coerceIn(0f, 1f) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (hasSwitcher) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            effectiveItems.forEachIndexed { idx, item ->
                                val selected = idx == selectedIndex
                                val label = item.label ?: "${idx + 1}"
                                GlassPill(
                                    onClick = { selectedIndex = idx },
                                    selected = selected,
                                    accent = selected,
                                    contentColor = if (selected) glassAccentContentColor() else Color.White,
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                    )
                                }
                            }
                        }
                    }

                    if (hasActions) {
                        val savedMsg = stringResource(R.string.image_saved_to_gallery)
                        val saveFailedMsg = stringResource(R.string.image_save_failed)
                        val shareFailedMsg = stringResource(R.string.image_share_failed)
                        val shareTitle = stringResource(R.string.share)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            GlassPill(
                                onClick = {
                                    if (busy || currentModel == null) return@GlassPill
                                    busy = true
                                    scope.launch {
                                        val ok = try {
                                            saveImageToGallery(context, currentModel, currentTitle)
                                        } finally {
                                            busy = false
                                        }
                                        Toast.makeText(context, if (ok) savedMsg else saveFailedMsg, Toast.LENGTH_SHORT).show()
                                    }
                                },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    if (busy) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = Color.White,
                                        )
                                    } else {
                                        Icon(
                                            Icons.Outlined.Download,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    Text(
                                        text = stringResource(R.string.image_save_to_gallery),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White,
                                    )
                                }
                            }

                            GlassPill(
                                onClick = {
                                    if (busy || currentModel == null) return@GlassPill
                                    busy = true
                                    scope.launch {
                                        val ok = try {
                                            shareImage(context, currentModel, currentTitle, shareTitle)
                                        } finally {
                                            busy = false
                                        }
                                        if (!ok) {
                                            Toast.makeText(context, shareFailedMsg, Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        Icons.Outlined.Share,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = stringResource(R.string.share),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private suspend fun resolveImageSize(context: Context, model: Any): Pair<Int, Int>? = withContext(Dispatchers.IO) {
    if (model is File && model.exists()) {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(model.absolutePath, opts)
        if (opts.outWidth > 0 && opts.outHeight > 0) return@withContext opts.outWidth to opts.outHeight
    }
    if (model is Uri) {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching {
            context.contentResolver.openInputStream(model)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            }
        }
        if (opts.outWidth > 0 && opts.outHeight > 0) return@withContext opts.outWidth to opts.outHeight
    }
    runCatching {
        val loader = SingletonImageLoader.get(context)
        val req = ImageRequest.Builder(context)
            .data(model)
            .build()
        val result = loader.execute(req)
        if (result is SuccessResult) {
            val w = result.image.width
            val h = result.image.height
            if (w > 0 && h > 0) w to h else null
        } else null
    }.getOrNull()
}

private const val MAX_DECODED_IMAGE_PIXELS = 16_000_000L

private fun computeSampleSize(width: Int, height: Int, maxPixels: Long = MAX_DECODED_IMAGE_PIXELS): Int {
    if (width <= 0 || height <= 0) return 1
    var sample = 1
    while ((width.toLong() / sample) * (height.toLong() / sample) > maxPixels) {
        sample *= 2
    }
    return sample
}

private suspend fun loadBitmap(context: Context, model: Any): Bitmap? = withContext(Dispatchers.IO) {
    if (model is File && model.exists()) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(model.absolutePath, bounds)
        val opts = BitmapFactory.Options().apply { inSampleSize = computeSampleSize(bounds.outWidth, bounds.outHeight) }
        return@withContext BitmapFactory.decodeFile(model.absolutePath, opts)
    }
    if (model is Uri) {
        return@withContext runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(model)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val opts = BitmapFactory.Options().apply { inSampleSize = computeSampleSize(bounds.outWidth, bounds.outHeight) }
            context.contentResolver.openInputStream(model)?.use { BitmapFactory.decodeStream(it, null, opts) }
        }.getOrNull()
    }
    runCatching {
        val loader = SingletonImageLoader.get(context)
        val req = ImageRequest.Builder(context)
            .data(model)
            .allowHardware(false)
            .build()
        val result = loader.execute(req)
        if (result is SuccessResult) result.image.toBitmap() else null
    }.getOrNull()
}

private fun sanitizeFileName(raw: String): String {
    val cleaned = raw.replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_").trim('_')
    return (cleaned.ifBlank { "yomu_image" }).take(60)
}

suspend fun saveImageToGallery(context: Context, model: Any, title: String): Boolean =
    withContext(Dispatchers.IO) {
        val bitmap = loadBitmap(context, model) ?: return@withContext false
        val name = "${sanitizeFileName(title)}_${System.currentTimeMillis()}.png"
        runCatching {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, name)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Yomu")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@withContext false
            resolver.openOutputStream(uri)?.use { out ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                    resolver.delete(uri, null, null)
                    return@withContext false
                }
            } ?: run {
                resolver.delete(uri, null, null)
                return@withContext false
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            true
        }.getOrDefault(false)
    }

suspend fun shareImage(context: Context, model: Any, title: String, chooserTitle: String): Boolean =
    withContext(Dispatchers.IO) {
        val bitmap = loadBitmap(context, model) ?: return@withContext false
        val file = runCatching {
            val dir = File(context.cacheDir, "shared_images").apply { mkdirs() }
            val outFile = File(dir, "${sanitizeFileName(title)}.png")
            FileOutputStream(outFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            outFile
        }.getOrNull() ?: return@withContext false
        val uri = runCatching {
            FileProvider.getUriForFile(context, context.packageName + ".files", file)
        }.getOrNull() ?: return@withContext false
        withContext(Dispatchers.Main) {
            runCatching {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(intent, chooserTitle))
                true
            }.getOrDefault(false)
        }
    }
