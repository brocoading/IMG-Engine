package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.example.domain.model.AspectPreset
import com.example.domain.model.BlurMode
import com.example.domain.model.DrawToolMode
import com.example.domain.model.FilterCatalog
import com.example.domain.model.FrameStyle
import com.example.domain.model.HslBand
import com.example.domain.model.OverlayFontStyle
import com.example.domain.model.RedactStyle
import com.example.domain.model.ToolCatalog
import com.example.domain.model.WatermarkPosition
import com.example.ui.viewmodel.EditorTab
import com.example.ui.viewmodel.EditorUiState
import com.example.ui.viewmodel.EditorViewModel
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditorInspectorDeck(
    state: EditorUiState,
    viewModel: EditorViewModel,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        when (state.activeTab) {
            EditorTab.TRANSFORM -> TransformPanel(state, viewModel)
            EditorTab.ADJUST -> AdjustPanel(state, viewModel)
            EditorTab.FILTERS -> FilterPanel(state, viewModel)
            EditorTab.EFFECTS -> EffectsPanel(state, viewModel)
            EditorTab.DRAW -> DrawPanel(state, viewModel)
            EditorTab.TEXT -> TextAndStickerPanel(state, viewModel)
            EditorTab.WATERMARK -> WatermarkPanel(state, viewModel)
            EditorTab.LAYERS -> LayersPanel(state, viewModel)
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueFormat: (Float) -> String = { it.roundToInt().toString() },
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge)
            Text(
                valueFormat(value),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range
        )
    }
}

