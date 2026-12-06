package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.BurstMode
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.FaceRetouchingNatural
import androidx.compose.material.icons.rounded.FilterVintage
import androidx.compose.material.icons.rounded.GifBox
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Healing
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LayersClear
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.SentimentSatisfiedAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewColumn
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.StudioToolId
import com.example.domain.model.ToolCategory
import com.example.ui.theme.CatAiColor
import com.example.ui.theme.CatCompressColor
import com.example.ui.theme.CatConvertColor
import com.example.ui.theme.CatCreateColor
import com.example.ui.theme.CatEditColor
import com.example.ui.theme.CatUtilityColor
import com.example.ui.theme.StudioCanvasCheckerDark
import com.example.ui.theme.StudioCanvasCheckerLight
import kotlin.math.roundToInt

fun toolIconFor(id: StudioToolId): ImageVector = when (id) {
    StudioToolId.EDITOR_PRO -> Icons.Rounded.AutoFixHigh
    StudioToolId.CROP_TRANSFORM -> Icons.Rounded.Crop
    StudioToolId.COLOR_CURVES -> Icons.Rounded.Tune
    StudioToolId.FILTERS_LUT -> Icons.Rounded.FilterVintage
    StudioToolId.BLUR_REDACT -> Icons.Rounded.BlurOn
    StudioToolId.DRAW_SHAPES -> Icons.Rounded.Draw
    StudioToolId.TEXT_STICKERS -> Icons.Rounded.Title
    StudioToolId.WATERMARK_STUDIO -> Icons.Rounded.WaterDrop
    StudioToolId.SOCIAL_RESIZE -> Icons.Rounded.Share
    StudioToolId.FORMAT_CONVERTER -> Icons.Rounded.SwapHoriz
    StudioToolId.TARGET_COMPRESSOR -> Icons.Rounded.Compress
    StudioToolId.IMAGE_TO_PDF, StudioToolId.PDF_TO_IMAGES -> Icons.Rounded.PictureAsPdf
    StudioToolId.AI_BG_REMOVER -> Icons.Rounded.LayersClear
    StudioToolId.AI_OBJECT_REMOVER -> Icons.Rounded.Healing
    StudioToolId.AI_UPSCALER -> Icons.Rounded.HighQuality
    StudioToolId.AI_DENOISE -> Icons.Rounded.AutoAwesome
    StudioToolId.AI_FACE_ENHANCE -> Icons.Rounded.FaceRetouchingNatural
    StudioToolId.AI_COLORIZE -> Icons.Rounded.Palette
    StudioToolId.AI_OCR -> Icons.Rounded.TextFields
    StudioToolId.AI_AUTO_CAPTION -> Icons.Rounded.AutoAwesome
    StudioToolId.CREATE_COLLAGE -> Icons.Rounded.GridView
    StudioToolId.CREATE_MEME -> Icons.Rounded.SentimentSatisfiedAlt
    StudioToolId.CREATE_LONG_STITCH -> Icons.Rounded.ViewColumn
    StudioToolId.CREATE_GIF_MAKER -> Icons.Rounded.GifBox
    StudioToolId.CREATE_PASSPORT_ID -> Icons.Rounded.Badge
    StudioToolId.CREATE_SIGNATURE -> Icons.Rounded.Draw
    StudioToolId.CREATE_STICKER -> Icons.Rounded.BurstMode
    StudioToolId.CREATE_APP_ICON -> Icons.Rounded.Image
    StudioToolId.UTIL_EXIF -> Icons.Rounded.Lock
    StudioToolId.UTIL_PALETTE -> Icons.Rounded.Palette
    StudioToolId.UTIL_QR_SCAN -> Icons.Rounded.QrCodeScanner
    StudioToolId.UTIL_QR_GEN -> Icons.Rounded.QrCode2
    StudioToolId.UTIL_COMPARE -> Icons.Rounded.Compare
    StudioToolId.UTIL_IMAGE_INFO -> Icons.Rounded.Info
    StudioToolId.UTIL_WALLPAPER -> Icons.Rounded.Wallpaper
    StudioToolId.UTIL_BATCH_RENAME -> Icons.Rounded.DriveFileRenameOutline
}

fun categoryAccentColor(category: ToolCategory): Color = when (category) {
    ToolCategory.EDIT -> CatEditColor
    ToolCategory.CONVERT -> CatConvertColor
    ToolCategory.COMPRESS -> CatCompressColor
    ToolCategory.AI -> CatAiColor
    ToolCategory.CREATE -> CatCreateColor
    ToolCategory.UTILITIES -> CatUtilityColor
}

@Composable
fun OfflinePrivacyBadge(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f),
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Shield,
                contentDescription = null,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = stringResource(R.string.offline_badge),
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}

@Composable
fun CheckerboardBackground(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val cell = 12.dp.toPx()
        val cols = (size.width / cell).toInt() + 1
        val rows = (size.height / cell).toInt() + 1
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val dark = (r + c) % 2 == 0
                drawRect(
                    color = if (dark) StudioCanvasCheckerDark else StudioCanvasCheckerLight,
                    topLeft = Offset(c * cell, r * cell),
                    size = Size(cell, cell)
                )
            }
        }
    }
}

