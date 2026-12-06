package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.FilterVintage
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.model.DrawToolMode
import com.example.domain.model.NormPoint
import com.example.ui.components.CheckerboardBackground
import com.example.ui.components.ExpressiveFloatingToolbar
import com.example.ui.components.ExpressiveLoadingIndicator
import com.example.ui.components.ExpressiveLoadingOverlay
import com.example.ui.theme.StudioCanvasBackdrop
import com.example.ui.viewmodel.EditorTab
import com.example.ui.viewmodel.EditorViewModel
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun EditorScreen(
    uriString: String,
    projectId: Long,
    initialTab: Int,
    widthSizeClass: WindowWidthSizeClass,
    hapticsEnabled: Boolean,
    onBack: () -> Unit,
    onExport: () -> Unit,
    viewModel: EditorViewModel = hiltViewModel()
) {
    LaunchedEffect(uriString, projectId) {
        viewModel.loadImage(uriString, projectId, initialTab)
    }

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    var peekingOriginal by remember { mutableStateOf(false) }

    var zoom by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var canvasRot by remember { mutableFloatStateOf(0f) }

    val activeLiveStroke = remember { mutableStateListOf<NormPoint>() }

    val isExpandedWidth = widthSizeClass == WindowWidthSizeClass.Expanded

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioCanvasBackdrop)
    ) {
        if (state.isLoading) {
            ExpressiveLoadingOverlay(message = "Opening Studio Engine…")
            return
        }

        if (state.error != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(state.error!!, color = Color.White, style = MaterialTheme.typography.titleMedium)
                Button(onClick = onBack) { Text(stringResource(R.string.cancel)) }
            }
            return
        }

        val canvasBlock: @Composable (Modifier) -> Unit = { mod ->
            Box(
                modifier = mod
                    .background(StudioCanvasBackdrop)
                    .clipToBounds()
            ) {
                CheckerboardBackground(Modifier.fillMaxSize())

                val displayBmp = if (peekingOriginal) state.originalBitmap else (state.previewBitmap ?: state.originalBitmap)
                if (displayBmp != null) {
                    val imgBmp = remember(displayBmp) { displayBmp.asImageBitmap() }
                    val isDrawMode = state.activeTab == EditorTab.DRAW
                    val bmpAspect = (displayBmp.width.toFloat() / displayBmp.height.coerceAtLeast(1)).coerceIn(0.1f, 10f)
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(isDrawMode) {
                                if (!isDrawMode) {
                                    detectTransformGestures { _, pan, zoomChange, rotChange ->
                                        zoom = (zoom * zoomChange).coerceIn(0.6f, 5f)
                                        panOffset += pan
                                        canvasRot += rotChange
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        val containerAspect = if (maxHeight > 0.dp) maxWidth / maxHeight else 1f
                        val fitHeightFirst = bmpAspect < containerAspect
                        Box(
                            modifier = Modifier
                                .graphicsLayer {
                                    scaleX = zoom
                                    scaleY = zoom
                                    translationX = panOffset.x
                                    translationY = panOffset.y
                                    rotationZ = canvasRot
                                }
                                .then(
                                    if (fitHeightFirst) {
                                        Modifier.fillMaxHeight().aspectRatio(bmpAspect, matchHeightConstraintsFirst = true)
                                    } else {
                                        Modifier.fillMaxWidth().aspectRatio(bmpAspect, matchHeightConstraintsFirst = false)
                                    }
                                )
                                .pointerInput(isDrawMode, state.activeDrawMode, state.activeDrawColor, state.activeDrawWidth) {
                                    if (isDrawMode) {
                                        detectDragGestures(
                                            onDragStart = { pos ->
                                                activeLiveStroke.clear()
                                                activeLiveStroke.add(
                                                    NormPoint(
                                                        (pos.x / size.width).coerceIn(0f, 1f),
                                                        (pos.y / size.height).coerceIn(0f, 1f)
                                                    )
                                                )
                                            },
                                            onDrag = { change, _ ->
                                                change.consume()
                                                activeLiveStroke.add(
                                                    NormPoint(
                                                        (change.position.x / size.width).coerceIn(0f, 1f),
                                                        (change.position.y / size.height).coerceIn(0f, 1f)
                                                    )
                                                )
                                            },
                                            onDragEnd = {
                                                if (activeLiveStroke.isNotEmpty()) {
                                                    viewModel.addDrawStroke(activeLiveStroke.toList())
                                                    activeLiveStroke.clear()
                                                }
                                            },
                                            onDragCancel = {
                                                activeLiveStroke.clear()
                                            }
                                        )
                                    }
                                }
                        ) {
                            Image(
                                bitmap = imgBmp,
                                contentDescription = "Editor canvas",
                                contentScale = ContentScale.FillBounds,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (activeLiveStroke.isNotEmpty()) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val strokePx = (size.minDimension * state.activeDrawWidth).coerceAtLeast(3f)
                                    val drawColor = when (state.activeDrawMode) {
                                        DrawToolMode.HIGHLIGHTER -> Color(state.activeDrawColor).copy(alpha = 0.45f)
                                        DrawToolMode.ERASER -> Color.White.copy(alpha = 0.7f)
                                        else -> Color(state.activeDrawColor)
                                    }
                                    val effWidth = when (state.activeDrawMode) {
                                        DrawToolMode.HIGHLIGHTER -> strokePx * 2.2f
                                        DrawToolMode.ERASER -> strokePx * 2.4f
                                        else -> strokePx
                                    }
                                    val style = Stroke(width = effWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                    val first = activeLiveStroke.first()
                                    val last = activeLiveStroke.last()
                                    when (state.activeDrawMode) {
                                        DrawToolMode.BRUSH, DrawToolMode.HIGHLIGHTER, DrawToolMode.ERASER -> {
                                            val path = Path()
                                            activeLiveStroke.forEachIndexed { idx, pt ->
                                                val px = pt.x * size.width
                                                val py = pt.y * size.height
                                                if (idx == 0) path.moveTo(px, py) else path.lineTo(px, py)
                                            }
                                            drawPath(path, color = drawColor, style = style)
                                        }
                                        DrawToolMode.LINE -> {
                                            drawLine(
                                                color = drawColor,
                                                start = Offset(first.x * size.width, first.y * size.height),
                                                end = Offset(last.x * size.width, last.y * size.height),
                                                strokeWidth = effWidth,
                                                cap = StrokeCap.Round
                                            )
                                        }
                                        DrawToolMode.RECT -> {
                                            val l = minOf(first.x, last.x) * size.width
                                            val t = minOf(first.y, last.y) * size.height
                                            val r = maxOf(first.x, last.x) * size.width
                                            val b = maxOf(first.y, last.y) * size.height
                                            drawRect(
                                                color = drawColor,
                                                topLeft = Offset(l, t),
                                                size = androidx.compose.ui.geometry.Size(r - l, b - t),
                                                style = style
                                            )
                                        }
                                        DrawToolMode.CIRCLE -> {
                                            val l = minOf(first.x, last.x) * size.width
                                            val t = minOf(first.y, last.y) * size.height
                                            val r = maxOf(first.x, last.x) * size.width
                                            val b = maxOf(first.y, last.y) * size.height
                                            drawOval(
                                                color = drawColor,
                                                topLeft = Offset(l, t),
                                                size = androidx.compose.ui.geometry.Size(r - l, b - t),
                                                style = style
                                            )
                                        }
                                        DrawToolMode.ARROW -> {
                                            val x1 = first.x * size.width
                                            val y1 = first.y * size.height
                                            val x2 = last.x * size.width
                                            val y2 = last.y * size.height
                                            drawLine(drawColor, Offset(x1, y1), Offset(x2, y2), strokeWidth = effWidth, cap = StrokeCap.Round)
                                            val angle = atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())
                                            val headLen = effWidth * 4.2f
                                            val p1 = Offset((x2 - headLen * cos(angle - PI / 6)).toFloat(), (y2 - headLen * sin(angle - PI / 6)).toFloat())
                                            val p2 = Offset((x2 - headLen * cos(angle + PI / 6)).toFloat(), (y2 - headLen * sin(angle + PI / 6)).toFloat())
                                            drawLine(drawColor, Offset(x2, y2), p1, strokeWidth = effWidth, cap = StrokeCap.Round)
                                            drawLine(drawColor, Offset(x2, y2), p2, strokeWidth = effWidth, cap = StrokeCap.Round)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Top Studio Action Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.6f)) {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("editor_back_button")) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (state.isRendering) {
                            ExpressiveLoadingIndicator(modifier = Modifier.size(28.dp), color = MaterialTheme.colorScheme.primary)
                        }
                        Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.6f)) {
                            Row {
                                IconButton(
                                    onClick = {
                                        if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.undo()
                                    },
                                    enabled = state.canUndo,
                                    modifier = Modifier.testTag("editor_undo_button")
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.Undo,
                                        contentDescription = stringResource(R.string.editor_undo),
                                        tint = if (state.canUndo) Color.White else Color.White.copy(0.35f)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.redo()
                                    },
                                    enabled = state.canRedo,
                                    modifier = Modifier.testTag("editor_redo_button")
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.Redo,
                                        contentDescription = stringResource(R.string.editor_redo),
                                        tint = if (state.canRedo) Color.White else Color.White.copy(0.35f)
                                    )
                                }
                                IconButton(
                                    onClick = { peekingOriginal = !peekingOriginal },
                                    modifier = Modifier.pointerInput(Unit) {
                                        detectTapGestures(
                                            onPress = {
                                                peekingOriginal = true
                                                tryAwaitRelease()
                                                peekingOriginal = false
                                            }
                                        )
                                    }
                                ) {
                                    Icon(
                                        Icons.Rounded.Compare,
                                        contentDescription = stringResource(R.string.editor_peek),
                                        tint = if (peekingOriginal) MaterialTheme.colorScheme.secondary else Color.White
                                    )
                                }
                                if (zoom != 1f || panOffset != Offset.Zero || canvasRot != 0f) {
                                    IconButton(
                                        onClick = {
                                            zoom = 1f
                                            panOffset = Offset.Zero
                                            canvasRot = 0f
                                        }
                                    ) {
                                        Icon(
                                            Icons.Rounded.CenterFocusStrong,
                                            contentDescription = "Reset canvas zoom",
                                            tint = Color.White
                                        )
                                    }
                                }
                            }
                        }

                        Button(
                            onClick = {
                                if (viewModel.prepareExportSession()) onExport()
                            },
                            shape = CircleShape,
                            modifier = Modifier.testTag("editor_export_button")
                        ) {
                            Icon(Icons.Rounded.Download, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.editor_export), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        val tabStrip: @Composable () -> Unit = {
            val icons = mapOf(
                EditorTab.TRANSFORM to Icons.Rounded.Crop,
                EditorTab.ADJUST to Icons.Rounded.Tune,
                EditorTab.FILTERS to Icons.Rounded.FilterVintage,
                EditorTab.EFFECTS to Icons.Rounded.BlurOn,
                EditorTab.DRAW to Icons.Rounded.Draw,
                EditorTab.TEXT to Icons.Rounded.Title,
                EditorTab.WATERMARK to Icons.Rounded.WaterDrop,
                EditorTab.LAYERS to Icons.Rounded.Layers
            )
            ExpressiveFloatingToolbar(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(EditorTab.entries) { tab ->
                        FilterChip(
                            selected = state.activeTab == tab,
                            onClick = {
                                if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.selectTab(tab)
                            },
                            label = { Text(tab.title) },
                            leadingIcon = { Icon(icons[tab] ?: Icons.Rounded.Tune, null, Modifier.size(16.dp)) },
                            modifier = Modifier.testTag("editor_tab_${tab.name.lowercase()}")
                        )
                    }
                }
            }
        }

        if (isExpandedWidth) {
            Row(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    canvasBlock(Modifier.fillMaxSize())
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                    ) { tabStrip() }
                }
                Surface(
                    modifier = Modifier
                        .width(380.dp)
                        .fillMaxHeight()
                        .statusBarsPadding()
                        .navigationBarsPadding(),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp)
                ) {
                    EditorInspectorDeck(state, viewModel, Modifier.fillMaxSize())
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                canvasBlock(Modifier.weight(1f).fillMaxWidth())
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        tabStrip()
                        EditorInspectorDeck(
                            state = state,
                            viewModel = viewModel,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 210.dp, max = 270.dp)
                        )
                    }
                }
            }
        }
    }
}