@Composable
private fun TransformPanel(state: EditorUiState, viewModel: EditorViewModel) {
    val t = state.document.transform
    Text("Aspect Ratio Crop", style = MaterialTheme.typography.titleSmall)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(AspectPreset.entries) { preset ->
            FilterChip(
                selected = t.aspectPreset == preset,
                onClick = { viewModel.setAspectPreset(preset) },
                label = { Text(preset.label) }
            )
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(onClick = viewModel::rotate90, modifier = Modifier.weight(1f)) {
            Icon(Icons.Rounded.RotateRight, null, Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("90°")
        }
        OutlinedButton(onClick = viewModel::flipHorizontal, modifier = Modifier.weight(1f)) {
            Icon(Icons.Rounded.Flip, null, Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("Flip H")
        }
        OutlinedButton(onClick = viewModel::flipVertical, modifier = Modifier.weight(1f)) {
            Text("Flip V")
        }
    }

    LabeledSlider("Straighten", t.straightenDegrees, -45f..45f, { "${it.roundToInt()}°" }) {
        viewModel.setStraighten(it)
    }
    LabeledSlider("Perspective Tilt X", t.perspectiveX, -0.25f..0.25f, { String.format(Locale.US, "%.2f", it) }) {
        viewModel.setPerspective(it, t.perspectiveY)
    }
    LabeledSlider("Perspective Tilt Y", t.perspectiveY, -0.25f..0.25f, { String.format(Locale.US, "%.2f", it) }) {
        viewModel.setPerspective(t.perspectiveX, it)
    }

    Text("Resize & Social Presets", style = MaterialTheme.typography.titleSmall)
    var wText by remember(t.targetWidth) { mutableStateOf(if (t.targetWidth > 0) t.targetWidth.toString() else "") }
    var hText by remember(t.targetHeight) { mutableStateOf(if (t.targetHeight > 0) t.targetHeight.toString() else "") }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = wText,
            onValueChange = {
                wText = it.filter(Char::isDigit)
                viewModel.setResize(wText.toIntOrNull() ?: 0, hText.toIntOrNull() ?: 0, t.lockAspect)
            },
            label = { Text("Width px") },
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
        OutlinedTextField(
            value = hText,
            onValueChange = {
                hText = it.filter(Char::isDigit)
                viewModel.setResize(wText.toIntOrNull() ?: 0, hText.toIntOrNull() ?: 0, t.lockAspect)
            },
            label = { Text("Height px") },
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
    }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(ToolCatalog.socialPresets) { preset ->
            AssistChip(
                onClick = { viewModel.setResize(preset.width, preset.height, false) },
                label = { Text("${preset.platform} ${preset.label}") }
            )
        }
    }
}

@Composable
private fun AdjustPanel(state: EditorUiState, viewModel: EditorViewModel) {
    var subMode by remember { mutableIntStateOf(0) } // 0=Sliders, 1=Curves, 2=HSL
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = subMode == 0, onClick = { subMode = 0 }, label = { Text("14 Sliders") })
        FilterChip(selected = subMode == 1, onClick = { subMode = 1 }, label = { Text("Tone Curves") })
        FilterChip(selected = subMode == 2, onClick = { subMode = 2 }, label = { Text("HSL Mixer") })
    }

    val adj = state.document.adjustments
    when (subMode) {
        0 -> {
            LabeledSlider("Brightness", adj.brightness, -100f..100f) { v -> viewModel.updateAdjustment { it.copy(brightness = v) } }
            LabeledSlider("Contrast", adj.contrast, -100f..100f) { v -> viewModel.updateAdjustment { it.copy(contrast = v) } }
            LabeledSlider("Exposure", adj.exposure, -2f..2f, { String.format(Locale.US, "%.2f EV", it) }) { v -> viewModel.updateAdjustment { it.copy(exposure = v) } }
            LabeledSlider("Highlights", adj.highlights, -100f..100f) { v -> viewModel.updateAdjustment { it.copy(highlights = v) } }
            LabeledSlider("Shadows", adj.shadows, -100f..100f) { v -> viewModel.updateAdjustment { it.copy(shadows = v) } }
            LabeledSlider("Saturation", adj.saturation, -100f..100f) { v -> viewModel.updateAdjustment { it.copy(saturation = v) } }
            LabeledSlider("Vibrance", adj.vibrance, -100f..100f) { v -> viewModel.updateAdjustment { it.copy(vibrance = v) } }
            LabeledSlider("Warmth", adj.warmth, -100f..100f) { v -> viewModel.updateAdjustment { it.copy(warmth = v) } }
            LabeledSlider("Tint", adj.tint, -100f..100f) { v -> viewModel.updateAdjustment { it.copy(tint = v) } }
            LabeledSlider("Hue", adj.hue, -180f..180f, { "${it.roundToInt()}°" }) { v -> viewModel.updateAdjustment { it.copy(hue = v) } }
            LabeledSlider("Sharpness", adj.sharpness, 0f..100f) { v -> viewModel.updateAdjustment { it.copy(sharpness = v) } }
            LabeledSlider("Clarity", adj.clarity, 0f..100f) { v -> viewModel.updateAdjustment { it.copy(clarity = v) } }
            LabeledSlider("Vignette", adj.vignette, 0f..100f) { v -> viewModel.updateAdjustment { it.copy(vignette = v) } }
            LabeledSlider("Film Grain", adj.grain, 0f..100f) { v -> viewModel.updateAdjustment { it.copy(grain = v) } }
        }
        1 -> {
            var channel by remember { mutableIntStateOf(0) }
            val channels = listOf("RGB", "Red", "Green", "Blue")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                channels.forEachIndexed { idx, label ->
                    FilterChip(selected = channel == idx, onClick = { channel = idx }, label = { Text(label) })
                }
            }
            val pts = when (channel) {
                1 -> adj.redCurve
                2 -> adj.greenCurve
                3 -> adj.blueCurve
                else -> adj.masterCurve
            }
            val curveColor = when (channel) {
                1 -> Color(0xFFEF4444)
                2 -> Color(0xFF22C55E)
                3 -> Color(0xFF3B82F6)
                else -> MaterialTheme.colorScheme.primary
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF141824))
                    .pointerInput(channel, pts) {
                        detectDragGestures { change, _ ->
                            change.consume()
                            val nx = (change.position.x / size.width).coerceIn(0f, 1f)
                            val ny = (1f - change.position.y / size.height).coerceIn(0f, 1f)
                            val closest = pts.indices.minByOrNull { kotlin.math.abs(pts[it].x - nx) } ?: 2
                            viewModel.updateCurvePoint(channel, closest, ny)
                        }
                    }
            ) {
                Canvas(modifier = Modifier.matchParentSize().padding(12.dp)) {
                    for (g in 1..3) {
                        val p = g * 0.25f
                        drawLine(Color.White.copy(0.12f), Offset(p * size.width, 0f), Offset(p * size.width, size.height))
                        drawLine(Color.White.copy(0.12f), Offset(0f, p * size.height), Offset(size.width, p * size.height))
                    }
                    val path = Path()
                    pts.forEachIndexed { i, pt ->
                        val px = pt.x * size.width
                        val py = (1f - pt.y) * size.height
                        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                    }
                    drawPath(path, curveColor, style = Stroke(width = 4.dp.toPx()))
                    pts.forEach { pt ->
                        drawCircle(
                            Color.White,
                            radius = 6.dp.toPx(),
                            center = Offset(pt.x * size.width, (1f - pt.y) * size.height)
                        )
                    }
                }
            }
        }
        2 -> {
            val bandNames = listOf("Red", "Orange", "Yellow", "Green", "Aqua", "Blue", "Purple", "Magenta")
            val bandColors = listOf(
                Color(0xFFEF4444), Color(0xFFF97316), Color(0xFFEAB308), Color(0xFF22C55E),
                Color(0xFF06B6D4), Color(0xFF3B82F6), Color(0xFFA855F7), Color(0xFFEC4899)
            )
            var bandIdx by remember { mutableIntStateOf(0) }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(bandNames.indices.toList()) { i ->
                    FilterChip(
                        selected = bandIdx == i,
                        onClick = { bandIdx = i },
                        label = { Text(bandNames[i]) },
                        leadingIcon = {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(bandColors[i]))
                        }
                    )
                }
            }
            val band = adj.hslBands.getOrElse(bandIdx) { HslBand() }
            LabeledSlider("Hue Shift", band.hueShift, -30f..30f) { v ->
                viewModel.updateHslBand(bandIdx, band.copy(hueShift = v))
            }
            LabeledSlider("Saturation", band.saturation, -100f..100f) { v ->
                viewModel.updateHslBand(bandIdx, band.copy(saturation = v))
            }
            LabeledSlider("Luminance", band.luminance, -100f..100f) { v ->
                viewModel.updateHslBand(bandIdx, band.copy(luminance = v))
            }
        }
    }
}

