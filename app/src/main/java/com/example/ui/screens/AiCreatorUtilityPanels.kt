package com.example.ui.screens

import android.app.WallpaperManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.domain.model.ImageOutputFormat
import com.example.domain.model.NormPoint
import com.example.domain.model.NormRect
import com.example.domain.model.StudioToolId
import com.example.domain.model.ToolCatalog
import com.example.engine.BarcodeGenType
import com.example.engine.ImageMath
import com.example.ui.viewmodel.ToolWorkspaceUiState
import com.example.ui.viewmodel.ToolsWorkspaceViewModel
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiToolsPanel(
    toolId: StudioToolId,
    state: ToolWorkspaceUiState,
    viewModel: ToolsWorkspaceViewModel,
    onPickSingle: () -> Unit
) {
    val context = LocalContext.current
    OutlinedButton(onClick = onPickSingle, modifier = Modifier.fillMaxWidth()) {
        Text(if (state.primaryBitmap == null) "Pick Image for On-Device AI" else "Change Source Image")
    }

    when (toolId) {
        StudioToolId.AI_BG_REMOVER -> {
            Text("On-device ML Kit Subject Segmentation", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(onClick = { viewModel.runAiBgRemove(null) }, enabled = state.primaryBitmap != null) {
                    Text("Transparent PNG")
                }
                OutlinedButton(onClick = { viewModel.runAiBgRemove(0xFFFFFFFF) }, enabled = state.primaryBitmap != null) {
                    Text("White BG")
                }
                OutlinedButton(onClick = { viewModel.runAiBgRemove(0xFF4F46E5) }, enabled = state.primaryBitmap != null) {
                    Text("Indigo")
                }
            }
        }
        StudioToolId.AI_OBJECT_REMOVER -> {
            var left by remember { mutableFloatStateOf(0.3f) }
            var top by remember { mutableFloatStateOf(0.35f) }
            var width by remember { mutableFloatStateOf(0.32f) }
            Text("Position target patch to heal & inpaint", style = MaterialTheme.typography.titleSmall)
            Text("Left: ${(left * 100).roundToInt()}%  Top: ${(top * 100).roundToInt()}%  Size: ${(width * 100).roundToInt()}%")
            Slider(value = left, onValueChange = { left = it }, valueRange = 0.05f..0.7f)
            Slider(value = top, onValueChange = { top = it }, valueRange = 0.05f..0.7f)
            Slider(value = width, onValueChange = { width = it }, valueRange = 0.1f..0.5f)
            Button(
                onClick = { viewModel.runAiObjectRemove(NormRect(left, top, (left + width).coerceAtMost(0.95f), (top + width).coerceAtMost(0.95f))) },
                enabled = state.primaryBitmap != null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Inpaint Selected Region")
            }
        }
        StudioToolId.AI_UPSCALER -> {
            var factor by remember { mutableIntStateOf(2) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = factor == 2, onClick = { factor = 2 }, label = { Text("2× Super-Res") })
                FilterChip(selected = factor == 4, onClick = { factor = 4 }, label = { Text("4× Ultra-Res") })
            }
            Button(onClick = { viewModel.runAiUpscale(factor) }, enabled = state.primaryBitmap != null, modifier = Modifier.fillMaxWidth()) {
                Text("Run ${factor}× Edge-Directed Upscale")
            }
        }
        StudioToolId.AI_DENOISE -> {
            var strength by remember { mutableFloatStateOf(0.6f) }
            Text("Bilateral Denoise Strength: ${(strength * 100).roundToInt()}%")
            Slider(value = strength, onValueChange = { strength = it }, valueRange = 0.2f..1f)
            Button(onClick = { viewModel.runAiDenoise(strength) }, enabled = state.primaryBitmap != null, modifier = Modifier.fillMaxWidth()) {
                Text("Clean Grain & Noise")
            }
        }
        StudioToolId.AI_FACE_ENHANCE -> {
            Button(onClick = viewModel::runAiFaceEnhance, enabled = state.primaryBitmap != null, modifier = Modifier.fillMaxWidth()) {
                Text("Detect Faces & Enhance Portrait")
            }
        }
        StudioToolId.AI_COLORIZE -> {
            Button(onClick = viewModel::runAiColorize, enabled = state.primaryBitmap != null, modifier = Modifier.fillMaxWidth()) {
                Text("Colorize Black & White Photo")
            }
        }
        StudioToolId.AI_OCR, StudioToolId.AI_AUTO_CAPTION -> {
            Button(onClick = viewModel::runAiOcrAndCaption, enabled = state.primaryBitmap != null, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.AutoAwesome, null)
                Spacer(Modifier.width(8.dp))
                Text("Scan OCR Text & Generate Alt-Text")
            }
            if (state.ocrText.isNotBlank() || state.autoCaption.isNotBlank()) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (state.autoCaption.isNotBlank()) {
                            Text("Auto-Caption / Alt-Text", style = MaterialTheme.typography.titleSmall)
                            Text(state.autoCaption, style = MaterialTheme.typography.bodyMedium)
                        }
                        if (state.ocrText.isNotBlank()) {
                            Text("Extracted OCR Text", style = MaterialTheme.typography.titleSmall)
                            Text(state.ocrText, style = MaterialTheme.typography.bodyMedium)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val combined = if (toolId == StudioToolId.AI_OCR) state.ocrText else state.autoCaption
                                cm.setPrimaryClip(ClipData.newPlainText("IMG Engine AI", combined))
                            }) {
                                Icon(Icons.Rounded.ContentCopy, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Copy")
                            }
                            OutlinedButton(onClick = {
                                val combined = if (toolId == StudioToolId.AI_OCR) state.ocrText else state.autoCaption
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, combined)
                                }
                                context.startActivity(Intent.createChooser(intent, "Share Text"))
                            }) {
                                Icon(Icons.Rounded.Share, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Share")
                            }
                        }
                    }
                }
            }
        }
        else -> Unit
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreatorToolsPanel(
    toolId: StudioToolId,
    state: ToolWorkspaceUiState,
    viewModel: ToolsWorkspaceViewModel,
    onPickSingle: () -> Unit,
    onPickMulti: () -> Unit
) {
    when (toolId) {
        StudioToolId.CREATE_COLLAGE -> {
            var cols by remember { mutableIntStateOf(2) }
            var spacing by remember { mutableIntStateOf(16) }
            OutlinedButton(onClick = onPickMulti, modifier = Modifier.fillMaxWidth()) {
                Text("Select Collage Photos (${state.selectedUris.size})")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1, 2, 3).forEach { c ->
                    FilterChip(selected = cols == c, onClick = { cols = c }, label = { Text("$c Cols") })
                }
            }
            Text("Grid Spacing: ${spacing}px")
            Slider(value = spacing.toFloat(), onValueChange = { spacing = it.roundToInt() }, valueRange = 0f..48f)
            Button(
                onClick = { viewModel.buildCollage(cols, spacing, 24f) },
                enabled = state.selectedUris.isNotEmpty(),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Build Collage Grid") }
        }
        StudioToolId.CREATE_MEME -> {
            var top by remember { mutableStateOf("WHEN ALL PROCESSING") }
            var bottom by remember { mutableStateOf("RUNS 100% OFFLINE") }
            OutlinedButton(onClick = onPickSingle, modifier = Modifier.fillMaxWidth()) { Text("Pick Meme Template") }
            OutlinedTextField(value = top, onValueChange = { top = it }, label = { Text("Top Caption") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = bottom, onValueChange = { bottom = it }, label = { Text("Bottom Caption") }, modifier = Modifier.fillMaxWidth())
            Button(onClick = { viewModel.buildMeme(top, bottom) }, enabled = state.primaryBitmap != null, modifier = Modifier.fillMaxWidth()) {
                Text("Render Meme")
            }
        }
        StudioToolId.CREATE_LONG_STITCH -> {
            var vertical by remember { mutableStateOf(true) }
            OutlinedButton(onClick = onPickMulti, modifier = Modifier.fillMaxWidth()) {
                Text("Pick Screenshots (${state.selectedUris.size})")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = vertical, onClick = { vertical = true }, label = { Text("Vertical Stitch") })
                FilterChip(selected = !vertical, onClick = { vertical = false }, label = { Text("Horizontal Strip") })
            }
            Button(onClick = { viewModel.buildLongStitch(vertical) }, enabled = state.selectedUris.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
                Text("Stitch Seamlessly")
            }
        }
        StudioToolId.CREATE_GIF_MAKER -> {
            var fps by remember { mutableIntStateOf(4) }
            OutlinedButton(onClick = onPickMulti, modifier = Modifier.fillMaxWidth()) {
                Text("Pick Frames (${state.selectedUris.size})")
            }
            Text("Speed: $fps FPS")
            Slider(value = fps.toFloat(), onValueChange = { fps = it.roundToInt() }, valueRange = 1f..12f)
            Button(
                onClick = { viewModel.buildAnimatedGif(1000 / fps.coerceAtLeast(1)) },
                enabled = state.selectedUris.isNotEmpty(),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Encode Animated GIF89a") }
        }
        StudioToolId.CREATE_PASSPORT_ID -> {
            var selectedPreset by remember { mutableStateOf(ToolCatalog.passportPresets.first()) }
            var copies by remember { mutableIntStateOf(6) }
            var bg by remember { mutableIntStateOf(AndroidColor.WHITE) }
            OutlinedButton(onClick = onPickSingle, modifier = Modifier.fillMaxWidth()) { Text("Pick Portrait Photo") }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ToolCatalog.passportPresets) { preset ->
                    FilterChip(
                        selected = selectedPreset == preset,
                        onClick = { selectedPreset = preset },
                        label = { Text("${preset.country} (${preset.label})") }
                    )
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FilterChip(selected = copies == 1, onClick = { copies = 1 }, label = { Text("Single Cut") })
                FilterChip(selected = copies == 6, onClick = { copies = 6 }, label = { Text("6-Up 4×6 Print") })
                FilterChip(selected = bg == AndroidColor.WHITE, onClick = { bg = AndroidColor.WHITE }, label = { Text("White BG") })
                FilterChip(selected = bg == AndroidColor.rgb(225, 238, 255), onClick = { bg = AndroidColor.rgb(225, 238, 255) }, label = { Text("Light Blue") })
            }
            Button(
                onClick = { viewModel.buildPassport(selectedPreset, copies, bg) },
                enabled = state.primaryBitmap != null,
                modifier = Modifier.fillMaxWidth()
            ) { Text("Generate ${selectedPreset.country} ID Sheet") }
        }
        StudioToolId.CREATE_SIGNATURE -> {
            val strokes = remember { mutableStateListOf<List<NormPoint>>() }
            val current = remember { mutableStateListOf<NormPoint>() }
            var inkColor by remember { mutableLongStateOf(0xFF0F172A) }
            var widthPx by remember { mutableFloatStateOf(9f) }

            Text("Sign inside the transparent pad below", style = MaterialTheme.typography.titleSmall)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White)
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { pos ->
                                current.clear()
                                current.add(NormPoint((pos.x / size.width).coerceIn(0f, 1f), (pos.y / size.height).coerceIn(0f, 1f)))
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                current.add(NormPoint((change.position.x / size.width).coerceIn(0f, 1f), (change.position.y / size.height).coerceIn(0f, 1f)))
                            },
                            onDragEnd = {
                                if (current.isNotEmpty()) {
                                    strokes.add(current.toList())
                                    current.clear()
                                }
                            }
                        )
                    }
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    fun drawList(pts: List<NormPoint>) {
                        if (pts.isEmpty()) return
                        val p = Path()
                        p.moveTo(pts.first().x * size.width, pts.first().y * size.height)
                        for (i in 1 until pts.size) p.lineTo(pts[i].x * size.width, pts[i].y * size.height)
                        drawPath(p, Color(inkColor), style = Stroke(width = widthPx))
                    }
                    strokes.forEach(::drawList)
                    drawList(current)
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FilterChip(selected = inkColor == 0xFF0F172A, onClick = { inkColor = 0xFF0F172A }, label = { Text("Black Ink") })
                FilterChip(selected = inkColor == 0xFF1D4ED8, onClick = { inkColor = 0xFF1D4ED8 }, label = { Text("Blue Ink") })
                OutlinedButton(onClick = { strokes.clear() }) { Text("Clear") }
            }
            Button(
                onClick = { viewModel.exportSignature(strokes.toList(), inkColor, widthPx * 1.8f) },
                enabled = strokes.isNotEmpty(),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Export Transparent PNG Signature") }
        }
        StudioToolId.CREATE_STICKER -> {
            OutlinedButton(onClick = onPickSingle, modifier = Modifier.fillMaxWidth()) { Text("Pick Subject Photo") }
            Button(onClick = viewModel::buildSticker, enabled = state.primaryBitmap != null, modifier = Modifier.fillMaxWidth()) {
                Text("Cut Out + Add Sticker White Outline")
            }
        }
        StudioToolId.CREATE_APP_ICON -> {
            var rad by remember { mutableFloatStateOf(0.22f) }
            OutlinedButton(onClick = onPickSingle, modifier = Modifier.fillMaxWidth()) { Text("Pick Icon Artwork") }
            Text("Squircle Radius: ${(rad * 100).roundToInt()}%")
            Slider(value = rad, onValueChange = { rad = it }, valueRange = 0f..0.5f)
            Button(onClick = { viewModel.generateAppIconPack(rad) }, enabled = state.primaryBitmap != null, modifier = Modifier.fillMaxWidth()) {
                Text("Generate Android + Web Favicon Pack")
            }
        }
        else -> Unit
    }
}