@Composable
fun BeforeAfterCompareSlider(
    beforeBitmap: Bitmap,
    afterBitmap: Bitmap,
    modifier: Modifier = Modifier
) {
    var splitFraction by remember { mutableFloatStateOf(0.5f) }
    val beforeImg = remember(beforeBitmap) { beforeBitmap.asImageBitmap() }
    val afterImg = remember(afterBitmap) { afterBitmap.asImageBitmap() }
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clipToBounds()
            .semantics { contentDescription = "Before and after comparison slider" }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    splitFraction = (change.position.x / size.width.toFloat()).coerceIn(0.05f, 0.95f)
                }
            }
    ) {
        val widthPx = with(density) { maxWidth.toPx() }
        CheckerboardBackground(Modifier.fillMaxSize())

        // After image full
        Image(
            bitmap = afterImg,
            contentDescription = "Edited result",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )

        // Before image clipped to left of splitFraction
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val clipX = size.width * splitFraction
                clipRect(right = clipX) {
                    val scale = minOf(size.width / beforeImg.width, size.height / beforeImg.height)
                    val dw = beforeImg.width * scale
                    val dh = beforeImg.height * scale
                    val dx = (size.width - dw) * 0.5f
                    val dy = (size.height - dh) * 0.5f
                    drawImage(
                        image = beforeImg,
                        dstOffset = androidx.compose.ui.unit.IntOffset(dx.roundToInt(), dy.roundToInt()),
                        dstSize = androidx.compose.ui.unit.IntSize(dw.roundToInt(), dh.roundToInt())
                    )
                }
            }
        }

        // Divider line & draggable handle
        val dividerX = (widthPx * splitFraction).roundToInt()
        val halfHandlePx = with(density) { 18.dp.toPx() }.roundToInt()
        Box(
            modifier = Modifier
                .offset { IntOffset(dividerX - halfHandlePx, 0) }
                .fillMaxHeight()
                .width(36.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(2.5.dp)
                    .background(Color.White.copy(alpha = 0.92f))
            )
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shadowElevation = 6.dp,
                modifier = Modifier.size(34.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Compare,
                        contentDescription = "Drag to compare",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Labels
        Surface(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(12.dp),
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.65f)
        ) {
            Text(
                text = "BEFORE",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
        Surface(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f)
        ) {
            Text(
                text = "AFTER",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
fun ExpressiveLoadingIndicator(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary
) {
    val transition = rememberInfiniteTransition(label = "expressive_loader")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "loader_rot"
    )
    val morphPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "loader_morph"
    )

    Canvas(modifier = modifier.size(44.dp)) {
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val baseRadius = size.minDimension * 0.38f
        val lobes = 7
        val amp = baseRadius * (0.14f + 0.08f * sin(morphPhase))
        val path = Path()
        val steps = 72
        for (i in 0..steps) {
            val theta = (i.toFloat() / steps) * 2f * PI.toFloat()
            val r = baseRadius + amp * cos(lobes * theta + morphPhase)
            val x = cx + r * cos(theta)
            val y = cy + r * sin(theta)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        rotate(degrees = rotation) {
            drawPath(path = path, color = color)
        }
    }
}

@Composable
fun ExpressiveWavyProgressIndicator(
    progress: () -> Float,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.surfaceVariant
) {
    val transition = rememberInfiniteTransition(label = "wavy_progress")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(10.dp)
    ) {
        val frac = progress().coerceIn(0f, 1f)
        val midY = size.height * 0.5f
        val strokePx = 4.dp.toPx()
        drawLine(
            color = trackColor,
            start = Offset(0f, midY),
            end = Offset(size.width, midY),
            strokeWidth = strokePx,
            cap = StrokeCap.Round
        )
        val activeW = size.width * frac
        if (activeW > 1f) {
            val path = Path()
            val amp = if (frac in 0.02f..0.98f) 2.2.dp.toPx() else 0f
            val waveLen = 18.dp.toPx()
            val segments = (activeW / 3f).toInt().coerceAtLeast(8)
            for (i in 0..segments) {
                val x = (i.toFloat() / segments) * activeW
                val y = midY + amp * sin((x / waveLen) * 2f * PI.toFloat() - phase)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(
                path = path,
                color = color,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpressiveLargeTopAppBar(
    title: @Composable () -> Unit,
    subtitle: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    scrollBehavior: TopAppBarScrollBehavior? = null
) {
    LargeTopAppBar(
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                title()
                if (subtitle != null) {
                    androidx.compose.material3.ProvideTextStyle(
                        value = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    ) {
                        subtitle()
                    }
                }
            }
        },
        actions = actions,
        scrollBehavior = scrollBehavior
    )
}

@Composable
fun ExpressiveFloatingToolbar(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 6.dp,
        shadowElevation = 6.dp
    ) {
        Box(modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) {
            content()
        }
    }
}

@Composable
fun ExpressiveLoadingOverlay(
    modifier: Modifier = Modifier,
    message: String = stringResource(R.string.processing)
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f)
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 8.dp
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ExpressiveLoadingIndicator(modifier = Modifier.size(48.dp))
                    Text(
                        text = message,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}