@Composable
private fun FilterPanel(state: EditorUiState, viewModel: EditorViewModel) {
    LabeledSlider("Filter Intensity", state.document.filterIntensity, 0f..1f, { "${(it * 100).roundToInt()}%" }) {
        viewModel.setFilterIntensity(it)
    }
    val categories = remember { FilterCatalog.presets.map { it.category }.distinct() }
    var selectedCat by remember { mutableStateOf("All") }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item { FilterChip(selected = selectedCat == "All", onClick = { selectedCat = "All" }, label = { Text("All (${FilterCatalog.presets.size})") }) }
        items(categories) { cat ->
            FilterChip(selected = selectedCat == cat, onClick = { selectedCat = cat }, label = { Text(cat) })
        }
    }
    val list = remember(selectedCat) {
        if (selectedCat == "All") FilterCatalog.presets else FilterCatalog.presets.filter { it.category == selectedCat }
    }
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(vertical = 4.dp)
    ) {
        items(list, key = { it.id }) { preset ->
            val selected = state.document.filterId == preset.id
            Surface(
                onClick = { viewModel.selectFilter(preset.id) },
                shape = RoundedCornerShape(16.dp),
                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                border = if (selected) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(preset.accentHueColor))
                    )
                    Text(preset.name, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun EffectsPanel(state: EditorUiState, viewModel: EditorViewModel) {
    val fx = state.document.effects
    Text("Blur Mode", style = MaterialTheme.typography.titleSmall)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(BlurMode.entries) { mode ->
            FilterChip(
                selected = fx.blurMode == mode,
                onClick = { viewModel.setBlurMode(mode) },
                label = { Text(mode.label) }
            )
        }
    }
    if (fx.blurMode != BlurMode.NONE) {
        LabeledSlider("Blur Radius", fx.blurIntensity, 0.05f..1f, { "${(it * 100).roundToInt()}%" }) {
            viewModel.setBlurIntensity(it)
        }
    }
    if (fx.blurMode == BlurMode.TILT_SHIFT) {
        LabeledSlider("Focus Center Y", fx.tiltCenterY, 0.1f..0.9f, { "${(it * 100).roundToInt()}%" }) {
            viewModel.setTiltShift(it, fx.tiltBandWidth)
        }
        LabeledSlider("Focus Band Size", fx.tiltBandWidth, 0.1f..0.6f, { "${(it * 100).roundToInt()}%" }) {
            viewModel.setTiltShift(fx.tiltCenterY, it)
        }
    }

    Text("Subject Cutout (On-Device ML Kit)", style = MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FilterChip(
            selected = fx.removeBackground && fx.replacementBgArgb == null,
            onClick = { viewModel.toggleRemoveBackground(null) },
            label = { Text("Transparent Cutout") }
        )
        FilterChip(
            selected = fx.removeBackground && fx.replacementBgArgb == 0xFFFFFFFF,
            onClick = { viewModel.toggleRemoveBackground(0xFFFFFFFF) },
            label = { Text("White Studio BG") }
        )
        FilterChip(
            selected = fx.removeBackground && fx.replacementBgArgb == 0xFF4F46E5,
            onClick = { viewModel.toggleRemoveBackground(0xFF4F46E5) },
            label = { Text("Indigo BG") }
        )
    }

    Text("Privacy Redact & Mosaic Regions", style = MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        AssistChip(onClick = { viewModel.addRedactRegion(RedactStyle.PIXELATE) }, label = { Text("+ Pixelate") })
        AssistChip(onClick = { viewModel.addRedactRegion(RedactStyle.SOLID_BLACK) }, label = { Text("+ Solid Bar") })
        AssistChip(onClick = { viewModel.addRedactRegion(RedactStyle.BLUR_PATCH) }, label = { Text("+ Blur Patch") })
        if (fx.redactRegions.isNotEmpty()) {
            TextButton(onClick = viewModel::clearRedactRegions) { Text("Clear") }
        }
    }
    fx.redactRegions.lastOrNull()?.let { region ->
        LabeledSlider("Latest Box Left", region.rect.left, 0f..0.8f, { "${(it * 100).roundToInt()}%" }) {
            val w = (region.rect.right - region.rect.left).coerceAtLeast(0.1f)
            viewModel.updateRedactRegion(region.id, region.rect.copy(left = it, right = (it + w).coerceAtMost(1f)))
        }
        LabeledSlider("Latest Box Top", region.rect.top, 0f..0.8f, { "${(it * 100).roundToInt()}%" }) {
            val h = (region.rect.bottom - region.rect.top).coerceAtLeast(0.1f)
            viewModel.updateRedactRegion(region.id, region.rect.copy(top = it, bottom = (it + h).coerceAtMost(1f)))
        }
    }
}

@Composable
private fun DrawPanel(state: EditorUiState, viewModel: EditorViewModel) {
    Text("Draw directly on the canvas above", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(DrawToolMode.entries) { mode ->
            FilterChip(
                selected = state.activeDrawMode == mode,
                onClick = { viewModel.setDrawMode(mode) },
                label = { Text(mode.label) }
            )
        }
    }
    val palette = listOf(0xFF4F46E5, 0xFF06B6D4, 0xFFF59E0B, 0xFFEF4444, 0xFF10B981, 0xFFFFFFFF, 0xFF000000)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        items(palette) { argb ->
            val selected = state.activeDrawColor == argb
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable { viewModel.setDrawColor(argb) },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color(argb))
                        .border(if (selected) 3.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else Color.Gray, CircleShape)
                )
            }
        }
    }
    LabeledSlider("Stroke Size", state.activeDrawWidth, 0.004f..0.05f, { "${(it * 1000).roundToInt()}" }) {
        viewModel.setDrawWidth(it)
    }
    if (state.document.strokes.isNotEmpty()) {
        OutlinedButton(onClick = viewModel::clearDrawStrokes) {
            Icon(Icons.Rounded.DeleteSweep, null)
            Spacer(Modifier.width(6.dp))
            Text("Clear ${state.document.strokes.size} Strokes")
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TextAndStickerPanel(state: EditorUiState, viewModel: EditorViewModel) {
    var draftText by remember { mutableStateOf("") }
    var selectedFont by remember { mutableStateOf(OverlayFontStyle.DISPLAY) }
    var curveAmount by remember { mutableFloatStateOf(0f) }
    var textColor by remember { mutableLongStateOf(0xFFFFFFFF) }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = draftText,
            onValueChange = { draftText = it },
            label = { Text("Add caption or curved text") },
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
        Button(onClick = {
            viewModel.addTextOverlay(draftText, selectedFont, textColor, curveAmount)
            draftText = ""
        }) {
            Icon(Icons.Rounded.Add, contentDescription = "Add text")
        }
    }

    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OverlayFontStyle.entries.forEach { font ->
            FilterChip(selected = selectedFont == font, onClick = { selectedFont = font }, label = { Text(font.label) })
        }
    }

    val textColors = listOf(0xFFFFFFFF, 0xFF000000, 0xFF4F46E5, 0xFFF59E0B, 0xFFEF4444, 0xFF10B981, 0xFF06B6D4)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        items(textColors) { argb ->
            val selected = textColor == argb
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable {
                        textColor = argb
                        viewModel.updateLastTextOverlay { t -> t.copy(colorArgb = argb) }
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color(argb))
                        .border(if (selected) 3.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else Color.Gray, CircleShape)
                )
            }
        }
    }

    LabeledSlider("Text Arc Curvature", curveAmount, -1f..1f, { "${(it * 100).roundToInt()}%" }) {
        curveAmount = it
        viewModel.updateLastTextOverlay { t -> t.copy(curveAmount = it) }
    }

    state.document.texts.lastOrNull()?.let { last ->
        LabeledSlider("Text Position Y", last.yNorm, 0.1f..0.9f, { "${(it * 100).roundToInt()}%" }) {
            viewModel.updateLastTextOverlay { t -> t.copy(yNorm = it) }
        }
        LabeledSlider("Text Scale", last.scale, 0.5f..2.5f, { String.format(Locale.US, "%.1fx", it) }) {
            viewModel.updateLastTextOverlay { t -> t.copy(scale = it) }
        }
    }

    Text("Emoji & Studio Stickers", style = MaterialTheme.typography.titleSmall)
    val emojis = listOf("✨", "🔥", "📸", "🎨", "⚡", "🚀", "💎", "❤️", "🌙", "🌈", "🎬", "✅")
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(emojis) { emoji ->
            Surface(
                onClick = { viewModel.addSticker(emoji) },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(emoji, style = MaterialTheme.typography.titleLarge)
                }
            }
        }
    }

    Text("Frames & Borders", style = MaterialTheme.typography.titleSmall)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(FrameStyle.entries) { fs ->
            FilterChip(
                selected = state.document.frame.style == fs,
                onClick = { viewModel.setFrame(fs) },
                label = { Text(fs.label) }
            )
        }
    }
}