@Composable
fun UtilitiesPanel(
    toolId: StudioToolId,
    state: ToolWorkspaceUiState,
    viewModel: ToolsWorkspaceViewModel,
    onPickSingle: () -> Unit,
    onPickSecondary: () -> Unit,
    onPickMulti: () -> Unit,
    onLaunchQrCamera: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    when (toolId) {
        StudioToolId.UTIL_EXIF -> {
            OutlinedButton(onClick = onPickSingle, modifier = Modifier.fillMaxWidth()) { Text("Pick Photo to Inspect EXIF") }
            val edits = remember(state.exifTags) {
                state.exifTags.associate { it.tag to it.value }.toMutableMap()
            }
            state.exifTags.forEach { tag ->
                var valText by remember(tag.tag, tag.value) { mutableStateOf(tag.value) }
                if (tag.editable) {
                    OutlinedTextField(
                        value = valText,
                        onValueChange = {
                            valText = it
                            edits[tag.tag] = it
                        },
                        label = { Text(tag.label) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else if (tag.value.isNotBlank()) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(tag.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(tag.value, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(onClick = { viewModel.saveEditedExif(edits) }, enabled = state.primaryBitmap != null, modifier = Modifier.weight(1f)) {
                    Text("Save EXIF")
                }
                OutlinedButton(onClick = viewModel::stripAllExif, enabled = state.primaryBitmap != null, modifier = Modifier.weight(1f)) {
                    Text("Strip All")
                }
            }
        }
        StudioToolId.UTIL_PALETTE -> {
            OutlinedButton(onClick = onPickSingle, modifier = Modifier.fillMaxWidth()) { Text("Pick Photo to Extract Palette") }
            if (state.paletteColors.isNotEmpty()) {
                Text("Tap any swatch to copy Hex", style = MaterialTheme.typography.titleSmall)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.paletteColors.forEach { colorInt ->
                        val hex = String.format(Locale.US, "#%06X", 0xFFFFFF and colorInt)
                        Surface(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Color", hex))
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(Modifier.size(34.dp).clip(CircleShape).background(Color(colorInt)))
                                Text(hex, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy $hex", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
        StudioToolId.UTIL_QR_SCAN -> {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(onClick = onLaunchQrCamera, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.QrCodeScanner, null)
                    Spacer(Modifier.width(6.dp))
                    Text("Live Camera")
                }
                OutlinedButton(onClick = onPickSingle, modifier = Modifier.weight(1f)) { Text("From Photo") }
            }
            if (state.primaryBitmap != null) {
                Button(onClick = viewModel::scanBarcodesFromBitmap, modifier = Modifier.fillMaxWidth()) {
                    Text("Decode Barcodes in Selected Image")
                }
            }
            state.scannedBarcodes.forEach { code ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(code.formatLabel, style = MaterialTheme.typography.labelSmall)
                            Text(code.rawValue, style = MaterialTheme.typography.bodyMedium)
                        }
                        IconButton(onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Scanned Code", code.rawValue))
                        }) { Icon(Icons.Rounded.ContentCopy, "Copy") }
                    }
                }
            }
        }
        StudioToolId.UTIL_QR_GEN -> {
            var payload by remember { mutableStateOf("https://haldar.ai/img-engine") }
            var type by remember { mutableStateOf(BarcodeGenType.QR_CODE) }
            OutlinedTextField(
                value = payload,
                onValueChange = { payload = it },
                label = { Text("Text, URL, Wi-Fi, or Digits (for EAN-13)") },
                modifier = Modifier.fillMaxWidth()
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(BarcodeGenType.entries) { t ->
                    FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t.label) })
                }
            }
            Button(
                onClick = { viewModel.generateQrOrBarcode(payload, type, AndroidColor.BLACK, AndroidColor.WHITE) },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Generate ${type.label}") }
        }
        StudioToolId.UTIL_COMPARE -> {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onPickSingle, modifier = Modifier.weight(1f)) { Text("Pick Image A") }
                OutlinedButton(onClick = onPickSecondary, modifier = Modifier.weight(1f)) { Text("Pick Image B") }
            }
        }
        StudioToolId.UTIL_IMAGE_INFO -> {
            OutlinedButton(onClick = onPickSingle, modifier = Modifier.fillMaxWidth()) { Text("Pick Image to Inspect") }
            state.metadata?.let { meta ->
                val mp = (meta.width * meta.height) / 1_000_000f
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Filename: ${meta.fileName}", style = MaterialTheme.typography.titleSmall)
                        Text("Resolution: ${meta.width} × ${meta.height} px (${String.format(Locale.US, "%.2f", mp)} MP)")
                        Text("Size: ${ImageMath.formatByteSize(meta.sizeBytes)}")
                        Text("MIME Type: ${meta.mimeType}")
                    }
                }
            }
        }
        StudioToolId.UTIL_WALLPAPER -> {
            OutlinedButton(onClick = onPickSingle, modifier = Modifier.fillMaxWidth()) { Text("Pick Wallpaper Image") }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { viewModel.setAsWallpaper(WallpaperManager.FLAG_SYSTEM) },
                    enabled = state.primaryBitmap != null,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Wallpaper, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Home")
                }
                OutlinedButton(
                    onClick = { viewModel.setAsWallpaper(WallpaperManager.FLAG_LOCK) },
                    enabled = state.primaryBitmap != null,
                    modifier = Modifier.weight(1f)
                ) { Text("Lock") }
                OutlinedButton(
                    onClick = { viewModel.setAsWallpaper(WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK) },
                    enabled = state.primaryBitmap != null,
                    modifier = Modifier.weight(1f)
                ) { Text("Both") }
            }
        }
        StudioToolId.UTIL_BATCH_RENAME -> {
            var prefix by remember { mutableStateOf("IMG_Studio") }
            var format by remember { mutableStateOf(ImageOutputFormat.JPG) }
            OutlinedButton(onClick = onPickMulti, modifier = Modifier.fillMaxWidth()) {
                Text("Select Files to Rename (${state.selectedUris.size})")
            }
            OutlinedTextField(
                value = prefix,
                onValueChange = { prefix = it },
                label = { Text("Filename Prefix") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = { viewModel.enqueueBatchJob("Batch Rename ($prefix)", "RENAME", format, 94, 0, prefix) },
                enabled = state.selectedUris.isNotEmpty(),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Queue Batch Rename (${state.selectedUris.size} files)") }
        }
        else -> Unit
    }

    if (state.resultBitmap != null && toolId != StudioToolId.UTIL_EXIF && toolId != StudioToolId.UTIL_BATCH_RENAME) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = { viewModel.saveResultBitmap(ImageOutputFormat.PNG) },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.SaveAlt, null, Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Save PNG")
            }
            OutlinedButton(
                onClick = {
                    scope.launch {
                        val uri = viewModel.buildShareUriForResult()
                        if (uri != null) {
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "image/*"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(intent, "Share"))
                        }
                    }
                },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.Share, null, Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Share")
            }
        }
    }
}