@Composable
private fun WatermarkPanel(state: EditorUiState, viewModel: EditorViewModel) {
    val wm = state.document.watermark
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Enable Watermark", style = MaterialTheme.typography.titleSmall)
        Switch(checked = wm.enabled, onCheckedChange = { viewModel.updateWatermark(enabled = it) })
    }
    OutlinedTextField(
        value = wm.text,
        onValueChange = { viewModel.updateWatermark(text = it, enabled = true) },
        label = { Text("Watermark Text") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(WatermarkPosition.entries) { pos ->
            FilterChip(
                selected = wm.position == pos,
                onClick = { viewModel.updateWatermark(position = pos, enabled = true) },
                label = { Text(pos.label) }
            )
        }
    }
    LabeledSlider("Opacity", wm.opacity, 0.1f..1f, { "${(it * 100).roundToInt()}%" }) {
        viewModel.updateWatermark(opacity = it)
    }
    LabeledSlider("Scale", wm.scale, 0.5f..2.2f, { String.format(Locale.US, "%.1fx", it) }) {
        viewModel.updateWatermark(scale = it)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LayersPanel(state: EditorUiState, viewModel: EditorViewModel) {
    val doc = state.document
    Text("Non-Destructive Edit Stack", style = MaterialTheme.typography.titleSmall)
    Text(
        "Source: ${state.sourceWidth}×${state.sourceHeight} • Filter: ${doc.filterId} • Blur: ${doc.effects.blurMode.label}",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Text("Strokes: ${doc.strokes.size} • Text layers: ${doc.texts.size} • Stickers: ${doc.stickers.size} • Redact boxes: ${doc.effects.redactRegions.size}")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedButton(onClick = viewModel::clearDrawStrokes, enabled = doc.strokes.isNotEmpty()) { Text("Clear Ink") }
        OutlinedButton(onClick = viewModel::clearStickers, enabled = doc.stickers.isNotEmpty()) { Text("Clear Stickers") }
        OutlinedButton(onClick = viewModel::resetAll) { Text("Reset Stack") }
    }
}
